package signalmaze.model;

import signalmaze.exceptions.InvalidPlayerNameException;

import java.util.regex.Pattern;

/**
 * Validation rules for player names. A name ends up in a CSV file,
 * so a comma would break the format and is rejected.
 */
public final class PlayerName {

    public static final int MAX_LENGTH = 16;
    private static final Pattern ALLOWED = Pattern.compile("[\\p{L}\\p{N} _.-]+");

    private PlayerName() {
    }

    /**
     * @return the trimmed, valid name
     * @throws InvalidPlayerNameException with a message that can be shown to the user
     */
    public static String validate(String raw) throws InvalidPlayerNameException {
        if (raw == null || raw.isBlank()) {
            throw new InvalidPlayerNameException("The name cannot be empty.");
        }
        String name = raw.trim();
        if (name.length() > MAX_LENGTH) {
            throw new InvalidPlayerNameException(
                    "The name is too long (" + name.length() + " characters, max " + MAX_LENGTH + ").");
        }
        if (!ALLOWED.matcher(name).matches()) {
            throw new InvalidPlayerNameException(
                    "Use only letters, digits, spaces and the characters _ . -");
        }
        return name;
    }
}
