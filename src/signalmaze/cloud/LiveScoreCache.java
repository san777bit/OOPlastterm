package signalmaze.cloud;

import signalmaze.exceptions.CorruptedDataException;
import signalmaze.model.ScoreEntry;
import signalmaze.util.AppLog;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Local copy of the cloud scores, updated by Firebase streaming events.
 *
 * <p>Firebase sends {@code put} (replace the data at a path) and {@code patch}
 * (replace several children) events, each as {@code {"path": "...", "data": ...}}.
 * The path is relative to /signalmaze/scores, so "/" means "all scores" and
 * "/-Nabc" means "the score with key -Nabc".
 */
public class LiveScoreCache {

    private static final Logger LOG = AppLog.get(LiveScoreCache.class);

    // HashMap: Firebase key -> score, so a changed or deleted key is found in O(1).
    private final Map<String, ScoreEntry> scores = new HashMap<>();

    /**
     * @return true if the scores changed and listeners should be told
     * @throws CorruptedDataException if the event data is not valid JSON
     */
    public boolean apply(String event, String jsonData) throws CorruptedDataException {
        if (!"put".equals(event) && !"patch".equals(event)) {
            return false; // keep-alive etc.
        }
        if (!(MiniJson.parse(jsonData) instanceof Map<?, ?> message)) {
            throw new CorruptedDataException("Event data is not an object");
        }
        String path = String.valueOf(message.get("path"));
        Object data = message.get("data");

        if ("/".equals(path)) {
            if ("put".equals(event)) {
                scores.clear(); // full snapshot replaces everything
            }
            if (data instanceof Map<?, ?> children) {
                children.forEach((key, value) -> store(String.valueOf(key), value));
            }
            return true;
        }
        String[] parts = path.substring(1).split("/");
        if (parts.length == 1) {
            store(parts[0], data); // one score added or removed
            return true;
        }
        LOG.fine("Ignored deep change at " + path);
        return false;
    }

    private void store(String key, Object value) {
        if (value == null) {
            scores.remove(key);
            return;
        }
        try {
            scores.put(key, FirebaseLeaderboard.fromJson(value));
        } catch (CorruptedDataException e) {
            LOG.warning("Skipped invalid cloud score " + key + ": " + e.getMessage());
        }
    }

    public List<ScoreEntry> snapshot() {
        return List.copyOf(scores.values());
    }
}
