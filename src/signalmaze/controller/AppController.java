package signalmaze.controller;

import signalmaze.cloud.CloudScoreService;
import signalmaze.cloud.FirebaseLeaderboard;
import signalmaze.exceptions.CloudSyncException;
import signalmaze.exceptions.CorruptedDataException;
import signalmaze.exceptions.DialogueLoadException;
import signalmaze.exceptions.InvalidPlayerNameException;
import signalmaze.exceptions.SignalMazeException;
import signalmaze.model.Dialogue;
import signalmaze.model.GameModel;
import signalmaze.model.GameSnapshot;
import signalmaze.model.GameState;
import signalmaze.model.Leaderboard;
import signalmaze.model.PlayerName;
import signalmaze.model.Progress;
import signalmaze.model.ScoreEntry;
import signalmaze.model.Settings;
import signalmaze.util.AppLog;
import signalmaze.util.FileManager;
import signalmaze.util.GoogleDriveLocator;
import signalmaze.util.LeaderboardWatcher;
import signalmaze.util.LoadResult;
import signalmaze.view.AppActions;
import signalmaze.view.DialogueDialog;
import signalmaze.view.MainFrame;
import signalmaze.view.SettingsDialog;

import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.Cursor;
import java.io.File;
import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Application controller (the "C" of MVC): screen navigation, menus,
 * file operations and all user-facing error messages.
 */
public class AppController implements AppActions {

    private static final Logger LOG = AppLog.get(AppController.class);
    private static final int MAX_WARNINGS_SHOWN = 6;

    private static final String NL = "\n"; // JOptionPane splits lines on \n


    private final FileManager files = FileManager.getInstance();
    private final GameModel model = new GameModel();
    private final MainFrame frame;
    private final GameController game;

    private Settings settings = new Settings();
    private Progress progress = new Progress();
    private Leaderboard leaderboard = new Leaderboard();
    private boolean progressErrorShown;
    private LeaderboardWatcher watcher;
    private String leaderboardSource = "LIVE  local file";
    private CloudScoreService cloud;          // null = online leaderboard is off
    private String cloudStatus = "";
    private boolean cloudSnapshotSeen;       // first snapshot is not announced as "new"

    public AppController() {
        frame = new MainFrame(model, this);
        game = new GameController(model, frame.getGamePanel(), this);
    }

    /** Must be called on the Event Dispatch Thread. */
    public void start() {
        refreshMenu();
        frame.showCard(MainFrame.MENU);
        frame.setVisible(true);
        loadStartupData();
    }

    // ================================================================ startup

    private record StartupData(LoadResult<Settings> settings, LoadResult<Progress> progress,
                               LoadResult<Leaderboard> leaderboard, String cloudUrl) {
    }

    /** Reads all data files in a background thread so the window appears immediately. */
    private void loadStartupData() {
        runInBackground("Loading saved data",
                () -> {
                    LoadResult<Settings> loadedSettings = files.loadSettings();
                    // settings + project config decide where the (maybe shared) leaderboard lives
                    applyLeaderboardLocation(locateLeaderboard(loadedSettings.data()));
                    return new StartupData(loadedSettings, files.loadProgress(), files.loadLeaderboard(),
                            files.loadCloudUrl());
                },
                data -> {
                    settings = data.settings().data();
                    progress = data.progress().data();
                    leaderboard = data.leaderboard().data();
                    frame.getLeaderboardPanel().setLeaderboard(leaderboard);
                    refreshMenu();
                    startLeaderboardWatcher();
                    startCloud(data.cloudUrl());
                    List<String> warnings = new ArrayList<>();
                    warnings.addAll(data.settings().warnings());
                    warnings.addAll(data.progress().warnings());
                    warnings.addAll(data.leaderboard().warnings());
                    if (!warnings.isEmpty()) {
                        showWarning("Some saved data was damaged",
                                "The game started normally, damaged parts were replaced with defaults:\n"
                                        + formatList(warnings));
                    }
                });
    }

    // ================================================================ AppActions: game

    @Override
    public void newGame() {
        if (model.isRunActive()) {
            boolean wasPlaying = model.pause();
            if (!confirm("Start a new game? The current run will be lost.")) {
                resumeIf(wasPlaying);
                return;
            }
        }
        game.startNewRun(settings.getDifficulty());
        showGameScreen();
        SwingUtilities.invokeLater(() -> showDialogueOnce("intro"));
    }

