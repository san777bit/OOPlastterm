package signalmaze.view;

import signalmaze.model.GameModel;

import javax.swing.JFrame;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.event.ActionListener;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * The main window. A CardLayout switches between three screens:
 * main menu, game and leaderboard.
 */
public class MainFrame extends JFrame {

    public static final String MENU = "menu";
    public static final String GAME = "game";
    public static final String SCORES = "scores";

    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final MainMenuPanel menuPanel;
    private final GamePanel gamePanel;
    private final LeaderboardPanel leaderboardPanel;

    public MainFrame(GameModel model, AppActions actions) {
        super("Signal Maze");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                actions.quit(); // autosave and confirm before exit
            }
        });

        menuPanel = new MainMenuPanel(actions);
        gamePanel = new GamePanel(model);
        leaderboardPanel = new LeaderboardPanel(actions);
        cardPanel.add(menuPanel, MENU);
        cardPanel.add(gamePanel, GAME);
        cardPanel.add(leaderboardPanel, SCORES);
        setContentPane(cardPanel);
        setJMenuBar(createMenuBar(actions));

        setMinimumSize(new Dimension(900, 640));
        setSize(1100, 760);
        setLocationRelativeTo(null);
    }

    private JMenuBar createMenuBar(AppActions a) {
        JMenu game = new JMenu("Game");
        game.setMnemonic(KeyEvent.VK_G);
        game.add(item("New Game", ctrl(KeyEvent.VK_N), e -> a.newGame()));
        game.add(item("Save Game...", ctrl(KeyEvent.VK_S), e -> a.saveGame()));
        game.add(item("Load Game...", ctrl(KeyEvent.VK_O), e -> a.loadGame()));
        game.addSeparator();
        game.add(item("Main Menu", ctrl(KeyEvent.VK_M), e -> a.showMainMenu()));
        game.add(item("Settings...", null, e -> a.openSettings()));
        game.addSeparator();
        game.add(item("Exit", ctrl(KeyEvent.VK_Q), e -> a.quit()));

        JMenu scores = new JMenu("Scores");
        scores.setMnemonic(KeyEvent.VK_S);
        scores.add(item("Leaderboard", ctrl(KeyEvent.VK_L), e -> a.showLeaderboard()));
        scores.add(item("Export Scores...", null, e -> a.exportScores()));
        scores.add(item("Import Scores...", null, e -> a.importScores()));
        scores.addSeparator();
        scores.add(item("Shared Leaderboard Folder...", null, e -> a.chooseLeaderboardFolder()));
        scores.add(item("Cloud Leaderboard (Firebase)...", null, e -> a.configureCloud()));

        JMenu help = new JMenu("Help");
        help.setMnemonic(KeyEvent.VK_H);
        help.add(item("How to Play", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), e -> a.showHelp()));
        help.add(item("About", null, e -> a.showAbout()));

        JMenuBar bar = new JMenuBar();
        bar.add(game);
        bar.add(scores);
        bar.add(help);
        return bar;
    }

    private static KeyStroke ctrl(int key) {
        return KeyStroke.getKeyStroke(key, InputEvent.CTRL_DOWN_MASK);
    }

    private static JMenuItem item(String text, KeyStroke shortcut, ActionListener listener) {
        JMenuItem item = new JMenuItem(text);
        if (shortcut != null) {
            item.setAccelerator(shortcut);
        }
        item.addActionListener(listener);
        return item;
    }

    public void showCard(String name) {
        cards.show(cardPanel, name);
        if (GAME.equals(name)) {
            gamePanel.requestFocusInWindow();
        }
    }

    public MainMenuPanel getMenuPanel() {
        return menuPanel;
    }

    public GamePanel getGamePanel() {
        return gamePanel;
    }

    public LeaderboardPanel getLeaderboardPanel() {
        return leaderboardPanel;
    }
}
