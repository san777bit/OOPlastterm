package signalmaze.model;

/** Kinds of special cells that can appear on the board. */
public enum SpecialType {
    /** Slows the signal down for a short time. */
    RESISTOR,
    /** Speeds the signal up for a short time. */
    CAPACITOR,
    /** Moves the signal to the other board layer. */
    VIA
}
