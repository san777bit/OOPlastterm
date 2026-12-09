package signalmaze.model;

import java.io.Serial;
import java.io.Serializable;

/**
 * A board cell with an effect. Each subclass decides what happens
 * when the signal enters it, so the game model just calls {@link #onEnter}
 * without any if/switch on the type (polymorphism).
 */
public abstract class SpecialCell implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    public abstract SpecialType getType();

    /** Applies this cell's effect to the running game. */
    public abstract void onEnter(GameModel model);
}
