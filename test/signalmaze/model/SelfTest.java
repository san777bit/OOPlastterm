package signalmaze.model;

import signalmaze.exceptions.CorruptedDataException;
import signalmaze.exceptions.InvalidPlayerNameException;
import signalmaze.util.FileManager;
import signalmaze.util.LoadResult;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Small dependency-free test runner (no JUnit needed). Run with test.bat.
 * Lives in package signalmaze.model to reach package-private helpers.
 */
public final class SelfTest {

    private static int passed;
    private static int failed;

    public static void main(String[] args) throws Exception {
        mazeIsPerfect();
        canStepRespectsBounds();
        playerNameValidation();
        scoreCsvParsing();
        leaderboardSortingAndQuery();
        heatRunsOutAndObserverIsNotified();
        reachingGoalCompletesLevel();
        snapshotRoundTrip();
        corruptedSaveFilesAreRejected();
        brokenCsvRowsAreSkipped();
        difficultyLookup();
        sharedLeaderboardMergesScores();
        watcherSeesFileChanges();
        signalmaze.cloud.CloudSelfTest.run(SelfTest::check); // online leaderboard

        System.out.println();
        System.out.println("Passed: " + passed + ", failed: " + failed);
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------------------------------------------------------------- tests

    private static void mazeIsPerfect() {
        Maze maze = MazeGenerator.generate(15, 9, new Random(42));
        // BFS from the start must reach every cell; a perfect maze has cells-1 passages.
        Set<Cell> seen = new HashSet<>();
        Deque<Cell> queue = new ArrayDeque<>();
        queue.add(new Cell(0, 0));
        seen.add(new Cell(0, 0));
        int passages = 0;
        while (!queue.isEmpty()) {
            Cell c = queue.poll();
            for (Direction d : Direction.values()) {
                if (maze.canStep(c, d)) {
                    passages++;
                    if (seen.add(c.step(d))) {
                        queue.add(c.step(d));
                    }
                }
            }
        }
        check(seen.size() == 15 * 9, "maze: every cell reachable");
        check(passages / 2 == 15 * 9 - 1, "maze: exactly cells-1 passages (no loops)");
        check(maze.isValid(), "maze: wall masks valid");
    }

    private static void canStepRespectsBounds() {
        Maze maze = MazeGenerator.generate(3, 3, new Random(1));
        check(!maze.canStep(new Cell(0, 0), Direction.NORTH), "maze: cannot leave through the top");
        check(!maze.canStep(new Cell(0, 0), Direction.WEST), "maze: cannot leave through the left");
        check(!maze.canStep(new Cell(5, 5), Direction.EAST), "maze: outside cell cannot move");
    }

    private static void playerNameValidation() {
        expectNameError("");
        expectNameError("   ");
        expectNameError("a,b");
        expectNameError("x".repeat(17));
        try {
            check(PlayerName.validate("  Sanzhar_1 ").equals("Sanzhar_1"), "name: trimmed valid name");
        } catch (InvalidPlayerNameException e) {
            check(false, "name: valid name rejected: " + e.getMessage());
        }
    }

    private static void scoreCsvParsing() throws CorruptedDataException {
        ScoreEntry e = ScoreEntry.fromCsv("Ann,7,Hard,2026-12-01");
        check(e.level() == 7 && e.difficulty().equals("Hard"), "csv: valid row parsed");
        check(ScoreEntry.fromCsv(e.toCsv()).equals(e), "csv: toCsv/fromCsv round trip");
        expectCorrupted("Ann,seven,Hard,2026-12-01");
        expectCorrupted("Ann,7,Hard");
        expectCorrupted("Ann,7,Hard,yesterday");
        expectCorrupted(",7,Hard,2026-12-01");
        expectCorrupted("Ann,-3,Hard,2026-12-01");
    }

    private static void leaderboardSortingAndQuery() {
        Leaderboard board = new Leaderboard();
        board.add(new ScoreEntry("Bob", 3, "Normal", LocalDate.of(2026, 1, 2)));
        board.add(new ScoreEntry("ann", 9, "Normal", LocalDate.of(2026, 1, 5)));
        board.add(new ScoreEntry("Cid", 9, "Easy", LocalDate.of(2026, 1, 1)));
        List<ScoreEntry> entries = board.getEntries();
        check(entries.get(0).playerName().equals("Cid"), "leaderboard: tie broken by earlier date");
        check(entries.get(2).playerName().equals("Bob"), "leaderboard: lowest level last");
        check(board.query("AN", ScoreEntry.BY_LEVEL).size() == 1, "leaderboard: case-insensitive search");
        check(board.query("", ScoreEntry.BY_NAME).get(0).playerName().equals("ann"), "leaderboard: sort by name");
        for (int i = 0; i < 30; i++) {
            board.add(new ScoreEntry("P" + i, 1, "Easy", LocalDate.of(2026, 2, 1)));
        }
        check(board.size() == Leaderboard.MAX_ENTRIES, "leaderboard: trimmed to max size");
        check(board.getEntries().get(0).level() == 9, "leaderboard: best entries kept");
    }

    private static void heatRunsOutAndObserverIsNotified() {
        GameModel model = new GameModel(new Random(3));
        int[] gameOverLevel = {0};
        model.addListener(new GameListener() {
            @Override
            public void gameOver(int level) {
                gameOverLevel[0] = level;
            }
        });
        model.startNewRun(new NormalDifficulty());
        for (int i = 0; i < 400 && model.getState() == GameState.PLAYING; i++) {
            model.tick(0.1);
        }
        check(model.getState() == GameState.GAME_OVER, "model: overheating ends the run");
        check(gameOverLevel[0] == 1, "model: observer received gameOver(1)");
        check(!model.tryMove(Direction.EAST), "model: no moves after game over");
    }

    private static void reachingGoalCompletesLevel() {
        GameModel model = new GameModel(new Random(5));
        model.startNewRun(new EasyDifficulty());
        // Walk to the chip; vias may switch layers on the way.
        boolean done = walkToGoal(model);
        check(done, "model: goal reached by walking the maze");
        model.advanceLevel();
        check(model.getLevel() == 2 && model.getState() == GameState.PLAYING, "model: next level started");
    }

    private static void snapshotRoundTrip() throws Exception {
        GameModel model = new GameModel(new Random(7));
        model.startAtLevel(new HardDifficulty(), 4);
        model.tick(1.0);
        GameSnapshot snapshot = model.createSnapshot();
        Path file = Files.createTempFile("sm-test", ".sms");
        try {
            FileManager.getInstance().saveGame(snapshot, file);
            GameSnapshot loaded = FileManager.getInstance().loadGame(file);
            check(loaded.level() == 4 && loaded.difficultyName().equals("Hard"), "save: level and difficulty restored");
            check(Math.abs(loaded.heat() - snapshot.heat()) < 1e-9, "save: heat restored");
            GameModel other = new GameModel();
            other.restore(loaded);
            check(other.getState() == GameState.PLAYING && other.getLevel() == 4, "save: model restored and playing");
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static void corruptedSaveFilesAreRejected() throws IOException {
        Path empty = Files.createTempFile("sm-empty", ".sms");
        Path garbage = Files.createTempFile("sm-garbage", ".sms");
        Files.writeString(garbage, "this is not a save file", StandardCharsets.UTF_8);
        try {
            expectCorruptedSave(empty, "save: empty file rejected");
            expectCorruptedSave(garbage, "save: garbage file rejected");
            try {
                FileManager.getInstance().loadGame(empty.resolveSibling("does-not-exist.sms"));
                check(false, "save: missing file must throw");
            } catch (java.nio.file.NoSuchFileException e) {
                check(true, "save: missing file -> NoSuchFileException");
            } catch (CorruptedDataException e) {
                check(false, "save: missing file reported as corrupted");
            }
        } finally {
            Files.deleteIfExists(empty);
            Files.deleteIfExists(garbage);
        }
    }

    private static void brokenCsvRowsAreSkipped() throws Exception {
        Path csv = Files.createTempFile("sm-scores", ".csv");
        Files.writeString(csv, String.join("\n",
                FileManager.CSV_HEADER,
                "Ann,5,Normal,2026-11-30",
                "broken line",
                "Bob,abc,Normal,2026-11-30",
                "Cid,2,Easy,2026-12-01"), StandardCharsets.UTF_8);
        try {
            LoadResult<Leaderboard> result = FileManager.getInstance().importLeaderboard(csv);
            check(result.data().size() == 2, "csv import: 2 valid rows kept");
            check(result.warnings().size() == 2, "csv import: 2 warnings for broken rows");
        } finally {
            Files.deleteIfExists(csv);
        }
    }

    private static void difficultyLookup() {
        check(DifficultyStrategy.byName("hard") instanceof HardDifficulty, "difficulty: lookup ignores case");
        check(DifficultyStrategy.byName("nonsense") instanceof NormalDifficulty, "difficulty: unknown -> Normal");
        check(DifficultyStrategy.byName(null) instanceof NormalDifficulty, "difficulty: null -> Normal");
    }

    /** Two game windows that never saw each other's scores must not overwrite them. */
    private static void sharedLeaderboardMergesScores() throws Exception {
        Path folder = Files.createTempDirectory("sm-shared");
        FileManager files = FileManager.getInstance();
        try {
            files.setLeaderboardFolder(folder);
            ScoreEntry mine = new ScoreEntry("Me", 5, "Normal", LocalDate.of(2026, 12, 1));
            ScoreEntry friend = new ScoreEntry("Friend", 8, "Hard", LocalDate.of(2026, 12, 2));
            files.saveLeaderboard(List.of(mine));            // window 1
            Leaderboard merged = files.saveLeaderboard(List.of(friend)); // window 2, did not know "Me"
            check(merged.size() == 2, "live: merge kept both players' scores");
            check(files.loadLeaderboard().data().getEntries().get(0).equals(friend), "live: file sorted after merge");
            files.saveLeaderboard(List.of(mine, friend));
            check(files.loadLeaderboard().data().size() == 2, "live: no duplicate rows after re-save");
        } finally {
            files.setLeaderboardFolder(null);
            deleteTree(folder);
        }
    }

    private static void watcherSeesFileChanges() throws Exception {
        Path folder = Files.createTempDirectory("sm-watch");
        Path csv = folder.resolve("leaderboard.csv");
        java.util.concurrent.CountDownLatch changed = new java.util.concurrent.CountDownLatch(1);
        try (signalmaze.util.LeaderboardWatcher watcher =
                     new signalmaze.util.LeaderboardWatcher(csv, changed::countDown)) {
            watcher.start();
            Thread.sleep(300);
            Files.writeString(csv, String.join(System.lineSeparator(), FileManager.CSV_HEADER, "Ann,3,Easy,2026-12-07"), StandardCharsets.UTF_8);
            boolean noticed = changed.await(6, java.util.concurrent.TimeUnit.SECONDS);
            check(noticed, "live: watcher noticed a new leaderboard file");
        } finally {
            deleteTree(folder);
        }
    }

    private static void deleteTree(Path folder) throws IOException {
        try (var paths = Files.walk(folder)) {
            for (Path p : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Walks to the goal. After every step the path is planned again with BFS on the
     * current layer, because a via can switch layers (both layers are perfect mazes,
     * so the goal is always reachable).
     */
    private static boolean walkToGoal(GameModel model) {
        for (int frame = 0; frame < 5000 && model.getState() == GameState.PLAYING; frame++) {
            if (!model.isMoving()) {
                model.tryMove(nextStep(model.getCurrentLayer().getMaze(), model.getPlayerCell(), model.getGoal()));
            }
            model.tick(0.05);
        }
        return model.getState() == GameState.LEVEL_COMPLETE;
    }

    private static Direction nextStep(Maze maze, Cell from, Cell goal) {
        java.util.Map<Cell, Direction> firstStep = new java.util.HashMap<>();
        Deque<Cell> queue = new ArrayDeque<>();
        Set<Cell> seen = new HashSet<>();
        queue.add(from);
        seen.add(from);
        while (!queue.isEmpty()) {
            Cell c = queue.poll();
            if (c.equals(goal)) {
                return firstStep.get(c);
            }
            for (Direction d : Direction.values()) {
                Cell n = c.step(d);
                if (maze.canStep(c, d) && seen.add(n)) {
                    firstStep.put(n, c.equals(from) ? d : firstStep.get(c));
                    queue.add(n);
                }
            }
        }
        return null;
    }

    private static void expectNameError(String name) {
        try {
            PlayerName.validate(name);
            check(false, "name: '" + name + "' should be rejected");
        } catch (InvalidPlayerNameException e) {
            check(true, "name: rejected '" + (name.length() > 10 ? name.substring(0, 10) + "..." : name) + "'");
        }
    }

    private static void expectCorrupted(String row) {
        try {
            ScoreEntry.fromCsv(row);
            check(false, "csv: '" + row + "' should be rejected");
        } catch (CorruptedDataException e) {
            check(true, "csv: rejected '" + row + "' (" + e.getMessage() + ")");
        }
    }

    private static void expectCorruptedSave(Path file, String name) throws IOException {
        try {
            FileManager.getInstance().loadGame(file);
            check(false, name);
        } catch (CorruptedDataException e) {
            check(true, name + " (" + e.getMessage() + ")");
        }
    }

    private static void check(boolean ok, String name) {
        if (ok) {
            passed++;
            System.out.println("  ok   " + name);
        } else {
            failed++;
            System.out.println("  FAIL " + name);
        }
    }
}
