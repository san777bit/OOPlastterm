package signalmaze.model;

import java.io.Serial;

/** Speeds the signal up: movement speed x1.9 for a few seconds. */
public class Capacitor extends SpecialCell {
    @Serial
    private static final long serialVersionUID = 1L;

    public static final double SPEED_MULTIPLIER = 1.9;

    @Override
    public SpecialType getType() {
        return SpecialType.CAPACITOR;
    }

    @Override
    public void onEnter(GameModel model) {
        model.applySpeedEffect(SPEED_MULTIPLIER, "CAPACITOR  x" + SPEED_MULTIPLIER, getType());
    }
}
