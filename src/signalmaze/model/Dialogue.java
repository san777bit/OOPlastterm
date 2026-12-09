package signalmaze.model;

import java.util.List;

/** A story dialogue loaded from data/dialogues/&lt;id&gt;.txt. */
public record Dialogue(String id, List<DialogueLine> lines) {

    public Dialogue {
        lines = List.copyOf(lines); // immutable defensive copy
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Dialogue '" + id + "' has no lines");
        }
    }
}
