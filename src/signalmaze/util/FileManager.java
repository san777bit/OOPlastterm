package signalmaze.util;

import signalmaze.exceptions.CorruptedDataException;
import signalmaze.exceptions.DialogueLoadException;
import signalmaze.exceptions.InvalidPlayerNameException;
import signalmaze.model.Dialogue;
import signalmaze.model.DialogueLine;
import signalmaze.model.DifficultyStrategy;
import signalmaze.model.GameModel;
import signalmaze.model.GameSnapshot;
import signalmaze.model.Leaderboard;
import signalmaze.model.Progress;
import signalmaze.model.ScoreEntry;
import signalmaze.model.Settings;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.EOFException;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.PrintWriter;
import java.io.StreamCorruptedException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Scanner;
import java.util.Set;
import java.util.logging.Logger;

// Pattern: Singleton
/**
 * All file input/output of the game in one place. A single instance is enough:
 * it owns the data folder layout, and two instances could write the same file at once.
 *
 * <p>Paths are relative ({@code data/...}), never absolute. Methods do not show any
 * GUI; they throw specific exceptions and the controller decides what to tell the user.
 *
 * <p>Formats: settings and progress use {@link Properties} (java.nio.file),
 * the leaderboard uses CSV (BufferedReader/BufferedWriter), dialogues are text read
 * with {@link Scanner}, save games use Java serialization.
 */
public final class FileManager {

    public static final String SAVE_EXTENSION = "sms";
    public static final String CSV_HEADER = "player,level,difficulty,date";

    private static final Logger LOG = AppLog.get(FileManager.class);
    /** Only our own classes and JDK classes may be deserialized (security). */
    private static final ObjectInputFilter SAVE_FILTER =
            ObjectInputFilter.Config.createFilter("maxdepth=20;signalmaze.**;java.base/*;!*");

    private static FileManager instance;

    private final Path dataDir;
    private final Path savesDir;
    private final Path dialoguesDir;
    /** Can point to a shared folder (OneDrive, network drive) for a live leaderboard. */
    private Path leaderboardFolder;
    private final Path progressFile;
    private final Path settingsFile;
    private final Path autosaveFile;

    private FileManager(Path dataDir) {
        this.dataDir = dataDir;
        this.savesDir = dataDir.resolve("saves");
        this.dialoguesDir = dataDir.resolve("dialogues");
        this.leaderboardFolder = dataDir;
        this.progressFile = dataDir.resolve("progress.properties");
        this.settingsFile = dataDir.resolve("settings.properties");
        this.autosaveFile = savesDir.resolve("autosave." + SAVE_EXTENSION);
    }

    public static synchronized FileManager getInstance() {
        if (instance == null) {
            instance = new FileManager(Paths.get("data"));
        }
        return instance;
    }

    public Path getDataDir() {
        return dataDir;
    }

    /** @param folder shared folder, or {@code null}/empty for the default data folder */
    public synchronized void setLeaderboardFolder(Path folder) {
        this.leaderboardFolder = folder == null ? dataDir : folder;
    }

    public synchronized Path getLeaderboardFile() {
        return leaderboardFolder.resolve("leaderboard.csv");
    }

    public synchronized boolean isLeaderboardShared() {
        return !leaderboardFolder.equals(dataDir);
    }

    /** @return the saves folder, created if possible (used as JFileChooser start folder) */
    public Path getSavesDir() {
        try {
            Files.createDirectories(savesDir);
        } catch (IOException e) {
            LOG.warning("Cannot create " + savesDir + ": " + e.getMessage());
        }
        return savesDir;
    }

    // ================================================================ settings

    public LoadResult<Settings> loadSettings() throws IOException {
        Settings settings = new Settings();
        if (!Files.exists(settingsFile)) {
            return LoadResult.clean(settings); // first launch: defaults, no warning
        }
        List<String> warnings = new ArrayList<>();
        Properties props = readProperties(settingsFile, warnings);

        String name = props.getProperty("playerName", Settings.DEFAULT_NAME);
        try {
            settings.setPlayerName(name);
        } catch (InvalidPlayerNameException e) {
            warnings.add("Settings: invalid player name '" + name + "', using the default.");
        }
        String difficulty = props.getProperty("difficulty", settings.getDifficultyName());
        if (DifficultyStrategy.find(difficulty).isEmpty()) {
            warnings.add("Settings: unknown difficulty '" + difficulty + "', using Normal.");
        }
        settings.setDifficultyName(difficulty);
        settings.setShowDialogues(parseBoolean(props, "showDialogues", true, warnings));
        String folder = props.getProperty("leaderboardFolder", "").trim();
        if (!folder.isEmpty()) {
            try {
                if (Files.isDirectory(Paths.get(folder))) {
                    settings.setLeaderboardFolder(folder);
                } else {
                    warnings.add("Shared leaderboard folder not found: " + folder + ". Using the local one.");
                }
            } catch (InvalidPathException e) {
                warnings.add("Settings: invalid leaderboard folder '" + folder + "'. Using the local one.");
            }
        }
        return new LoadResult<>(settings, warnings);
    }

