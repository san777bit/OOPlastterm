package signalmaze.model;

import java.io.Serializable;

/**
 * Immutable grid coordinate. Being a record, it gets correct
 * {@code equals} and {@code hashCode}, so it can be used as a HashMap/HashSet key.
 *
 * @param x column, 0 is the left edge
 * @param y row, 0 is the top edge
 */
public record Cell(int x, int y) implements Serializable {

    /** @return the neighbouring cell in the given direction (may be outside the maze). */
    public Cell step(Direction direction) {
        return new Cell(x + direction.dx(), y + direction.dy());
    }
}
