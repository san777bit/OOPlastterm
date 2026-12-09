package signalmaze.util;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds the local Google Drive folder created by "Google Drive for desktop".
 * The path differs between computers (drive letter G:, H:..., English or Russian
 * folder names, or a mirrored folder in the user profile), so we search for it
 * instead of storing an absolute path.
 */
public final class GoogleDriveLocator {

    /** Folder names Google Drive uses for "My Drive" and "Shared drives" in different languages. */
    private static final List<String> DRIVE_ROOT_NAMES =
            List.of("My Drive", "Мой диск", "Shared drives", "Общие диски", "Google Drive");

    private GoogleDriveLocator() {
    }

    /** @return every Google Drive root folder found on this computer */
    public static List<Path> findRoots() {
        List<Path> candidates = new ArrayList<>();
        for (File root : File.listRoots()) {          // C:\, G:\, ...
            candidates.add(root.toPath());
        }
        candidates.add(Paths.get(System.getProperty("user.home"))); // mirror mode

        List<Path> found = new ArrayList<>();
        for (Path base : candidates) {
            for (String name : DRIVE_ROOT_NAMES) {
                Path root = base.resolve(name);
                if (Files.isDirectory(root)) {
                    found.add(root);
                }
            }
        }
        return found;
    }

    /**
     * @param relative folder inside Google Drive, e.g. "SignalMaze Leaderboard"
     * @return the first existing folder with this relative path in any Drive root
     */
    public static Optional<Path> find(String relative) {
        if (relative == null || relative.isBlank()) {
            return Optional.empty();
        }
        try {
            for (Path root : findRoots()) {
                Path folder = root.resolve(relative.trim());
                if (Files.isDirectory(folder)) {
                    return Optional.of(folder);
                }
            }
        } catch (InvalidPathException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }

    /**
     * @return the path of {@code folder} relative to the Drive root that contains it,
     *         or empty if the folder is not inside Google Drive
     */
    public static Optional<String> relativeName(Path folder) {
        Path absolute = folder.toAbsolutePath().normalize();
        for (Path root : findRoots()) {
            Path normRoot = root.toAbsolutePath().normalize();
            if (absolute.startsWith(normRoot) && !absolute.equals(normRoot)) {
                return Optional.of(normRoot.relativize(absolute).toString());
            }
        }
        return Optional.empty();
    }
}
