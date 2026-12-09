package signalmaze.model;

// Pattern: Factory
/**
 * Creates special cells by type. The level generator only knows
 * {@link SpecialType}; it never calls {@code new Resistor()} directly.
 * Adding a new cell kind means one new class and one line here.
 */
public final class SpecialCellFactory {

    private SpecialCellFactory() {
    }

    public static SpecialCell create(SpecialType type) {
        return switch (type) {
            case RESISTOR -> new Resistor();
            case CAPACITOR -> new Capacitor();
            case VIA -> new Via();
        };
    }
}