    @Override
    public void continueGame() {
        if (model.isRunActive()) {
            showGameScreen();
            model.resume();
            return;
        }
        if (!files.hasAutosave()) {
            showInfo("Nothing to continue", "There is no saved run yet. Start a new game.");
            refreshMenu();
            return;
        }
        runInBackground("Loading the autosave", files::loadAutosave, snapshot -> {
            if (startFromSnapshot(snapshot)) {
                deleteAutosaveQuietly(); // continuing twice must not restore an old run
            }
        });
    }

    @Override
    public void saveGame() {
        if (!model.canSave()) {
            showInfo("Nothing to save", "You can save while a level is being played.");
            return;
        }
        boolean wasPlaying = model.pause();
        game.releaseKeys();
        JFileChooser chooser = createSaveChooser();
        chooser.setSelectedFile(new File("signal_level_" + model.getLevel() + "." + FileManager.SAVE_EXTENSION));
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) {
            resumeIf(wasPlaying);
            return;
        }
        Path target = withExtension(chooser.getSelectedFile().toPath(), FileManager.SAVE_EXTENSION);
        if (Files.exists(target) && !confirm("'" + target.getFileName() + "' already exists. Overwrite it?")) {
            resumeIf(wasPlaying);
            return;
        }
        GameSnapshot snapshot = model.createSnapshot(); // taken now, written in the background
        runInBackground("Saving the game",
                () -> {
                    files.saveGame(snapshot, target);
                    return target;
                },
                saved -> frame.getGamePanel().showStatus("Game saved to " + saved.getFileName()),
                () -> resumeIf(wasPlaying));
    }

    @Override
    public void loadGame() {
        boolean wasPlaying = model.pause();
        game.releaseKeys();
        JFileChooser chooser = createSaveChooser();
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            resumeIf(wasPlaying);
            return;
        }
        Path file = chooser.getSelectedFile().toPath();
        runInBackground("Loading the game", () -> files.loadGame(file),
                this::startFromSnapshot,
                () -> resumeIf(wasPlaying)); // after a failed load the old run continues
    }

    private boolean startFromSnapshot(GameSnapshot snapshot) {
        try {
            game.startFromSnapshot(snapshot);
            showGameScreen();
            frame.getGamePanel().showStatus("Loaded level " + snapshot.level()
                    + " (" + snapshot.difficultyName() + ")");
            return true;
        } catch (CorruptedDataException e) {
            showFileError("Loading the game", e);
            return false;
        }
    }

    @Override
    public void togglePause() {
        if (model.getState() != GameState.PLAYING) {
            return;
        }
        model.pause();
        game.releaseKeys();
        Object[] options = {"Resume", "Save game", "Settings", "Main menu"};
        int choice = JOptionPane.showOptionDialog(frame, "Game paused.", "Pause",
                JOptionPane.DEFAULT_OPTION, JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        switch (choice) {
            case 1 -> {
                saveGame();
                model.resume();
            }
            case 2 -> {
                openSettings();
                model.resume();
            }
            case 3 -> showMainMenu();
            default -> model.resume(); // "Resume" or the dialog was closed
        }
    }

    // ================================================================ AppActions: screens

    @Override
    public void showMainMenu() {
        model.pause();
        game.releaseKeys();
        refreshMenu();
        frame.showCard(MainFrame.MENU);
    }

    @Override
    public void showLeaderboard() {
        model.pause();
        game.releaseKeys();
        frame.getLeaderboardPanel().setLeaderboard(leaderboard);
        frame.showCard(MainFrame.SCORES);
    }

    @Override
    public void openSettings() {
        boolean wasPlaying = model.pause();
        game.releaseKeys();
        if (new SettingsDialog(frame, settings).showDialog()) {
            saveSettings();
        }
        resumeIf(wasPlaying);
    }

    private void showGameScreen() {
        frame.getGamePanel().getHud().setBestLevel(progress.getBestLevel());
        frame.showCard(MainFrame.GAME);
    }

    private void refreshMenu() {
        frame.getMenuPanel().setBestLevel(progress.getBestLevel());
        frame.getMenuPanel().setContinueEnabled(model.isRunActive() || files.hasAutosave());
    }

    // ================================================================ AppActions: scores

    @Override
    public void exportScores() {
        if (leaderboard.isEmpty()) {
            showInfo("Nothing to export", "The leaderboard is empty.");
            return;
        }
        JFileChooser chooser = createCsvChooser();
        chooser.setSelectedFile(new File("signal_maze_scores.csv"));
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = withExtension(chooser.getSelectedFile().toPath(), "csv");
        if (Files.exists(target) && !confirm("'" + target.getFileName() + "' already exists. Overwrite it?")) {
            return;
        }
        List<ScoreEntry> entries = List.copyOf(leaderboard.getEntries());
        runInBackground("Exporting scores",
                () -> {
                    files.exportLeaderboard(entries, target);
                    return target;
                },
                saved -> showInfo("Export complete", entries.size() + " scores saved to\n" + saved));
    }

    @Override
    public void importScores() {
        JFileChooser chooser = createCsvChooser();
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path file = chooser.getSelectedFile().toPath();
        runInBackground("Importing scores", () -> files.importLeaderboard(file), result -> {
            leaderboard.addAll(result.data().getEntries());
            saveLeaderboard();
            frame.getLeaderboardPanel().setLeaderboard(leaderboard);
            String message = "Imported " + result.data().size() + " scores from " + file.getFileName() + ".";
            if (result.hasWarnings()) {
                showWarning("Import finished with problems",
                        message + "\nSkipped rows:\n" + formatList(result.warnings()));
            } else {
                showInfo("Import complete", message);
            }
        });
    }

    // ================================================================ AppActions: help, quit

    @Override
    public void showHelp() {
        String text = """
                <html><body style='width:380px'>
                <h2>How to play</h2>
                <p>You are a signal on a circuit board. Reach the <b>chip</b> in the bottom-right
                corner before the cooling bar drops to zero.</p>
                <ul>
                <li><b>WASD / arrows</b> - move along the glowing traces</li>
                <li><font color='#d63031'><b>Resistor</b></font> - slows you down for 2.5 s</li>
                <li><font color='#0984e3'><b>Capacitor</b></font> - speeds you up for 2.5 s</li>
                <li><font color='#c9a800'><b>Via</b></font> (yellow rings) - jump to the other
                board layer. Each layer has different traces, vias are at the same spots.</li>
                <li>Every completed level restores some cooling, the next board is bigger.</li>
                <li><b>Esc</b> - pause, <b>Ctrl+S / Ctrl+O</b> - save / load</li>
                </ul></body></html>""";
        boolean wasPlaying = model.pause();
        JOptionPane.showMessageDialog(frame, text, "How to play", JOptionPane.INFORMATION_MESSAGE);
        resumeIf(wasPlaying);
    }

    @Override
    public void showAbout() {
        showInfo("About", "Signal Maze\nJava Swing endterm project (OOP in Java)\nJava "
                + System.getProperty("java.version"));
    }

    @Override
    public void quit() {
        if (model.canSave()) {
            try {
                files.saveAutosave(model.createSnapshot());
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Autosave failed", e);
                if (!confirm("The current run could not be autosaved:\n" + e.getMessage()
                        + "\nQuit anyway?")) {
                    return;
                }
            }
        }
        game.stop();
        if (watcher != null) {
            watcher.close();
        }
        if (cloud != null) {
            cloud.close(); // stops the live stream, waits a moment for a score being sent
        }
        try {
            files.saveSettings(settings);
            files.saveProgress(progress);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not save settings/progress on exit", e);
            showError("Save failed", "Settings or progress could not be saved:\n" + e.getMessage());
        }
        frame.dispose();
        System.exit(0);
    }

    // ================================================================ called by GameController

    void onLevelReached(int level) {
        if (progress.updateBestLevel(level)) {
            saveProgressQuietly();
            frame.getGamePanel().getHud().setBestLevel(level);
        }
    }

    void onGameOver(int level) {
        if (model.getState() != GameState.GAME_OVER) {
            return; // the player already started something else
        }
        deleteAutosaveQuietly();
        String name = askPlayerName(level);
        int rank = 0;
        if (name != null) {
            ScoreEntry entry = new ScoreEntry(name, level, model.getDifficulty().getName(), LocalDate.now());
            leaderboard.add(entry);
            rank = leaderboard.rankOf(entry);
            saveLeaderboard();
            if (cloud != null) {
                cloud.submit(entry, this::showCloudMessage);
            }
        }
        String message = "Signal lost on level " + level + ".\nBest ever: level " + progress.getBestLevel()
                + (rank > 0 ? "\nLeaderboard rank: #" + rank : "");
        Object[] options = {"Play again", "Leaderboard", "Main menu"};
        int choice = JOptionPane.showOptionDialog(frame, message, "Game over",
                JOptionPane.DEFAULT_OPTION, JOptionPane.INFORMATION_MESSAGE, null, options, options[0]);
        switch (choice) {
            case 0 -> game.startNewRun(settings.getDifficulty());
            case 1 -> showLeaderboard();
            default -> showMainMenu();
        }
    }

    /** Asks until the name is valid. @return the name, or null if the user cancelled */
    private String askPlayerName(int level) {
        String suggestion = settings.getPlayerName();
        while (true) {
            Object input = JOptionPane.showInputDialog(frame,
                    "Signal lost on level " + level + ".\nEnter your name for the leaderboard:",
                    "Save score", JOptionPane.QUESTION_MESSAGE, null, null, suggestion);
            if (input == null) {
                return null;
            }
            try {
                String name = PlayerName.validate(input.toString());
                if (!name.equals(settings.getPlayerName())) {
                    settings.setPlayerName(name);
                    saveSettings();
                }
                return name;
            } catch (InvalidPlayerNameException e) {
                showError("Invalid name", e.getMessage());
                suggestion = input.toString();
            }
        }
    }

    /** Shows a story dialogue once per player (remembered in progress.properties). */
    void showDialogueOnce(String id) {
        if (!settings.isShowDialogues() || progress.hasSeen(id) || model.getState() != GameState.PLAYING) {
            return;
        }
        try {
            Dialogue dialogue = files.loadDialogue(id);
            model.pause();
            game.releaseKeys();
            new DialogueDialog(frame, dialogue).play();
            progress.markSeen(id);
            saveProgressQuietly();
        } catch (DialogueLoadException e) {
            // Not critical: the game goes on, the user gets a short note.
            LOG.log(Level.WARNING, e.getMessage(), e);
            progress.markSeen(e.getDialogueId()); // do not retry every time
            frame.getGamePanel().showStatus("Story text '" + id + "' is missing - continuing without it.");
        } finally {
            model.resume();
        }
    }

    // ================================================================ saving helpers

    private void saveSettings() {
        try {
            files.saveSettings(settings);
        } catch (AccessDeniedException e) {
            showError("Settings not saved", "No permission to write " + e.getFile());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Saving settings failed", e);
            showError("Settings not saved", "Could not write the settings file:\n" + e.getMessage());
        }
    }

    private void saveProgressQuietly() {
        try {
            files.saveProgress(progress);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Saving progress failed", e);
            if (!progressErrorShown) { // tell the user once, not on every level
                progressErrorShown = true;
                showError("Progress not saved", "Could not write the progress file:\n" + e.getMessage());
            }
        }
    }

    /** Saves in the background; the file is merged with scores other players wrote meanwhile. */
    private void saveLeaderboard() {
        List<ScoreEntry> entries = List.copyOf(leaderboard.getEntries());
        runInBackground("Saving the leaderboard", () -> files.saveLeaderboard(entries), merged -> {
            leaderboard = merged;
            frame.getLeaderboardPanel().setLeaderboard(leaderboard);
            LOG.info("Leaderboard saved (" + merged.size() + " entries)");
        });
    }

    // ================================================================ live leaderboard

    /** Where the leaderboard lives and how to describe it to the user. */
    private record LeaderboardLocation(Path folder, String description) {
    }

    /**
     * Priority: 1) folder the player chose personally, 2) Google Drive folder from the
     * project config (data/shared-leaderboard.properties), 3) local data folder.
     * Scans drives, so call it from a background thread.
     */
    private LeaderboardLocation locateLeaderboard(Settings s) throws IOException {
        if (!s.getLeaderboardFolder().isEmpty()) {
            Path own = Paths.get(s.getLeaderboardFolder());
            return new LeaderboardLocation(own, "LIVE  shared: " + own);
        }
        String driveFolder = files.loadSharedDriveFolder();
        if (driveFolder.isEmpty()) {
            return new LeaderboardLocation(null, "LIVE  local file");
        }
        return GoogleDriveLocator.find(driveFolder)
                .map(path -> new LeaderboardLocation(path, "LIVE  Google Drive: " + path))
                .orElseGet(() -> new LeaderboardLocation(null,
                        "LOCAL  (Google Drive folder '" + driveFolder + "' not found on this PC)"));
    }

    private void applyLeaderboardLocation(LeaderboardLocation location) {
        files.setLeaderboardFolder(location.folder());
        leaderboardSource = location.description();
        LOG.info("Leaderboard: " + location.description());
    }

    /** (Re)starts watching the leaderboard file for changes made by other players. */
    private void startLeaderboardWatcher() {
        if (watcher != null) {
            watcher.close();
        }
        // The watcher thread calls back from the background: hop to the EDT first.
        watcher = new LeaderboardWatcher(files.getLeaderboardFile(),
                () -> SwingUtilities.invokeLater(this::reloadLeaderboardLive));
        watcher.start();
        updateLiveLabel();
    }

    private void updateLiveLabel() {
        String text = cloud == null ? leaderboardSource
                : "CLOUD " + cloudStatus + "  (" + cloud.describe() + ")";
        frame.getLeaderboardPanel().setLiveSource(text);
    }

    /**
     * Puts a new score list into the table and tells the player about scores new to us.
     *
     * @return the scores we did not know before
     */
    private List<ScoreEntry> mergeScores(List<ScoreEntry> incoming, boolean replace, boolean announce) {
        // HashSet: fast "did we already know this score?" check
        Set<ScoreEntry> known = new HashSet<>(leaderboard.getEntries());
        List<ScoreEntry> fresh = incoming.stream()
                .filter(e -> !known.contains(e))
                .sorted()
                .toList();
        if (replace) {
            leaderboard = new Leaderboard();
        }
        leaderboard.addAll(incoming);
        frame.getLeaderboardPanel().setLeaderboard(leaderboard);
        if (announce && !fresh.isEmpty()) {
            ScoreEntry best = fresh.get(0);
            String news = "New score: " + best.playerName() + " reached level " + best.level()
                    + (fresh.size() > 1 ? " (+" + (fresh.size() - 1) + " more)" : "");
            LOG.info("Live update: " + news);
            frame.getLeaderboardPanel().showNews(news);
            frame.getGamePanel().showStatus(news);
        }
        return fresh;
    }

    // ================================================================ cloud leaderboard

    /** Connects to the Firebase leaderboard from data/cloud.properties (empty = off). */
    private void startCloud(String url) {
        if (cloud != null) {
            cloud.close();
            cloud = null;
        }
        cloudSnapshotSeen = false;
        if (url == null || url.isBlank()) {
            updateLiveLabel();
            return;
        }
        try {
            cloud = new CloudScoreService(new FirebaseLeaderboard(url), files, files.getCloudOutboxFile());
        } catch (IllegalArgumentException e) {
            LOG.warning("Cloud leaderboard is off: " + e.getMessage());
            showWarning("Cloud leaderboard is off", "data/cloud.properties: " + e.getMessage());
            updateLiveLabel();
            return;
        }
        CloudScoreService current = cloud;
        cloudStatus = "connecting...";
        updateLiveLabel();
        // Both callbacks come from background threads: hop to the EDT before touching Swing.
        current.startLive(
                scores -> SwingUtilities.invokeLater(() -> onCloudScores(current, scores)),
                status -> SwingUtilities.invokeLater(() -> onCloudStatus(current, status)));
        current.retryOutbox(this::showCloudMessage); // scores left from an offline session
    }

    private void onCloudScores(CloudScoreService source, List<ScoreEntry> scores) {
        if (source != cloud) {
            return; // an old connection that is being closed
        }
        boolean announce = cloudSnapshotSeen;
        cloudSnapshotSeen = true;
        if (!mergeScores(scores, false, announce).isEmpty()) {
            saveLeaderboard(); // keep a local copy for offline play
        }
    }

    private void onCloudStatus(CloudScoreService source, String status) {
        if (source != cloud) {
            return;
        }
        cloudStatus = status;
        updateLiveLabel();
    }

    private void showCloudMessage(String message) {
        SwingUtilities.invokeLater(() -> {
            LOG.info(message);
            frame.getGamePanel().showStatus(message);
            frame.getLeaderboardPanel().showNews(message);
        });
    }

    @Override
    public void configureCloud() {
        String current;
        try {
            current = files.loadCloudUrl();
        } catch (IOException e) {
            current = "";
        }
        Object input = JOptionPane.showInputDialog(frame,
                "Firebase Realtime Database address for the shared online leaderboard,\n"
                        + "for example https://my-game-default-rtdb.firebaseio.com\n"
                        + "It is saved in data/cloud.properties, so every copy of the project uses it.\n"
                        + "Leave empty to turn the cloud off.",
                "Cloud leaderboard", JOptionPane.QUESTION_MESSAGE, null, null, current);
        if (input == null) {
            return;
        }
        String url = input.toString().trim();
        if (!url.isEmpty()) {
            try {
                new FirebaseLeaderboard(url).close(); // only checks the address format
            } catch (IllegalArgumentException e) {
                showError("Wrong address", e.getMessage());
                return;
            }
        }
        runInBackground("Connecting to the cloud", () -> {
            files.saveCloudUrl(url);
            if (url.isEmpty()) {
                return List.<ScoreEntry>of();
            }
            return new FirebaseLeaderboard(url).fetchAll(); // test the connection once
        }, scores -> {
            startCloud(url);
            if (!url.isEmpty()) {
                showInfo("Cloud leaderboard", "Connected. Scores in the cloud: " + scores.size());
            }
        });
    }

    /** Reloads the file after a change and announces scores that are new to us. */
    private void reloadLeaderboardLive() {
        new SwingWorker<LoadResult<Leaderboard>, Void>() {
            @Override
            protected LoadResult<Leaderboard> doInBackground() throws IOException {
                return files.loadLeaderboard();
            }

            @Override
            protected void done() {
                try {
                    LoadResult<Leaderboard> result = get();
                    if (result.data().isEmpty() && result.hasWarnings()) {
                        return; // file half-written or damaged: keep what we have
                    }
                    mergeScores(result.data().getEntries(), true, true);
                } catch (ExecutionException e) {
                    LOG.log(Level.WARNING, "Live leaderboard refresh failed", e.getCause()); // silent: retried on next change
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    @Override
    public void chooseLeaderboardFolder() {
        Object[] options = {"Choose folder...", "Use project default", "Cancel"};
        int choice = JOptionPane.showOptionDialog(frame,
                "Put the leaderboard in a folder that all players sync (Google Drive, OneDrive,\n"
                        + "a network share) and everyone sees new scores live.\n\n"
                        + "Now: " + leaderboardSource + "\n"
                        + "File: " + files.getLeaderboardFile().toAbsolutePath(),
                "Shared leaderboard", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                null, options, options[0]);
        if (choice == 1) {
            settings.setLeaderboardFolder(""); // project config (Google Drive) or local file
            saveSettings();
            relocateLeaderboard();
            return;
        }
        if (choice != 0) {
            return;
        }
        JFileChooser chooser = new JFileChooser(files.getLeaderboardFile().toAbsolutePath().getParent().toFile());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setDialogTitle("Folder for the shared leaderboard");
        if (chooser.showDialog(frame, "Use this folder") != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path folder = chooser.getSelectedFile().toPath();
        if (!Files.isDirectory(folder) || !Files.isWritable(folder)) {
            showError("Folder not usable", "Cannot write to this folder:\n" + folder);
            return;
        }
        Optional<String> inDrive = GoogleDriveLocator.relativeName(folder);
        if (inDrive.isPresent() && confirm("This folder is in Google Drive: '" + inDrive.get() + "'.\n"
                + "Make it the default for every copy of the project?\n"
                + "(saved in data/shared-leaderboard.properties, found automatically on each PC)")) {
            try {
                files.saveSharedDriveFolder(inDrive.get());
                settings.setLeaderboardFolder("");
            } catch (IOException e) {
                showError("Not saved", "Could not write the project config:\n" + e.getMessage());
                settings.setLeaderboardFolder(folder.toAbsolutePath().toString());
            }
        } else {
            settings.setLeaderboardFolder(folder.toAbsolutePath().toString()); // only for this player
        }
        saveSettings();
        relocateLeaderboard();
    }

    /** Finds the leaderboard location again, merges our scores into it and watches it. */
    private void relocateLeaderboard() {
        runInBackground("Connecting the leaderboard", () -> locateLeaderboard(settings), location -> {
            applyLeaderboardLocation(location);
            saveLeaderboard(); // our scores are merged into the new file
            startLeaderboardWatcher();
            showInfo("Leaderboard", location.description());
        });
    }

    private void deleteAutosaveQuietly() {
        try {
            files.deleteAutosave();
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Could not delete the autosave", e);
        }
    }

    private void resumeIf(boolean wasPlaying) {
        if (wasPlaying) {
            model.resume();
        }
    }

    // ================================================================ background work

    private <T> void runInBackground(String action, Callable<T> task, Consumer<T> onSuccess) {
        runInBackground(action, task, onSuccess, () -> {
        });
    }

    /**
     * Runs {@code task} on a SwingWorker thread so the GUI never freezes on file I/O.
     * {@code done()} runs on the Event Dispatch Thread, so it may safely update Swing.
     *
     * @param <T> type of the task result
     */
    private <T> void runInBackground(String action, Callable<T> task, Consumer<T> onSuccess,
                                     Runnable always) {
        frame.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception {
                return task.call();
            }

            @Override
            protected void done() {
                frame.setCursor(Cursor.getDefaultCursor());
                try {
                    onSuccess.accept(get());
                } catch (ExecutionException e) {
                    showFileError(action, e.getCause()); // the real exception from the task
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    LOG.log(Level.WARNING, action + " was interrupted", e);
                } catch (CancellationException e) {
                    LOG.info(action + " was cancelled");
                } finally {
                    always.run();
                }
            }
        }.execute();
    }

    /** Turns an exception into a message the user can understand. */
    private void showFileError(String action, Throwable cause) {
        String message;
        if (cause instanceof NoSuchFileException e) {
            message = "File not found:\n" + e.getFile();
        } else if (cause instanceof AccessDeniedException e) {
            message = "No permission to access:\n" + e.getFile();
        } else if (cause instanceof CorruptedDataException e) {
            message = "The file is damaged or has the wrong format.\n" + e.getMessage();
        } else if (cause instanceof CloudSyncException e) {
            message = "The cloud leaderboard answered with an error (HTTP " + e.getStatusCode() + "):" + NL
                    + e.getMessage();
        } else if (cause instanceof ConnectException || cause instanceof UnknownHostException
                || cause instanceof HttpTimeoutException) {
            message = "No connection to the server. Check the internet and the address." + NL + cause.getMessage();
        } else if (cause instanceof IOException e) {
            message = "A file error occurred:\n" + e.getMessage();
        } else {
            message = "Unexpected error: " + cause;
        }
        boolean expected = cause instanceof IOException || cause instanceof SignalMazeException;
        LOG.log(expected ? Level.WARNING : Level.SEVERE, action + " failed", cause);
        showError(action + " failed", message);
    }

    // ================================================================ small GUI helpers

    private JFileChooser createSaveChooser() {
        JFileChooser chooser = new JFileChooser(files.getSavesDir().toFile());
        chooser.setFileFilter(new FileNameExtensionFilter(
                "Signal Maze saves (*." + FileManager.SAVE_EXTENSION + ")", FileManager.SAVE_EXTENSION));
        return chooser;
    }

    private JFileChooser createCsvChooser() {
        JFileChooser chooser = new JFileChooser(files.getDataDir().toFile());
        chooser.setFileFilter(new FileNameExtensionFilter("CSV files (*.csv)", "csv"));
        return chooser;
    }

    private static Path withExtension(Path path, String extension) {
        String name = path.getFileName().toString();
        return name.toLowerCase().endsWith("." + extension) ? path : path.resolveSibling(name + "." + extension);
    }

    private static String formatList(List<String> items) {
        List<String> shown = items.subList(0, Math.min(items.size(), MAX_WARNINGS_SHOWN));
        String text = "- " + String.join("\n- ", shown);
        return items.size() > shown.size() ? text + "\n... and " + (items.size() - shown.size()) + " more" : text;
    }

    private boolean confirm(String question) {
        return JOptionPane.showConfirmDialog(frame, question, "Confirm",
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void showInfo(String title, String message) {
        JOptionPane.showMessageDialog(frame, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    private void showWarning(String title, String message) {
        JOptionPane.showMessageDialog(frame, message, title, JOptionPane.WARNING_MESSAGE);
    }

    private void showError(String title, String message) {
        JOptionPane.showMessageDialog(frame, message, title, JOptionPane.ERROR_MESSAGE);
    }
}
