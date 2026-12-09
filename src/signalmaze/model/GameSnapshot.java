package signalmaze.model;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Everything needed to continue a run later. Written to disk with
 * Java serialization (ObjectOutputStream) by the FileManager.
 */
public record GameSnapshot(
        String difficultyName,
        int level,
        BoardLayer layerA,
        BoardLayer layerB,
        int activeLayer,
        Cell player,
        double heat,
        LocalDateTime savedAt) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
