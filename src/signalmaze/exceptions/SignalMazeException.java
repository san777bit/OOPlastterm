package signalmaze.exceptions;

import java.io.Serial;

/**
 * Base class for all checked exceptions of the Signal Maze application.
 * Lets callers catch "any game problem" with one type when that is enough.
 */
public class SignalMazeException extends Exception {
    @Serial
    private static final long serialVersionUID = 1L;

    public SignalMazeException(String message) {
        super(message);
    }

    public SignalMazeException(String message, Throwable cause) {
        super(message, cause);
    }
}