    // ================================================================ project-wide shared config

    /**
     * Reads data/shared-leaderboard.properties, which ships with the project.
     *
     * @return the Google Drive folder name for the shared leaderboard, or "" if none
     */
    public String loadSharedDriveFolder() throws IOException {
        Path file = dataDir.resolve("shared-leaderboard.properties");
        if (!Files.exists(file)) {
            return "";
        }
        List<String> ignored = new ArrayList<>();
        return readProperties(file, ignored).getProperty("googleDriveFolder", "").trim();
    }

    public void saveSharedDriveFolder(String folder) throws IOException {
        Properties props = new Properties();
        props.setProperty("googleDriveFolder", folder == null ? "" : folder.trim());
        writeProperties(dataDir.resolve("shared-leaderboard.properties"), props,
                "Project-wide leaderboard: folder inside Google Drive (found automatically on every PC)");
    }

    // ================================================================ cloud leaderboard

    /**
     * Reads data/cloud.properties, which ships with the project, so every copy of the
     * game uses the same online leaderboard.
     *
     * @return the Firebase Realtime Database address, or "" if the cloud is not set up
     */
    public String loadCloudUrl() throws IOException {
        Path file = dataDir.resolve("cloud.properties");
        if (!Files.exists(file)) {
            return "";
        }
        List<String> ignored = new ArrayList<>();
        return readProperties(file, ignored).getProperty("firebaseUrl", "").trim();
    }

    public void saveCloudUrl(String url) throws IOException {
        Properties props = new Properties();
        props.setProperty("firebaseUrl", url == null ? "" : url.trim());
        writeProperties(dataDir.resolve("cloud.properties"), props,
                "Shared online leaderboard: Firebase Realtime Database address (empty = off)");
    }

    /** File for scores that could not be sent (no internet); they are sent later. */
    public Path getCloudOutboxFile() {
        return dataDir.resolve("cloud-outbox.csv");
    }

    /** Reads a plain list of score rows (no header); broken rows are dropped with a log entry. */
    public List<ScoreEntry> loadScoreList(Path file) throws IOException {
        List<ScoreEntry> entries = new ArrayList<>();
        if (!Files.exists(file)) {
            return entries;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            try {
                entries.add(ScoreEntry.fromCsv(line));
            } catch (CorruptedDataException e) {
                LOG.warning("Dropped broken row in " + file.getFileName() + ": " + e.getMessage());
            }
        }
        return entries;
    }

    /** Writes a plain list of score rows; an empty list deletes the file. */
    public synchronized void saveScoreList(Path file, List<ScoreEntry> entries) throws IOException {
        if (entries.isEmpty()) {
            Files.deleteIfExists(file);
            return;
        }
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.write(file, entries.stream().map(ScoreEntry::toCsv).toList(), StandardCharsets.UTF_8);
    }

    public void saveSettings(Settings settings) throws IOException {
        Properties props = new Properties();
        props.setProperty("playerName", settings.getPlayerName());
        props.setProperty("difficulty", settings.getDifficultyName());
        props.setProperty("showDialogues", Boolean.toString(settings.isShowDialogues()));
        props.setProperty("leaderboardFolder", settings.getLeaderboardFolder());
        writeProperties(settingsFile, props, "Signal Maze settings");
    }

    // ================================================================ progress

