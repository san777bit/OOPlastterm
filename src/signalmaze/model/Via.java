package signalmaze.model;

import java.io.Serial;

/**
 * A via hole connects both layers of the circuit board at the same coordinate.
 * Entering it switches the signal to the other layer.
 */
public class Via extends SpecialCell {
    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public SpecialType getType() {
        return SpecialType.VIA;
    }

    @Override
    public void onEnter(GameModel model) {
        model.switchLayer();
    }
}
