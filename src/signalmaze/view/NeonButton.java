package signalmaze.view;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * A JButton drawn in the neon style. Inheritance example: we reuse all the
 * behaviour of JButton (clicks, keyboard, ActionListeners) and only override painting.
 */
public class NeonButton extends JButton {

    private final Color accent;

    public NeonButton(String text) {
        this(text, Theme.TRACE_A);
    }

    public NeonButton(String text, Color accent) {
        super(text);
        this.accent = accent;
        setFont(Theme.BODY_BOLD);
        setForeground(Theme.TEXT);
        setContentAreaFilled(false);
        setFocusPainted(false);
        setBorderPainted(false);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setBorder(BorderFactory.createEmptyBorder(10, 28, 10, 28));
    }

    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            boolean hot = isEnabled() && (getModel().isRollover() || isFocusOwner());
            boolean pressed = getModel().isPressed();
            double fill = pressed ? 0.35 : hot ? 0.22 : 0.10;
            int w = getWidth() - 3;
            int h = getHeight() - 3;
            g2.setColor(Theme.withAlpha(accent, isEnabled() ? fill : 0.04));
            g2.fillRoundRect(1, 1, w, h, 12, 12);
            g2.setStroke(new BasicStroke(2f));
            g2.setColor(Theme.withAlpha(accent, !isEnabled() ? 0.25 : hot ? 1.0 : 0.6));
            g2.drawRoundRect(1, 1, w, h, 12, 12);
        } finally {
            g2.dispose();
        }
        super.paintComponent(g); // draws the text
    }
}
