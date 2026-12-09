package signalmaze.model;

import java.util.List;
import java.util.Optional;

// Pattern: Strategy
/**
 * Describes how hard a run is: board size, overheating speed, number of specials.
 * {@link GameModel} asks the current strategy instead of hard-coding the numbers,
 * so a new difficulty is a new class, with no changes to the game logic (Open/Closed).
 */
public interface DifficultyStrategy {

    String getName();

    int columnsFor(int level);

    int rowsFor(int level);

    /** @return heat lost per second on this level. */
    double heatDrainFor(int level);

    /** @return how many resistors (and capacitors) to place on each layer. */
    int specialsPerTypeFor(int level);

    /** @return heat restored when a level is completed. */
    double levelCompleteBonus();

    static List<DifficultyStrategy> all() {
        return List.of(new EasyDifficulty(), new NormalDifficulty(), new HardDifficulty());
    }

    static Optional<DifficultyStrategy> find(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return all().stream()
                .filter(d -> d.getName().equalsIgnoreCase(name.trim()))
                .findFirst();
    }

    /** @return the difficulty with this name, or Normal if the name is unknown. */
    static DifficultyStrategy byName(String name) {
        return find(name).orElseGet(NormalDifficulty::new);
    }
}
