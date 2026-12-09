package signalmaze.model;

import signalmaze.exceptions.CorruptedDataException;
import signalmaze.exceptions.InvalidPlayerNameException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;

/**
 * One leaderboard row. Natural order (Comparable): higher level first,
 * then the earlier date (whoever got there first ranks higher).
 */
public record ScoreEntry(String playerName, int level, String difficulty, LocalDate date)
        implements Comparable<ScoreEntry> {

    // Pattern: Strategy (each Comparator is an interchangeable sorting strategy)
    public static final Comparator<ScoreEntry> BY_LEVEL = Comparator.naturalOrder();
    public static final Comparator<ScoreEntry> BY_NAME =
            Comparator.comparing(ScoreEntry::playerName, String.CASE_INSENSITIVE_ORDER)
                    .thenComparing(Comparator.naturalOrder());
    public static final Comparator<ScoreEntry> BY_DATE =
            Comparator.comparing(ScoreEntry::date).reversed()
                    .thenComparing(Comparator.naturalOrder());

    @Override
    public int compareTo(ScoreEntry other) {
        int byLevel = Integer.compare(other.level, level); // descending
        return byLevel != 0 ? byLevel : date.compareTo(other.date);
    }

    public String toCsv() {
        return playerName + "," + level + "," + difficulty + "," + date;
    }

    /**
     * Parses one CSV row: {@code name,level,difficulty,yyyy-mm-dd}.
     *
     * @throws CorruptedDataException if the row is not valid
     */
    public static ScoreEntry fromCsv(String line) throws CorruptedDataException {
        String[] parts = line.split(",", -1);
        if (parts.length != 4) {
            throw new CorruptedDataException("expected 4 fields but found " + parts.length);
        }
        try {
            String name = PlayerName.validate(parts[0]);
            int level = Integer.parseInt(parts[1].trim());
            if (level < 1 || level > GameModel.MAX_LEVEL) {
                throw new CorruptedDataException("level out of range: " + level);
            }
            String difficulty = DifficultyStrategy.byName(parts[2]).getName();
            LocalDate date = LocalDate.parse(parts[3].trim());
            return new ScoreEntry(name, level, difficulty, date);
        } catch (NumberFormatException e) {
            throw new CorruptedDataException("level is not a number: '" + parts[1] + "'", e);
        } catch (DateTimeParseException e) {
            throw new CorruptedDataException("bad date: '" + parts[3] + "'", e);
        } catch (InvalidPlayerNameException e) {
            throw new CorruptedDataException("bad player name: " + e.getMessage(), e);
        }
    }
}
