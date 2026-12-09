package signalmaze.view;

import signalmaze.model.SpecialType;

import javax.swing.JLabel;
import java.awt.Color;
import java.awt.Font;

/** Colours and fonts of the neon circuit-board style, in one place. */
public final class Theme {

    public static final Color BACKGROUND = new Color(0x07100A);
    public static final Color PANEL = new Color(0x0D1A12);
    public static final Color TRACE_A = new Color(0x2BFF6A);
    public static final Color TRACE_B = new Color(0x59D7FF);
    public static final Color PLAYER_A = new Color(0xBAFFCE);
    public static final Color PLAYER_B = new Color(0xBFEAFF);
    public static final Color RESISTOR = new Color(0xFF4D4D);
    public static final Color CAPACITOR = new Color(0x59D7FF);
    public static final Color VIA = new Color(0xFFD84D);
    public static final Color TEXT = new Color(0xD8FFE4);
    public static final Color TEXT_DIM = new Color(0x6FA883);
    public static final Color DANGER = new Color(0xFF4030);

    public static final Font TITLE = new Font(Font.MONOSPACED, Font.BOLD, 56);
    public static final Font HEADING = new Font(Font.MONOSPACED, Font.BOLD, 22);
    public static final Font BODY = new Font(Font.MONOSPACED, Font.PLAIN, 16);
    public static final Font BODY_BOLD = BODY.deriveFont(Font.BOLD);
    public static final Font SMALL = new Font(Font.MONOSPACED, Font.PLAIN, 13);

    private Theme() {
    }

    public static Color traceFor(int layer) {
        return layer == 0 ? TRACE_A : TRACE_B;
    }

    public static Color playerFor(int layer) {
        return layer == 0 ? PLAYER_A : PLAYER_B;
    }

    public static Color specialColor(SpecialType type) {
        if (type == null) {
            return TEXT;
        }
        return switch (type) {
            case RESISTOR -> RESISTOR;
            case CAPACITOR -> CAPACITOR;
            case VIA -> VIA;
        };
    }

    public static Color withAlpha(Color c, double alpha) {
        int a = (int) Math.round(Math.max(0.0, Math.min(1.0, alpha)) * 255);
        return new Color(c.getRed(), c.getGreen(), c.getBlue(), a);
    }

    /** Multiplies RGB by {@code factor} (0..1 makes the colour darker). */
    public static Color scale(Color c, double factor) {
        return new Color(channel(c.getRed() * factor), channel(c.getGreen() * factor),
                channel(c.getBlue() * factor));
    }

    /** Linear interpolation: t=0 gives {@code from}, t=1 gives {@code to}. */
    public static Color lerp(Color from, Color to, double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        return new Color(
                channel(from.getRed() + (to.getRed() - from.getRed()) * k),
                channel(from.getGreen() + (to.getGreen() - from.getGreen()) * k),
                channel(from.getBlue() + (to.getBlue() - from.getBlue()) * k));
    }

    public static JLabel label(String text, Font font, Color color) {
        JLabel label = new JLabel(text);
        label.setFont(font);
        label.setForeground(color);
        return label;
    }

    private static int channel(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }
}
