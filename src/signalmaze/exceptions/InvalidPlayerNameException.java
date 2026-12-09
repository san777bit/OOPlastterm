package signalmaze.exceptions;

import java.io.Serial;

/**
 * Thrown when a player name cannot be used (empty, too long, forbidden characters).
 * The message is written for the user and is shown directly in the GUI.
 */
public class InvalidPlayerNameException extends SignalMazeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public InvalidPlayerNameException(String message) {
        super(message);
    }
}
