package signalmaze.model;

import signalmaze.exceptions.CorruptedDataException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The game logic (the "M" of MVC). It has no Swing code: time is pushed in through
 * {@link #tick(double)}, input through {@link #tryMove(Direction)}, and every change
 * is reported to {@link GameListener}s.
 *
 * <p>Rules: the signal walks a two-layer maze from the top-left pad to the chip in the
 * bottom-right corner. The board overheats over time; reaching the chip restores some
 * cooling and starts a bigger level. Heat at zero ends the run.
 */
public class GameModel {

    public static final double HEAT_MAX = 100.0;
    /** Seconds to move one cell at normal speed. */
    public static final double MOVE_TIME = 0.2;
    /** Seconds a resistor/capacitor effect lasts. */
    public static final double EFFECT_TIME = 2.5;
    public static final int LAYER_COUNT = 2;
    public static final int MAX_LEVEL = 999;

    private static final int MAX_VIAS = 5;
    private static final int FREE_CELL_ATTEMPTS = 64;
    private static final Cell START = new Cell(0, 0);

    // ArrayList: listeners are only iterated in order, never searched.
    private final List<GameListener> listeners = new ArrayList<>();
    private final Random rng;
    private final BoardLayer[] layers = new BoardLayer[LAYER_COUNT];

    private DifficultyStrategy difficulty = new NormalDifficulty();
    private GameState state = GameState.NOT_STARTED;
    private int level = 1;
    private int activeLayer;
    private Cell goal = START;
    private Cell playerCell = START;
    private Cell previousCell = START;
    /** 0..1 progress of the current step; 1 means "standing still". */
    private double moveProgress = 1.0;
    private double heat = HEAT_MAX;
    private double heatDrain;
    private double speedMultiplier = 1.0;
    private double effectTimeLeft;

    public GameModel() {
        this(new Random());
    }

    /** @param rng injected so tests can use a fixed seed */
    public GameModel(Random rng) {
        this.rng = Objects.requireNonNull(rng, "rng");
    }

    // ---------------------------------------------------------------- observers

    public void addListener(GameListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(GameListener listener) {
        listeners.remove(listener);
    }

    private void fire(Consumer<GameListener> event) {
        // copy: a listener may (un)subscribe while being notified
        for (GameListener listener : List.copyOf(listeners)) {
            event.accept(listener);
        }
    }

    // ---------------------------------------------------------------- run control

    public void startNewRun(DifficultyStrategy newDifficulty) {
        startAtLevel(newDifficulty, 1);
    }

    /** Package-private: used by tests and sample-data tools to jump to a level. */
    void startAtLevel(DifficultyStrategy newDifficulty, int startLevel) {
        difficulty = Objects.requireNonNull(newDifficulty, "difficulty");
        level = Math.max(1, startLevel);
        heat = HEAT_MAX;
        startLevel();
    }

    /** Called by the controller after the "level complete" pause. */
    public void advanceLevel() {
        if (state != GameState.LEVEL_COMPLETE) {
            return;
        }
        level = Math.min(level + 1, MAX_LEVEL);
        startLevel();
    }

    private void startLevel() {
        int cols = difficulty.columnsFor(level);
        int rows = difficulty.rowsFor(level);
        for (int i = 0; i < LAYER_COUNT; i++) {
            // each layer has its own independent maze of the same size
            layers[i] = new BoardLayer(MazeGenerator.generate(cols, rows, rng));
        }
        goal = new Cell(cols - 1, rows - 1);
        resetPosition(START, 0);
        heatDrain = difficulty.heatDrainFor(level);
        placeSpecials(cols, rows);
        setState(GameState.PLAYING);
        fireFullUpdate();
    }

    private void resetPosition(Cell cell, int layer) {
        playerCell = cell;
        previousCell = cell;
        moveProgress = 1.0;
        activeLayer = layer;
        speedMultiplier = 1.0;
        effectTimeLeft = 0.0;
    }

    private void fireFullUpdate() {
        fire(l -> l.levelStarted(level));
        fire(l -> l.heatChanged(getHeatRatio()));
        fire(l -> l.layerChanged(activeLayer, false));
        fire(l -> l.effectChanged(null, null));
    }

    private void placeSpecials(int cols, int rows) {
        int perType = difficulty.specialsPerTypeFor(level);
        int vias = Math.min(perType, MAX_VIAS);
        // HashSet: fast "is this cell already taken?" while placing.
        Set<Cell> used = new HashSet<>();
        used.add(START);
        used.add(goal);

        // A via links both layers, so it is placed at the same cell on each layer.
        for (int i = 0; i < vias; i++) {
            Optional<Cell> cell = randomFreeCell(cols, rows, used);
            if (cell.isEmpty()) {
                break;
            }
            used.add(cell.get());
            for (BoardLayer layer : layers) {
                layer.putSpecial(cell.get(), SpecialCellFactory.create(SpecialType.VIA));
            }
        }
        for (BoardLayer layer : layers) {
            Set<Cell> usedOnLayer = new HashSet<>(used);
            placeRandom(layer, SpecialType.RESISTOR, perType, cols, rows, usedOnLayer);
            placeRandom(layer, SpecialType.CAPACITOR, perType, cols, rows, usedOnLayer);
        }
    }

    private void placeRandom(BoardLayer layer, SpecialType type, int count,
                             int cols, int rows, Set<Cell> used) {
        for (int i = 0; i < count; i++) {
            Optional<Cell> cell = randomFreeCell(cols, rows, used);
            if (cell.isEmpty()) {
                return;
            }
            used.add(cell.get());
            layer.putSpecial(cell.get(), SpecialCellFactory.create(type));
        }
    }

    private Optional<Cell> randomFreeCell(int cols, int rows, Set<Cell> used) {
        for (int attempt = 0; attempt < FREE_CELL_ATTEMPTS; attempt++) {
            Cell cell = new Cell(rng.nextInt(cols), rng.nextInt(rows));
            if (!used.contains(cell)) {
                return Optional.of(cell);
            }
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------------- simulation

    /**
     * Advances the game by {@code deltaSeconds}: overheating, effect timer, movement.
     */
    public void tick(double deltaSeconds) {
        if (state != GameState.PLAYING || deltaSeconds <= 0) {
            return;
        }
        heat = Math.max(0.0, heat - heatDrain * deltaSeconds);
        fire(l -> l.heatChanged(getHeatRatio()));
        if (heat <= 0.0) {
            gameOver();
            return;
        }
        tickEffect(deltaSeconds);
        if (isMoving()) {
            moveProgress += deltaSeconds / (MOVE_TIME / speedMultiplier);
            if (moveProgress >= 1.0) {
                moveProgress = 1.0;
                enterCell();
            }
        }
    }

    private void tickEffect(double deltaSeconds) {
        if (effectTimeLeft <= 0.0) {
            return;
        }
        effectTimeLeft -= deltaSeconds;
        if (effectTimeLeft <= 0.0) {
            effectTimeLeft = 0.0;
            speedMultiplier = 1.0;
            fire(l -> l.effectChanged(null, null));
        }
    }

    /**
     * Starts a step if the game is running, the signal is standing still and there
     * is no wall.
     *
     * @return true if the step started
     */
    public boolean tryMove(Direction direction) {
        if (state != GameState.PLAYING || isMoving() || direction == null) {
            return false;
        }
        if (!getCurrentLayer().getMaze().canStep(playerCell, direction)) {
            return false;
        }
        previousCell = playerCell;
        playerCell = playerCell.step(direction);
        moveProgress = 0.0;
        return true;
    }

    private void enterCell() {
        SpecialCell special = getCurrentLayer().getSpecial(playerCell);
        if (special != null) {
            special.onEnter(this); // polymorphic call: Resistor, Capacitor or Via
        }
        if (playerCell.equals(goal)) {
            completeLevel();
        }
    }

    /** Called by {@link Resistor} and {@link Capacitor}. */
    void applySpeedEffect(double multiplier, String label, SpecialType source) {
        speedMultiplier = multiplier;
        effectTimeLeft = EFFECT_TIME;
        fire(l -> l.effectChanged(label, source));
    }

    /** Called by {@link Via}. */
    void switchLayer() {
        activeLayer = 1 - activeLayer;
        fire(l -> l.layerChanged(activeLayer, true));
    }

    private void completeLevel() {
        double bonus = difficulty.levelCompleteBonus();
        heat = Math.min(heat + bonus, HEAT_MAX);
        setState(GameState.LEVEL_COMPLETE);
        fire(l -> l.heatChanged(getHeatRatio()));
        fire(l -> l.levelCompleted(level, bonus));
    }

    private void gameOver() {
        heat = 0.0;
        setState(GameState.GAME_OVER);
        fire(l -> l.gameOver(level));
    }

    // ---------------------------------------------------------------- pause

    /** @return true if the game was running and is now paused */
    public boolean pause() {
        if (state == GameState.PLAYING) {
            setState(GameState.PAUSED);
            return true;
        }
        return false;
    }

    public void resume() {
        if (state == GameState.PAUSED) {
            setState(GameState.PLAYING);
        }
    }

    private void setState(GameState newState) {
        if (state != newState) {
            state = newState;
            fire(l -> l.stateChanged(newState));
        }
    }

    // ---------------------------------------------------------------- save / load

    /** A run can be saved while playing or paused (not between levels or after game over). */
    public boolean canSave() {
        return state == GameState.PLAYING || state == GameState.PAUSED;
    }

    public boolean isRunActive() {
        return state == GameState.PLAYING || state == GameState.PAUSED
                || state == GameState.LEVEL_COMPLETE;
    }

    public GameSnapshot createSnapshot() {
        if (!canSave()) {
            throw new IllegalStateException("There is no running game to save (state " + state + ")");
        }
        return new GameSnapshot(difficulty.getName(), level, layers[0], layers[1],
                activeLayer, playerCell, heat, LocalDateTime.now());
    }

    /** Replaces the current run with a saved one. */
    public void restore(GameSnapshot snapshot) throws CorruptedDataException {
        validate(snapshot);
        difficulty = DifficultyStrategy.byName(snapshot.difficultyName());
        level = snapshot.level();
        layers[0] = snapshot.layerA();
        layers[1] = snapshot.layerB();
        Maze maze = layers[0].getMaze();
        goal = new Cell(maze.getCols() - 1, maze.getRows() - 1);
        resetPosition(snapshot.player(), snapshot.activeLayer());
        heat = snapshot.heat();
        heatDrain = difficulty.heatDrainFor(level);
        setState(GameState.PLAYING);
        fireFullUpdate();
    }

    /**
     * Checks that a loaded snapshot describes a possible game. A file can be
     * readable by ObjectInputStream and still contain nonsense values.
     */
    public static void validate(GameSnapshot s) throws CorruptedDataException {
        if (s == null) {
            throw new CorruptedDataException("The save file contains no game data.");
        }
        if (s.level() < 1 || s.level() > MAX_LEVEL) {
            throw new CorruptedDataException("Invalid level number: " + s.level());
        }
        if (!(s.heat() > 0.0 && s.heat() <= HEAT_MAX)) { // also rejects NaN
            throw new CorruptedDataException("Invalid heat value: " + s.heat());
        }
        if (s.activeLayer() < 0 || s.activeLayer() >= LAYER_COUNT) {
            throw new CorruptedDataException("Invalid layer index: " + s.activeLayer());
        }
        if (s.layerA() == null || s.layerB() == null
                || s.layerA().getMaze() == null || s.layerB().getMaze() == null) {
            throw new CorruptedDataException("A board layer is missing.");
        }
        Maze a = s.layerA().getMaze();
        Maze b = s.layerB().getMaze();
        if (!a.isValid() || !b.isValid()
                || a.getCols() != b.getCols() || a.getRows() != b.getRows()) {
            throw new CorruptedDataException("The board layers are damaged.");
        }
        if (s.player() == null || !a.inBounds(s.player())) {
            throw new CorruptedDataException("The player position is outside the board.");
        }
        if (s.player().equals(new Cell(a.getCols() - 1, a.getRows() - 1))) {
            throw new CorruptedDataException("The saved level is already finished.");
        }
    }

    // ---------------------------------------------------------------- getters

    public GameState getState() {
        return state;
    }

    public int getLevel() {
        return level;
    }

    public DifficultyStrategy getDifficulty() {
        return difficulty;
    }

    public int getActiveLayerIndex() {
        return activeLayer;
    }

    public BoardLayer getCurrentLayer() {
        return layers[activeLayer];
    }

    public Cell getPlayerCell() {
        return playerCell;
    }

    public Cell getPreviousCell() {
        return previousCell;
    }

    public double getMoveProgress() {
        return moveProgress;
    }

    public boolean isMoving() {
        return moveProgress < 1.0;
    }

    public Cell getGoal() {
        return goal;
    }

    public double getHeatRatio() {
        return heat / HEAT_MAX;
    }
}
