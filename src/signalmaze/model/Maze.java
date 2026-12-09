package signalmaze.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Arrays;

/**
 * A rectangular maze. Walls are stored as a bit mask per cell
 * (see {@link Direction#bit()}), which keeps the data small and easy to serialize.
 * Only {@link MazeGenerator} may remove walls (package-private method).
 */
public class Maze implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private static final int ALL_WALLS = 0b1111;

    private final int cols;
    private final int rows;
    private final int[] walls;

    Maze(int cols, int rows) {
        if (cols < 1 || rows < 1) {
            throw new IllegalArgumentException("Maze size must be positive: " + cols + "x" + rows);
        }
        this.cols = cols;
        this.rows = rows;
        this.walls = new int[cols * rows];
        Arrays.fill(walls, ALL_WALLS);
    }

    public int getCols() {
        return cols;
    }

    public int getRows() {
        return rows;
    }

    public boolean inBounds(Cell cell) {
        return cell.x() >= 0 && cell.x() < cols && cell.y() >= 0 && cell.y() < rows;
    }

    public boolean hasWall(Cell cell, Direction direction) {
        return (walls[indexOf(cell)] & direction.bit()) != 0;
    }

    /** @return true if the signal can move from {@code from} one cell in {@code direction}. */
    public boolean canStep(Cell from, Direction direction) {
        return inBounds(from) && inBounds(from.step(direction)) && !hasWall(from, direction);
    }

    void removeWall(Cell cell, Direction direction) {
        walls[indexOf(cell)] &= ~direction.bit();
    }

    /** Integrity check used after loading a save file. */
    public boolean isValid() {
        if (walls == null || walls.length != cols * rows) {
            return false;
        }
        for (int mask : walls) {
            if (mask < 0 || mask > ALL_WALLS) {
                return false;
            }
        }
        return true;
    }

    private int indexOf(Cell cell) {
        if (!inBounds(cell)) {
            throw new IndexOutOfBoundsException("Cell outside the maze: " + cell);
        }
        return cell.y() * cols + cell.x();
    }
}
