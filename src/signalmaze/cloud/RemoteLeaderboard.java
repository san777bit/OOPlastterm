package signalmaze.cloud;

import signalmaze.exceptions.CloudSyncException;
import signalmaze.model.ScoreEntry;

import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

/**
 * An online leaderboard shared by all players. The controller depends only on this
 * interface (Dependency Inversion), so Firebase could be replaced by another service
 * without touching the rest of the game.
 */
public interface RemoteLeaderboard extends AutoCloseable {

    /** @return a short text for the GUI, e.g. the database address */
    String describe();

    List<ScoreEntry> fetchAll() throws IOException, CloudSyncException;

    void submit(ScoreEntry entry) throws IOException, CloudSyncException;

    /**
     * Starts receiving changes in the background.
     *
     * @param onScores called with all scores after every change (on a background thread)
     * @param onStatus called with a short connection status text (on a background thread)
     */
    void startLive(Consumer<List<ScoreEntry>> onScores, Consumer<String> onStatus);

    /** Stops the live connection. Does not throw. */
    @Override
    void close();
}