    public LoadResult<Progress> loadProgress() throws IOException {
        Progress progress = new Progress();
        if (!Files.exists(progressFile)) {
            return LoadResult.clean(progress);
        }
        List<String> warnings = new ArrayList<>();
        Properties props = readProperties(progressFile, warnings);
        String best = props.getProperty("bestLevel", "1");
        try {
            progress.setBestLevel(Integer.parseInt(best.trim()));
        } catch (NumberFormatException e) {
            warnings.add("Progress: best level '" + best + "' is not a number, reset to 1.");
        } catch (IllegalArgumentException e) {
            warnings.add("Progress: " + e.getMessage() + ", reset to 1.");
        }
        String seen = props.getProperty("seenDialogues", "");
        Arrays.stream(seen.split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .forEach(progress::markSeen);
        return new LoadResult<>(progress, warnings);
    }

    public void saveProgress(Progress progress) throws IOException {
        Properties props = new Properties();
        props.setProperty("bestLevel", Integer.toString(progress.getBestLevel()));
        props.setProperty("seenDialogues", String.join(",", progress.getSeenDialogues()));
        writeProperties(progressFile, props, "Signal Maze progress");
    }

    private Properties readProperties(Path file, List<String> warnings) throws IOException {
        Properties props = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (CharacterCodingException | IllegalArgumentException e) {
            // not text, or a broken \\u escape: ignore the file content, use defaults
            warnings.add(file.getFileName() + " is damaged and was ignored.");
            LOG.warning("Damaged properties file " + file + ": " + e);
            return new Properties();
        }
        return props;
    }

    private void writeProperties(Path file, Properties props, String comment) throws IOException {
        Files.createDirectories(dataDir);
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            props.store(writer, comment);
        }
    }

    private static boolean parseBoolean(Properties props, String key, boolean fallback,
                                        List<String> warnings) {
        String value = props.getProperty(key);
        if (value == null) {
            return fallback;
        }
        if (value.trim().equalsIgnoreCase("true") || value.trim().equalsIgnoreCase("false")) {
            return Boolean.parseBoolean(value.trim());
        }
        warnings.add("Settings: '" + key + "=" + value + "' is not true/false, using " + fallback + ".");
        return fallback;
    }

    // ================================================================ leaderboard (CSV)

    public LoadResult<Leaderboard> loadLeaderboard() throws IOException {
        Path file = getLeaderboardFile();
        if (!Files.exists(file)) {
            return LoadResult.clean(new Leaderboard());
        }
        try {
            return readLeaderboardCsv(file);
        } catch (CorruptedDataException e) {
            return new LoadResult<>(new Leaderboard(),
                    List.of("Leaderboard: " + e.getMessage() + " An empty leaderboard is used."));
        }
    }

