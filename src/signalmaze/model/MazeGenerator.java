package signalmaze.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Builds a "perfect" maze with the iterative recursive-backtracker algorithm:
 * every cell is reachable and there is exactly one path between any two cells.
 */
public final class MazeGenerator {

    private MazeGenerator() {
    }

    public static Maze generate(int cols, int rows, Random rng) {
        Maze maze = new Maze(cols, rows);
        // HashSet: O(1) "was this cell visited?" checks.
        Set<Cell> visited = new HashSet<>();
        // ArrayDeque used as a stack: the path we can backtrack along.
        // An explicit stack avoids StackOverflowError on big mazes (no recursion).
        Deque<Cell> stack = new ArrayDeque<>();
        List<Direction> options = new ArrayList<>(4);

        Cell start = new Cell(0, 0);
        visited.add(start);
        stack.push(start);

        while (!stack.isEmpty()) {
            Cell current = stack.peek();
            options.clear();
            for (Direction direction : Direction.values()) {
                Cell next = current.step(direction);
                if (maze.inBounds(next) && !visited.contains(next)) {
                    options.add(direction);
                }
            }
            if (options.isEmpty()) {
                stack.pop();
                continue;
            }
            Direction direction = options.get(rng.nextInt(options.size()));
            Cell next = current.step(direction);
            maze.removeWall(current, direction);
            maze.removeWall(next, direction.opposite());
            visited.add(next);
            stack.push(next);
        }
        return maze;
    }
}
