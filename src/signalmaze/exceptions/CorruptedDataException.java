package signalmaze.exceptions;

import java.io.Serial;

/**
 * Thrown when a data file exists but its content is invalid:
 * a damaged save game, a broken CSV row, an impossible value.
 */
public class CorruptedDataException extends SignalMazeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public CorruptedDataException(String message) {
        super(message);
    }

    public CorruptedDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
