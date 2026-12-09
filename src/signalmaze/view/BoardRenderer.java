package signalmaze.view;

import signalmaze.model.BoardLayer;
import signalmaze.model.Cell;
import signalmaze.model.Direction;
import signalmaze.model.Maze;
import signalmaze.model.SpecialType;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws a board layer as a glowing circuit board: traces are the maze corridors,
 * pads are cells. Pure drawing, no game logic. Shared by the game screen and the
 * main menu background so both always look the same.
 */
public final class BoardRenderer {

    /** Glow passes: {width multiplier, alpha}. Wide and faint first, sharp core last. */
    private static final double[][] GLOW_PASSES = {{2.6, 0.10}, {1.7, 0.22}, {1.0, 1.0}};

    private BoardRenderer() {
    }

    public static Point2D.Double cellCenter(Cell cell, double cs) {
        return new Point2D.Double((cell.x() + 0.5) * cs, (cell.y() + 0.5) * cs);
    }

    /**
     * @param cs   cell size in pixels
     * @param goal goal cell, or {@code null} to skip start pad and chip (menu background)
     */
    public static void drawLayer(Graphics2D g, BoardLayer layer, double cs, Color trace, Cell goal) {
        Maze maze = layer.getMaze();
        drawBase(g, maze, cs, trace);
        drawTraces(g, maze, cs, trace);
        drawPads(g, maze, cs, trace);
        layer.getSpecials().forEach((cell, special) -> drawSpecial(g, cell, special.getType(), cs));
        if (goal != null && maze.inBounds(goal)) {
            drawStartPad(g, new Cell(0, 0), cs, trace);
            drawGoalChip(g, goal, cs, trace);
        }
    }

    public static void drawPlayer(Graphics2D g, Point2D p, double radius, Color color, double pulse) {
        fillCircle(g, p, radius * 2.3 * pulse, Theme.withAlpha(color, 0.10));
        fillCircle(g, p, radius * 1.5 * pulse, Theme.withAlpha(color, 0.25));
        fillCircle(g, p, radius, color);
        fillCircle(g, p, radius * 0.45, new Color(255, 255, 255, 230));
    }

    private static void drawBase(Graphics2D g, Maze maze, double cs, Color trace) {
        double pad = cs * 0.35;
        Rectangle2D rect = new Rectangle2D.Double(-pad, -pad,
                maze.getCols() * cs + pad * 2, maze.getRows() * cs + pad * 2);
        g.setColor(new Color((int) (trace.getRed() * 0.06), (int) (trace.getGreen() * 0.10),
                (int) (trace.getBlue() * 0.07)));
        g.fill(rect);
        g.setStroke(new BasicStroke(2f));
        g.setColor(Theme.withAlpha(trace, 0.25));
        g.draw(rect);
    }

