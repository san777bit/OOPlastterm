package signalmaze.view;

import signalmaze.model.BoardLayer;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.util.Random;

/**
 * Main menu. The background is a decorative circuit board drawn with the same
 * {@link BoardRenderer} as the game, so menu and game share one style.
 */
public class MainMenuPanel extends JPanel {

    private static final int BG_COLS = 24;
    private static final int BG_ROWS = 14;

    private final BoardLayer background = BoardLayer.decorative(BG_COLS, BG_ROWS, 12, new Random());
    private final JLabel bestLabel = Theme.label("Best: level 1", Theme.BODY, Theme.TEXT_DIM);
    private final NeonButton continueButton = new NeonButton("Continue");

    public MainMenuPanel(AppActions actions) {
        super(new GridBagLayout()); // GridBagLayout with one child = centred box
        setBackground(Theme.BACKGROUND);

        JPanel box = new JPanel(new GridBagLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Theme.withAlpha(Theme.BACKGROUND, 0.85));
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 24, 24);
                g2.setColor(Theme.withAlpha(Theme.TRACE_A, 0.5));
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 24, 24);
                g2.dispose();
            }
        };
        box.setOpaque(false);
        box.setBorder(BorderFactory.createEmptyBorder(28, 48, 28, 48));

        JLabel title = Theme.label("SIGNAL MAZE", Theme.TITLE, Theme.TRACE_A);
        title.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel subtitle = Theme.label("Route the signal before the board overheats",
                Theme.SMALL, Theme.TEXT_DIM);
        subtitle.setHorizontalAlignment(SwingConstants.CENTER);
        bestLabel.setHorizontalAlignment(SwingConstants.CENTER);

        NeonButton newGame = new NeonButton("New Game");
        NeonButton load = new NeonButton("Load Game...");
        NeonButton scores = new NeonButton("Leaderboard");
        NeonButton settings = new NeonButton("Settings");
        NeonButton quit = new NeonButton("Quit", Theme.RESISTOR);

        newGame.addActionListener(e -> actions.newGame());
        continueButton.addActionListener(e -> actions.continueGame());
        load.addActionListener(e -> actions.loadGame());
        scores.addActionListener(e -> actions.showLeaderboard());
        settings.addActionListener(e -> actions.openSettings());
        quit.addActionListener(e -> actions.quit());

        // Buttons share one GridLayout so they all get the same size.
        JPanel buttons = new JPanel(new GridLayout(0, 1, 0, 10));
        buttons.setOpaque(false);
        buttons.add(newGame);
        buttons.add(continueButton);
        buttons.add(load);
        buttons.add(scores);
        buttons.add(settings);
        buttons.add(quit);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.insets = new Insets(0, 0, 6, 0);
        box.add(title, c);
        c.insets = new Insets(0, 0, 22, 0);
        box.add(subtitle, c);
        box.add(buttons, c);
        c.insets = new Insets(0, 0, 0, 0);
        box.add(bestLabel, c);
        add(box);
    }

    public void setBestLevel(int level) {
        bestLabel.setText("Best: level " + level);
    }

    public void setContinueEnabled(boolean enabled) {
        continueButton.setEnabled(enabled);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            double cs = Math.max((double) getWidth() / BG_COLS, (double) getHeight() / BG_ROWS) + 2;
            g2.translate((getWidth() - BG_COLS * cs) / 2, (getHeight() - BG_ROWS * cs) / 2);
            BoardRenderer.drawLayer(g2, background, cs, Theme.TRACE_A, null);
        } finally {
            g2.dispose();
        }
        g.setColor(Theme.withAlpha(Theme.BACKGROUND, 0.55));
        g.fillRect(0, 0, getWidth(), getHeight());
    }
}
