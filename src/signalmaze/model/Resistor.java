package signalmaze.model;

import java.io.Serial;

/** Slows the signal: movement speed x0.45 for a few seconds. */
public class Resistor extends SpecialCell {
    @Serial
    private static final long serialVersionUID = 1L;

    public static final double SPEED_MULTIPLIER = 0.45;

    @Override
    public SpecialType getType() {
        return SpecialType.RESISTOR;
    }

    @Override
    public void onEnter(GameModel model) {
        model.applySpeedEffect(SPEED_MULTIPLIER, "RESISTOR  x" + SPEED_MULTIPLIER, getType());
    }
}