    private static void drawTraces(Graphics2D g, Maze maze, double cs, Color trace) {
        // A segment between two neighbouring cells with no wall (only east/south, to avoid duplicates).
        List<Line2D> segments = new ArrayList<>();
        for (int y = 0; y < maze.getRows(); y++) {
            for (int x = 0; x < maze.getCols(); x++) {
                Cell c = new Cell(x, y);
                if (x + 1 < maze.getCols() && !maze.hasWall(c, Direction.EAST)) {
                    segments.add(new Line2D.Double(cellCenter(c, cs), cellCenter(c.step(Direction.EAST), cs)));
                }
                if (y + 1 < maze.getRows() && !maze.hasWall(c, Direction.SOUTH)) {
                    segments.add(new Line2D.Double(cellCenter(c, cs), cellCenter(c.step(Direction.SOUTH), cs)));
                }
            }
        }
        double core = cs * 0.20;
        for (double[] pass : GLOW_PASSES) {
            g.setStroke(new BasicStroke((float) (core * pass[0]), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(Theme.withAlpha(trace, pass[1]));
            for (Line2D segment : segments) {
                g.draw(segment);
            }
        }
    }

    private static void drawPads(Graphics2D g, Maze maze, double cs, Color trace) {
        Color dark = Theme.scale(trace, 0.55);
        Color light = Theme.withAlpha(trace, 0.9);
        for (int y = 0; y < maze.getRows(); y++) {
            for (int x = 0; x < maze.getCols(); x++) {
                Point2D p = cellCenter(new Cell(x, y), cs);
                fillCircle(g, p, cs * 0.13, dark);
                fillCircle(g, p, cs * 0.06, light);
            }
        }
    }

    private static void drawStartPad(Graphics2D g, Cell cell, double cs, Color trace) {
        Point2D p = cellCenter(cell, cs);
        fillCircle(g, p, cs * 0.30, Theme.withAlpha(trace, 0.12));
        strokeCircle(g, p, cs * 0.30, 2.0, Theme.withAlpha(trace, 0.9));
    }

    private static void drawGoalChip(Graphics2D g, Cell cell, double cs, Color trace) {
        Point2D p = cellCenter(cell, cs);
        double half = cs * 0.42;
        Rectangle2D body = new Rectangle2D.Double(p.getX() - half, p.getY() - half, half * 2, half * 2);
        double glow = cs * 0.10;
        g.setColor(Theme.withAlpha(trace, 0.10));
        g.fill(new Rectangle2D.Double(body.getX() - glow, body.getY() - glow,
                body.getWidth() + glow * 2, body.getHeight() + glow * 2));
        g.setColor(new Color((int) (trace.getRed() * 0.10), (int) (trace.getGreen() * 0.22),
                (int) (trace.getBlue() * 0.12)));
        g.fill(body);
        g.setColor(trace);
        g.setStroke(new BasicStroke(2.5f));
        g.draw(body);
        // BGA package: 4x4 grid of contact balls
        double pitch = half * 2 / 5.0;
        for (int gy = 1; gy <= 4; gy++) {
            for (int gx = 1; gx <= 4; gx++) {
                fillCircle(g, new Point2D.Double(body.getX() + pitch * gx, body.getY() + pitch * gy),
                        cs * 0.045, trace);
            }
        }
    }

    private static void drawSpecial(Graphics2D g, Cell cell, SpecialType type, double s) {
        Point2D p = cellCenter(cell, s);
        double x = p.getX();
        double y = p.getY();
        switch (type) {
            case RESISTOR -> {
                double[][] zigzag = {{-0.32, 0}, {-0.22, 0}, {-0.15, -0.14}, {-0.02, 0.14},
                        {0.11, -0.14}, {0.20, 0}, {0.32, 0}};
                Path2D path = new Path2D.Double();
                path.moveTo(x + zigzag[0][0] * s, y + zigzag[0][1] * s);
                for (int i = 1; i < zigzag.length; i++) {
                    path.lineTo(x + zigzag[i][0] * s, y + zigzag[i][1] * s);
                }
                strokePath(g, path, s * 0.12, Theme.withAlpha(Theme.RESISTOR, 0.25));
                strokePath(g, path, s * 0.05, Theme.RESISTOR);
            }
            case CAPACITOR -> {
                Color c = Theme.CAPACITOR;
                strokePath(g, new Line2D.Double(x - 0.30 * s, y, x - 0.07 * s, y), s * 0.045, c);
                strokePath(g, new Line2D.Double(x + 0.07 * s, y, x + 0.30 * s, y), s * 0.045, c);
                double[][] passes = {{0.14, 0.25}, {0.05, 1.0}};
                for (double[] pass : passes) {
                    Color col = Theme.withAlpha(c, pass[1]);
                    strokePath(g, new Line2D.Double(x - 0.07 * s, y - 0.18 * s, x - 0.07 * s, y + 0.18 * s), s * pass[0], col);
                    strokePath(g, new Line2D.Double(x + 0.07 * s, y - 0.18 * s, x + 0.07 * s, y + 0.18 * s), s * pass[0], col);
                }
            }
            case VIA -> {
                fillCircle(g, p, s * 0.22, Theme.withAlpha(Theme.VIA, 0.15));
                strokeCircle(g, p, s * 0.18, s * 0.04, Theme.VIA);
                strokeCircle(g, p, s * 0.09, s * 0.035, Theme.VIA);
            }
        }
    }

    private static void fillCircle(Graphics2D g, Point2D p, double r, Color color) {
        g.setColor(color);
        g.fill(new Ellipse2D.Double(p.getX() - r, p.getY() - r, r * 2, r * 2));
    }

    private static void strokeCircle(Graphics2D g, Point2D p, double r, double width, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke((float) width));
        g.draw(new Ellipse2D.Double(p.getX() - r, p.getY() - r, r * 2, r * 2));
    }

    private static void strokePath(Graphics2D g, java.awt.Shape shape, double width, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
    }
}
