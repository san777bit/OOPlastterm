package signalmaze.model;

// Pattern: Observer
/**
 * Receives notifications from {@link GameModel}. The model does not know
 * about Swing: the HUD, the board view and the controller all subscribe here.
 * Methods are {@code default}, so a listener overrides only what it needs.
 */
public interface GameListener {

    default void levelStarted(int level) {
    }

    /** @param ratio remaining cooling, 0.0 (overheated) to 1.0 (full) */
    default void heatChanged(double ratio) {
    }

    /** @param viaUsed true when the switch happened because the player entered a via */
    default void layerChanged(int layer, boolean viaUsed) {
    }

    /** @param label effect text, or {@code null} when the effect ended */
    default void effectChanged(String label, SpecialType source) {
    }

    default void levelCompleted(int level, double coolingBonus) {
    }

    default void gameOver(int level) {
    }

    default void stateChanged(GameState state) {
    }
}
