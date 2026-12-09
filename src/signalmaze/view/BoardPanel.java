package signalmaze.view;

import signalmaze.model.BoardLayer;
import signalmaze.model.GameListener;
import signalmaze.model.GameModel;
import signalmaze.model.GameState;
import signalmaze.model.Maze;

import javax.swing.JPanel;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Point2D;

/**
 * The game field. Custom drawing in {@link #paintComponent}; the controller calls
 * {@code repaint()} every frame of the game loop.
 */
public class BoardPanel extends JPanel implements GameListener {

    private static final double LAYER_FADE_SECONDS = 0.25;
    private static final double MARGIN = 40;

    private final GameModel model;
    private long layerFadeStart;
    private double lastBonus;

    public BoardPanel(GameModel model) {
        this.model = model;
        setBackground(Theme.BACKGROUND);
        setDoubleBuffered(true);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (model.getState() == GameState.NOT_STARTED) {
            return;
        }
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            BoardLayer layer = model.getCurrentLayer();
            Maze maze = layer.getMaze();
            double cs = Math.max(14, Math.min(64, Math.min(
                    (getWidth() - 2 * MARGIN) / maze.getCols(),
                    (getHeight() - 2 * MARGIN) / maze.getRows())));
            g2.translate(Math.floor((getWidth() - maze.getCols() * cs) / 2),
                    Math.floor((getHeight() - maze.getRows() * cs) / 2));

            Composite normal = g2.getComposite();
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, layerAlpha()));
            int layerIndex = model.getActiveLayerIndex();
            BoardRenderer.drawLayer(g2, layer, cs, Theme.traceFor(layerIndex), model.getGoal());
            g2.setComposite(normal);
            BoardRenderer.drawPlayer(g2, playerPosition(cs), cs * 0.19, Theme.playerFor(layerIndex), pulse());
        } finally {
            g2.dispose();
        }
        paintOverlay((Graphics2D) g);
    }

    /** Smoothly interpolates between the previous and the current cell (sine ease-in-out). */
    private Point2D playerPosition(double cs) {
        Point2D from = BoardRenderer.cellCenter(model.getPreviousCell(), cs);
        Point2D to = BoardRenderer.cellCenter(model.getPlayerCell(), cs);
        double t = 0.5 - 0.5 * Math.cos(Math.PI * model.getMoveProgress());
        return new Point2D.Double(from.getX() + (to.getX() - from.getX()) * t,
                from.getY() + (to.getY() - from.getY()) * t);
    }

    private double pulse() {
        return 0.85 + 0.15 * Math.sin(System.nanoTime() / 1e9 * 6.0);
    }

    private float layerAlpha() {
        double elapsed = (System.nanoTime() - layerFadeStart) / 1e9;
        return (float) Math.max(0.0, Math.min(1.0, elapsed / LAYER_FADE_SECONDS));
    }

    private void paintOverlay(Graphics2D g) {
        String title;
        String subtitle;
        Color color;
        switch (model.getState()) {
            case LEVEL_COMPLETE -> {
                title = "LEVEL " + model.getLevel() + " COMPLETE";
                subtitle = "+" + Math.round(lastBonus) + " cooling";
                color = Theme.TRACE_A;
            }
            case GAME_OVER -> {
                title = "SIGNAL LOST";
                subtitle = "The board overheated on level " + model.getLevel();
                color = Theme.DANGER;
            }
            case PAUSED -> {
                title = "PAUSED";
                subtitle = "";
                color = Theme.TEXT;
            }
            default -> {
                return;
            }
        }
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Theme.withAlpha(Theme.BACKGROUND, 0.6));
        g.fillRect(0, getHeight() / 2 - 60, getWidth(), 120);
        g.setFont(Theme.HEADING.deriveFont(34f));
        drawCentered(g, title, getHeight() / 2 - 5, color);
        g.setFont(Theme.BODY);
        drawCentered(g, subtitle, getHeight() / 2 + 30, Theme.TEXT);
    }

    private void drawCentered(Graphics2D g, String text, int y, Color color) {
        FontMetrics fm = g.getFontMetrics();
        g.setColor(color);
        g.drawString(text, (getWidth() - fm.stringWidth(text)) / 2, y);
    }

    // ---------------------------------------------------------------- GameListener

    @Override
    public void layerChanged(int layer, boolean viaUsed) {
        if (viaUsed) {
            layerFadeStart = System.nanoTime(); // the new layer fades in
        }
    }

    @Override
    public void levelCompleted(int level, double coolingBonus) {
        lastBonus = coolingBonus;
    }

    @Override
    public void stateChanged(GameState state) {
        repaint();
    }
}
