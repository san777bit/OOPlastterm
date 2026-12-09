package signalmaze.model;

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** Long-term progress: best level ever reached and story dialogues already shown. */
public class Progress {

    private int bestLevel = 1;
    // HashSet: each dialogue id is stored once, "seen?" is an O(1) check.
    private final Set<String> seenDialogues = new HashSet<>();

    public int getBestLevel() {
        return bestLevel;
    }

    public void setBestLevel(int bestLevel) {
        if (bestLevel < 1) {
            throw new IllegalArgumentException("Best level must be at least 1: " + bestLevel);
        }
        this.bestLevel = bestLevel;
    }

    /** @return true if this is a new record */
    public boolean updateBestLevel(int level) {
        if (level > bestLevel) {
            bestLevel = level;
            return true;
        }
        return false;
    }

    public boolean hasSeen(String dialogueId) {
        return seenDialogues.contains(dialogueId);
    }

    /** @return true if the id was not seen before */
    public boolean markSeen(String dialogueId) {
        return seenDialogues.add(Objects.requireNonNull(dialogueId));
    }

    public Set<String> getSeenDialogues() {
        return Collections.unmodifiableSet(seenDialogues);
    }
}
