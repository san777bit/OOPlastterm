package signalmaze.view;

import signalmaze.model.GameListener;
import signalmaze.model.SpecialType;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;

/**
 * Top bar of the game screen: level, active layer, current effect, cooling bar.
 * It is an Observer of the model, so it updates itself when the game changes.
 */
public class HudPanel extends JPanel implements GameListener {

    private final JLabel levelLabel = Theme.label("LEVEL 1", Theme.BODY_BOLD, Theme.TEXT);
    private final JLabel layerLabel = Theme.label("LAYER A", Theme.BODY_BOLD, Theme.TRACE_A);
    private final JLabel effectLabel = Theme.label(" ", Theme.BODY_BOLD, Theme.TEXT);
    private final JLabel bestLabel = Theme.label("BEST 1", Theme.BODY, Theme.TEXT_DIM);
    private final JProgressBar heatBar = new JProgressBar(0, 100);

    public HudPanel() {
        super(new BorderLayout());
        setBackground(Theme.PANEL);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.withAlpha(Theme.TRACE_A, 0.4)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 18, 4));
        left.setOpaque(false);
        left.add(levelLabel);
        left.add(layerLabel);
        left.add(effectLabel);

        heatBar.setPreferredSize(new Dimension(260, 22));
        heatBar.setStringPainted(true);
        heatBar.setFont(Theme.SMALL);
        heatBar.setBackground(Color.BLACK);
        heatBar.setBorder(BorderFactory.createLineBorder(new Color(0x1A8F43)));

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 4));
        right.setOpaque(false);
        right.add(Theme.label("COOLING", Theme.SMALL, Theme.TEXT_DIM));
        right.add(heatBar);
        right.add(bestLabel);

        add(left, BorderLayout.WEST);
        add(right, BorderLayout.EAST);
        heatChanged(1.0);
    }

    public void setBestLevel(int level) {
        bestLabel.setText("BEST " + level);
    }

    @Override
    public void levelStarted(int level) {
        levelLabel.setText("LEVEL " + level);
    }

    @Override
    public void heatChanged(double ratio) {
        int percent = (int) Math.round(Math.max(0, Math.min(1, ratio)) * 100);
        if (percent != heatBar.getValue() || heatBar.getString() == null) {
            heatBar.setValue(percent);
            heatBar.setString(percent + "%");
            heatBar.setForeground(Theme.lerp(Theme.DANGER, Theme.TRACE_A, ratio));
        }
    }

    @Override
    public void layerChanged(int layer, boolean viaUsed) {
        layerLabel.setText(layer == 0 ? "LAYER A" : "LAYER B");
        layerLabel.setForeground(Theme.traceFor(layer));
    }

    @Override
    public void effectChanged(String label, SpecialType source) {
        effectLabel.setText(label == null ? " " : label);
        effectLabel.setForeground(Theme.specialColor(source));
    }
}
