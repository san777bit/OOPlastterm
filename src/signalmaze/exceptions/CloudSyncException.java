package signalmaze.exceptions;

import java.io.Serial;

/**
 * The cloud leaderboard answered, but with an error (wrong URL, access denied by
 * the database rules, server problem). Network failures stay {@link java.io.IOException}.
 */
public class CloudSyncException extends SignalMazeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final int statusCode;

    public CloudSyncException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    /** @return HTTP status code, or 0 if the problem was not an HTTP status */
    public int getStatusCode() {
        return statusCode;
    }
}
