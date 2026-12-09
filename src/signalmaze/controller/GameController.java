package signalmaze.controller;

import signalmaze.exceptions.CorruptedDataException;
import signalmaze.model.DifficultyStrategy;
import signalmaze.model.Direction;
import signalmaze.model.GameListener;
import signalmaze.model.GameModel;
import signalmaze.model.GameSnapshot;
import signalmaze.view.GamePanel;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Runs the game loop and turns keyboard input into model calls.
 *
 * <p>The loop is a {@link javax.swing.Timer}: it fires on the Event Dispatch Thread,
 * so the model and the views are only touched from one thread and no locking is needed.
 */
public class GameController implements GameListener {

    private static final int FRAME_MS = 16;          // about 60 frames per second
    private static final int LEVEL_PAUSE_MS = 1200;  // "level complete" banner time
    private static final int GAME_OVER_DELAY_MS = 700;
    private static final double MAX_FRAME_SECONDS = 0.1;

    private final GameModel model;
    private final GamePanel view;
    private final AppController app;
    /**
     * Keys currently held, most recent first. ArrayDeque as a deque: when two keys are
     * held, the newest one wins; releasing it falls back to the older one.
     */
    private final Deque<Direction> heldDirections = new ArrayDeque<>();
    private final Timer loop;
    private long lastFrameNanos;

    public GameController(GameModel model, GamePanel view, AppController app) {
        this.model = model;
        this.view = view;
        this.app = app;
        model.addListener(this);
        loop = new Timer(FRAME_MS, e -> onFrame());
        loop.setCoalesce(true);
        installKeyBindings();
    }

    public void startNewRun(DifficultyStrategy difficulty) {
        releaseKeys();
        model.startNewRun(difficulty);
        startLoop();
    }

    public void startFromSnapshot(GameSnapshot snapshot) throws CorruptedDataException {
        releaseKeys();
        model.restore(snapshot);
        startLoop();
    }

    public void stop() {
        loop.stop();
    }

    /** Forget held keys: key-release events are lost while a modal dialog is open. */
    public void releaseKeys() {
        heldDirections.clear();
    }

    private void startLoop() {
        lastFrameNanos = System.nanoTime();
        loop.start();
    }

    private void onFrame() {
        long now = System.nanoTime();
        double dt = Math.min((now - lastFrameNanos) / 1e9, MAX_FRAME_SECONDS);
        lastFrameNanos = now;
        model.tick(dt);
        Direction wanted = heldDirections.peekFirst();
        if (wanted != null && !model.isMoving()) {
            model.tryMove(wanted);
        }
        view.getBoard().repaint();
    }

    // ---------------------------------------------------------------- keyboard

    /**
     * Key Bindings instead of a raw KeyListener: they work no matter which child
     * component has the keyboard focus.
     */
    private void installKeyBindings() {
        InputMap input = view.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actions = view.getActionMap();
        bindDirection(input, actions, KeyEvent.VK_W, Direction.NORTH);
        bindDirection(input, actions, KeyEvent.VK_UP, Direction.NORTH);
        bindDirection(input, actions, KeyEvent.VK_S, Direction.SOUTH);
        bindDirection(input, actions, KeyEvent.VK_DOWN, Direction.SOUTH);
        bindDirection(input, actions, KeyEvent.VK_A, Direction.WEST);
        bindDirection(input, actions, KeyEvent.VK_LEFT, Direction.WEST);
        bindDirection(input, actions, KeyEvent.VK_D, Direction.EAST);
        bindDirection(input, actions, KeyEvent.VK_RIGHT, Direction.EAST);
        input.put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "pause");
        actions.put("pause", action(app::togglePause));
    }

    private void bindDirection(InputMap input, ActionMap actions, int key, Direction direction) {
        String press = "press-" + key;
        String release = "release-" + key;
        input.put(KeyStroke.getKeyStroke(key, 0, false), press);
        input.put(KeyStroke.getKeyStroke(key, 0, true), release);
        actions.put(press, action(() -> {
            heldDirections.remove(direction);
            heldDirections.addFirst(direction);
        }));
        actions.put(release, action(() -> heldDirections.remove(direction)));
    }

    private static AbstractAction action(Runnable body) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                body.run();
            }
        };
    }

    // ---------------------------------------------------------------- GameListener

    @Override
    public void levelStarted(int level) {
        app.onLevelReached(level);
    }

    @Override
    public void layerChanged(int layer, boolean viaUsed) {
        if (viaUsed) {
            // invokeLater: let the model finish the current tick before a modal dialog opens
            SwingUtilities.invokeLater(() -> app.showDialogueOnce("via_hint"));
        }
    }

    @Override
    public void levelCompleted(int level, double coolingBonus) {
        Timer next = new Timer(LEVEL_PAUSE_MS, e -> model.advanceLevel());
        next.setRepeats(false);
        next.start();
    }

    @Override
    public void gameOver(int level) {
        releaseKeys();
        Timer delay = new Timer(GAME_OVER_DELAY_MS, e -> app.onGameOver(level));
        delay.setRepeats(false);
        delay.start();
    }
}
