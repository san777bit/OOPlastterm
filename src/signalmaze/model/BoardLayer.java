package signalmaze.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * One layer of the circuit board: its own maze plus the special cells on it.
 */
public class BoardLayer implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private final Maze maze;
    // HashMap: "is there a special on the cell I just entered?" is an O(1) lookup.
    // Declared as HashMap (not Map) because the field must be Serializable.
    private final HashMap<Cell, SpecialCell> specials = new HashMap<>();

    public BoardLayer(Maze maze) {
        this.maze = Objects.requireNonNull(maze, "maze");
    }

    /** Builds a random layer used only as decoration (main menu background). */
    public static BoardLayer decorative(int cols, int rows, int specialCount, Random rng) {
        BoardLayer layer = new BoardLayer(MazeGenerator.generate(cols, rows, rng));
        SpecialType[] types = SpecialType.values();
        for (int i = 0; i < specialCount; i++) {
            Cell cell = new Cell(rng.nextInt(cols), rng.nextInt(rows));
            layer.putSpecial(cell, SpecialCellFactory.create(types[rng.nextInt(types.length)]));
        }
        return layer;
    }

    public Maze getMaze() {
        return maze;
    }

    void putSpecial(Cell cell, SpecialCell special) {
        specials.put(cell, special);
    }

    /** @return the special cell at this position, or {@code null} for a plain cell. */
    public SpecialCell getSpecial(Cell cell) {
        return specials.get(cell);
    }

    /** @return read-only view, so the GUI can draw specials but not change them. */
    public Map<Cell, SpecialCell> getSpecials() {
        return Collections.unmodifiableMap(specials);
    }
}