    /**
     * Saves our scores without losing scores written by other players into the same
     * (shared) file meanwhile:
     * <ol>
     *   <li>lock {@code leaderboard.lock} so two game windows cannot write at once,</li>
     *   <li>read what is in the file now and merge it with our entries,</li>
     *   <li>keep the old file as .bak, write a temp file, then move it in one step.</li>
     * </ol>
     * {@code synchronized} protects against two threads of this program; the
     * {@link FileLock} protects against other programs (another game window).
     *
     * @return the merged leaderboard that is now in the file
     */
    public synchronized Leaderboard saveLeaderboard(List<ScoreEntry> ourEntries) throws IOException {
        Path folder = leaderboardFolder;
        Path file = getLeaderboardFile();
        Files.createDirectories(folder);
        try (FileChannel channel = FileChannel.open(folder.resolve("leaderboard.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock lock = channel.lock()) {
            // LinkedHashSet: union of both lists without duplicate rows.
            Set<ScoreEntry> union = new LinkedHashSet<>(ourEntries);
            if (Files.exists(file)) {
                try {
                    union.addAll(readLeaderboardCsv(file).data().getEntries());
                } catch (CorruptedDataException e) {
                    LOG.warning("Existing leaderboard is damaged and will be replaced: " + e.getMessage());
                }
                Files.copy(file, folder.resolve("leaderboard.csv.bak"), StandardCopyOption.REPLACE_EXISTING);
            }
            Leaderboard merged = new Leaderboard();
            merged.addAll(union);

            Path temp = folder.resolve("leaderboard.csv.tmp");
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                writer.write(CSV_HEADER);
                writer.newLine();
                for (ScoreEntry entry : merged.getEntries()) {
                    writer.write(entry.toCsv());
                    writer.newLine();
                }
            }
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            return merged;
        }
    }

    /** Export to a file chosen by the user (PrintWriter example). */
    public void exportLeaderboard(List<ScoreEntry> entries, Path target) throws IOException {
        try (PrintWriter out = new PrintWriter(Files.newBufferedWriter(target, StandardCharsets.UTF_8))) {
            out.println(CSV_HEADER);
            for (ScoreEntry entry : entries) {
                out.println(entry.toCsv());
            }
            // PrintWriter never throws; it only remembers that an error happened.
            if (out.checkError()) {
                throw new IOException("Could not write all data to " + target.getFileName());
            }
        }
    }

    public LoadResult<Leaderboard> importLeaderboard(Path file)
            throws IOException, CorruptedDataException {
        LoadResult<Leaderboard> result = readLeaderboardCsv(file);
        if (result.data().isEmpty() && result.hasWarnings()) {
            throw new CorruptedDataException(
                    "'" + file.getFileName() + "' contains no valid score rows.");
        }
        return result;
    }

    /** Reads valid rows and collects a warning for every broken row. */
    private LoadResult<Leaderboard> readLeaderboardCsv(Path file)
            throws IOException, CorruptedDataException {
        Leaderboard board = new Leaderboard();
        List<String> warnings = new ArrayList<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            int lineNumber = 0;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()
                        || (lineNumber == 1 && line.trim().equalsIgnoreCase(CSV_HEADER))) {
                    continue;
                }
                try {
                    board.add(ScoreEntry.fromCsv(line));
                } catch (CorruptedDataException e) {
                    warnings.add("Line " + lineNumber + ": " + e.getMessage());
                    LOG.warning(file.getFileName() + " line " + lineNumber + ": " + e.getMessage());
                }
            }
        } catch (CharacterCodingException e) {
            throw new CorruptedDataException("'" + file.getFileName() + "' is not a text file.", e);
        }
        return new LoadResult<>(board, warnings);
    }

    // ================================================================ dialogues

    /**
     * Reads data/dialogues/&lt;id&gt;.txt. Format: one {@code SPEAKER|text} per line,
     * lines starting with # are comments.
     */
    public Dialogue loadDialogue(String id) throws DialogueLoadException {
        Path file = dialoguesDir.resolve(id + ".txt");
        List<DialogueLine> lines = new ArrayList<>();
        try (Scanner scanner = new Scanner(file, StandardCharsets.UTF_8)) {
            int lineNumber = 0;
            while (scanner.hasNextLine()) {
                lineNumber++;
                String line = scanner.nextLine().strip();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                int separator = line.indexOf('|');
                if (separator < 0) {
                    LOG.warning(file + " line " + lineNumber + " has no '|', skipped");
                    continue;
                }
                lines.add(new DialogueLine(line.substring(0, separator).strip(),
                        line.substring(separator + 1).strip()));
            }
            if (scanner.ioException() != null) { // Scanner hides read errors otherwise
                throw scanner.ioException();
            }
        } catch (NoSuchFileException e) {
            throw new DialogueLoadException(id, "Dialogue file not found: " + file, e);
        } catch (IOException e) {
            throw new DialogueLoadException(id,
                    "Could not read dialogue '" + id + "': " + e.getMessage(), e);
        }
        if (lines.isEmpty()) {
            throw new DialogueLoadException(id, "Dialogue '" + id + "' has no lines.", null);
        }
        return new Dialogue(id, lines);
    }

    // ================================================================ save games (serialization)

    public void saveGame(GameSnapshot snapshot, Path file) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (ObjectOutputStream out = new ObjectOutputStream(
                new BufferedOutputStream(Files.newOutputStream(file)))) {
            out.writeObject(snapshot);
        }
    }

    public GameSnapshot loadGame(Path file) throws IOException, CorruptedDataException {
        if (Files.size(file) == 0) { // throws NoSuchFileException if missing
            throw new CorruptedDataException("The save file is empty.");
        }
        try (ObjectInputStream in = new ObjectInputStream(
                new BufferedInputStream(Files.newInputStream(file)))) {
            in.setObjectInputFilter(SAVE_FILTER);
            Object data = in.readObject();
            if (data instanceof GameSnapshot snapshot) {
                GameModel.validate(snapshot);
                return snapshot;
            }
            throw new CorruptedDataException("This file is not a Signal Maze save.");
        } catch (StreamCorruptedException | EOFException e) {
            throw new CorruptedDataException("The save file is damaged or incomplete.", e);
        } catch (InvalidClassException e) {
            throw new CorruptedDataException(
                    "The save file was made by another version of the game or contains unknown data.", e);
        } catch (ClassNotFoundException e) {
            throw new CorruptedDataException("The save file contains unknown data.", e);
        }
    }

    public void saveAutosave(GameSnapshot snapshot) throws IOException {
        saveGame(snapshot, autosaveFile);
    }

    public boolean hasAutosave() {
        return Files.isRegularFile(autosaveFile);
    }

    public GameSnapshot loadAutosave() throws IOException, CorruptedDataException {
        return loadGame(autosaveFile);
    }

    public void deleteAutosave() throws IOException {
        Files.deleteIfExists(autosaveFile);
    }
}
