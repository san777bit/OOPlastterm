package signalmaze.model;

/**
 * The four movement directions on the maze grid.
 * Each direction owns one bit of a cell's wall mask (N=1, E=2, S=4, W=8).
 */
public enum Direction {
    NORTH(1, 0, -1),
    EAST(2, 1, 0),
    SOUTH(4, 0, 1),
    WEST(8, -1, 0);

    private final int bit;
    private final int dx;
    private final int dy;

    Direction(int bit, int dx, int dy) {
        this.bit = bit;
        this.dx = dx;
        this.dy = dy;
    }

    public int bit() {
        return bit;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }

    /** @return the direction pointing the other way (used to remove both sides of a wall). */
    public Direction opposite() {
        return switch (this) {
            case NORTH -> SOUTH;
            case SOUTH -> NORTH;
            case EAST -> WEST;
            case WEST -> EAST;
        };
    }
}
