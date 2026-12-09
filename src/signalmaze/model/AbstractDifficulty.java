package signalmaze.model;

/**
 * Shared code for all difficulty strategies: the name and the size limits.
 * Subclasses only provide the numbers that differ.
 */
public abstract class AbstractDifficulty implements DifficultyStrategy {

    protected static final int MAX_COLS = 21;
    protected static final int MAX_ROWS = 13;

    private final String name;

    protected AbstractDifficulty(String name) {
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    /** Shown in the JComboBox of the settings dialog. */
    @Override
    public String toString() {
        return name;
    }

    protected static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
