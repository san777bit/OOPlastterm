package signalmaze.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The best results, kept sorted and limited to {@link #MAX_ENTRIES}.
 */
public class Leaderboard {

    public static final int MAX_ENTRIES = 20;

    // ArrayList: ordered, indexed by rank, sorted with Collections.sort.
    private final List<ScoreEntry> entries = new ArrayList<>();

    public void add(ScoreEntry entry) {
        entries.add(Objects.requireNonNull(entry, "entry"));
        Collections.sort(entries); // uses ScoreEntry.compareTo
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
    }

    public void addAll(Collection<ScoreEntry> newEntries) {
        newEntries.forEach(this::add);
    }

    public List<ScoreEntry> getEntries() {
        return Collections.unmodifiableList(entries);
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** @return 1-based rank, or 0 if the entry is not on the board */
    public int rankOf(ScoreEntry entry) {
        return entries.indexOf(entry) + 1;
    }

    /**
     * Filters by player name and sorts with the given comparator (Stream API).
     */
    public List<ScoreEntry> query(String nameFilter, Comparator<ScoreEntry> order) {
        String filter = nameFilter == null ? "" : nameFilter.trim().toLowerCase(Locale.ROOT);
        return entries.stream()
                .filter(e -> e.playerName().toLowerCase(Locale.ROOT).contains(filter))
                .sorted(order)
                .toList();
    }

    /** @return best level per player; TreeMap keeps player names in alphabetical order */
    public Map<String, Integer> bestLevelByPlayer() {
        return entries.stream().collect(Collectors.toMap(
                ScoreEntry::playerName, ScoreEntry::level, Math::max, TreeMap::new));
    }
}
