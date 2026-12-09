package signalmaze.util;

import java.util.List;
import java.util.Objects;

/**
 * Generic result of loading a file: the data that could be read plus warnings
 * about the parts that were damaged and skipped.
 *
 * @param <T> type of the loaded data (Settings, Progress, Leaderboard...)
 */
public record LoadResult<T>(T data, List<String> warnings) {

    public LoadResult {
        Objects.requireNonNull(data, "data");
        warnings = List.copyOf(warnings);
    }

    public static <T> LoadResult<T> clean(T data) {
        return new LoadResult<>(data, List.of());
    }

    public boolean hasWarnings() {
        return !warnings.isEmpty();
    }
}
