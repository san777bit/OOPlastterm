package signalmaze.exceptions;

import java.io.Serial;

/**
 * Thrown when a story dialogue file is missing, unreadable or empty.
 * The game can always continue without the dialogue.
 */
public class DialogueLoadException extends SignalMazeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final String dialogueId;

    public DialogueLoadException(String dialogueId, String message, Throwable cause) {
        super(message, cause);
        this.dialogueId = dialogueId;
    }

    public String getDialogueId() {
        return dialogueId;
    }
}
