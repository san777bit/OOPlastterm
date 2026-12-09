package signalmaze.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Sets up java.util.logging: messages go to the console and to data/signalmaze.log.
 */
public final class AppLog {

    static {
        // One line per message: "2026-12-07 10:49:26 WARNING signalmaze.FileManager: text"
        System.setProperty("java.util.logging.SimpleFormatter.format",
                "%1$tF %1$tT %4$s %3$s: %5$s%6$s%n");
    }

    private static final Logger ROOT = Logger.getLogger("signalmaze");

    private AppLog() {
    }

    public static void init(Path logFile) {
        try {
            Path parent = logFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            FileHandler handler = new FileHandler(logFile.toString(), 512 * 1024, 1, true);
            handler.setFormatter(new SimpleFormatter());
            handler.setEncoding("UTF-8");
            ROOT.addHandler(handler);
        } catch (IOException e) {
            // The game still works; messages keep going to the console.
            ROOT.log(Level.WARNING, "File logging disabled: " + e.getMessage(), e);
        }
    }

    public static Logger get(Class<?> owner) {
        return Logger.getLogger("signalmaze." + owner.getSimpleName());
    }
}
