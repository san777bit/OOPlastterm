package signalmaze.view;

import signalmaze.model.GameModel;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;

/** The game screen: HUD on top, board in the centre, hint/status line at the bottom. */
public class GamePanel extends JPanel {

    private static final String HINT =
            "WASD / Arrows - move     Esc - pause     Ctrl+S - save     Ctrl+O - load";
    private static final int STATUS_MS = 5000;

    private final HudPanel hud = new HudPanel();
    private final BoardPanel board;
    private final JLabel statusLabel = Theme.label(HINT, Theme.SMALL, Theme.TEXT_DIM);
    private final Timer statusReset;

    public GamePanel(GameModel model) {
        super(new BorderLayout());
        setBackground(Theme.BACKGROUND);
        board = new BoardPanel(model);
        model.addListener(hud);
        model.addListener(board);

        statusLabel.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        statusReset = new Timer(STATUS_MS, e -> {
            statusLabel.setText(HINT);
            statusLabel.setForeground(Theme.TEXT_DIM);
        });
        statusReset.setRepeats(false);

        add(hud, BorderLayout.NORTH);
        add(board, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
    }

    /** Shows a short message in the status line for a few seconds. */
    public void showStatus(String message) {
        statusLabel.setText(message);
        statusLabel.setForeground(Theme.VIA);
        statusReset.restart();
    }

    public HudPanel getHud() {
        return hud;
    }

    public BoardPanel getBoard() {
        return board;
    }
}
