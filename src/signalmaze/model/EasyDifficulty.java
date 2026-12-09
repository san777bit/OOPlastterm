package signalmaze.model;

/** Smaller boards that grow slowly, slow overheating, big cooling bonus. */
public class EasyDifficulty extends AbstractDifficulty {

    public EasyDifficulty() {
        super("Easy");
    }

    @Override
    public int columnsFor(int level) {
        return Math.min(7 + (int) ((level - 1) * 0.6), MAX_COLS);
    }

    @Override
    public int rowsFor(int level) {
        return Math.min(5 + (int) ((level - 1) * 0.5), MAX_ROWS);
    }

    @Override
    public double heatDrainFor(int level) {
        return 2.0 + 0.2 * (level - 1);
    }

    @Override
    public int specialsPerTypeFor(int level) {
        return clamp(1 + level / 3, 1, 6);
    }

    @Override
    public double levelCompleteBonus() {
        return 45.0;
    }
}
