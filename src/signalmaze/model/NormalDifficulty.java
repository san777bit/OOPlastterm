package signalmaze.model;

/** The original balance of the game. */
public class NormalDifficulty extends AbstractDifficulty {

    public NormalDifficulty() {
        super("Normal");
    }

    @Override
    public int columnsFor(int level) {
        return Math.min(8 + (level - 1), MAX_COLS);
    }

    @Override
    public int rowsFor(int level) {
        return Math.min(6 + (int) ((level - 1) * 0.7), MAX_ROWS);
    }

    @Override
    public double heatDrainFor(int level) {
        return 3.0 + 0.3 * (level - 1);
    }

    @Override
    public int specialsPerTypeFor(int level) {
        return clamp(1 + level / 2, 1, 8);
    }

    @Override
    public double levelCompleteBonus() {
        return 35.0;
    }
}
