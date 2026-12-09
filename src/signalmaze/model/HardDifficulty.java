package signalmaze.model;

/** Big boards from the start, fast overheating, small cooling bonus. */
public class HardDifficulty extends AbstractDifficulty {

    public HardDifficulty() {
        super("Hard");
    }

    @Override
    public int columnsFor(int level) {
        return Math.min(10 + (level - 1), MAX_COLS);
    }

    @Override
    public int rowsFor(int level) {
        return Math.min(7 + (int) ((level - 1) * 0.8), MAX_ROWS);
    }

    @Override
    public double heatDrainFor(int level) {
        return 4.0 + 0.45 * (level - 1);
    }

    @Override
    public int specialsPerTypeFor(int level) {
        return clamp(2 + level / 2, 2, 10);
    }

    @Override
    public double levelCompleteBonus() {
        return 25.0;
    }
}
