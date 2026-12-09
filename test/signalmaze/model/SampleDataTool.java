package signalmaze.model;

import signalmaze.util.FileManager;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;

/**
 * Creates the sample save games in data/saves for the project demo.
 * Run once with: java -cp out-test signalmaze.model.SampleDataTool
 */
public final class SampleDataTool {

    public static void main(String[] args) throws Exception {
        write(new NormalDifficulty(), 6, 11L, Paths.get("data", "saves", "sample_normal_level6.sms"));
        write(new HardDifficulty(), 10, 22L, Paths.get("data", "saves", "sample_hard_level10.sms"));
        System.out.println("Sample saves written to data/saves");
    }

    private static void write(DifficultyStrategy difficulty, int level, long seed, Path file) throws Exception {
        GameModel model = new GameModel(new Random(seed));
        model.startAtLevel(difficulty, level);
        model.tick(2.0); // a little heat already used
        FileManager.getInstance().saveGame(model.createSnapshot(), file);
    }
}
