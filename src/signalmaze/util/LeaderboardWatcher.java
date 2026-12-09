package signalmaze.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.FileTime;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Makes the leaderboard "live" without a server: a background thread watches the
 * leaderboard file and calls {@code onChange} whenever someone (another game window,
 * or a friend through a synced OneDrive/network folder) writes a new score.
 *
 * <p>Two mechanisms are combined:
 * <ul>
 *   <li>{@link WatchService}: the operating system wakes us up instantly on local changes;</li>
 *   <li>polling of the last-modified time every {@value #POLL_MS} ms: cloud-sync and network
 *       folders do not always send file-system events.</li>
 * </ul>
 * {@code onChange} runs on this background thread, so the receiver must switch to the
 * Event Dispatch Thread (SwingUtilities.invokeLater) before touching Swing.
 */
public class LeaderboardWatcher implements AutoCloseable {

    private static final Logger LOG = AppLog.get(LeaderboardWatcher.class);
    private static final long POLL_MS = 2000;
    /** Wait a moment after a change so the writer can finish. */
    private static final long SETTLE_MS = 300;

    private final Path file;
    private final Runnable onChange;
    private final Thread thread;
    private volatile boolean running = true;

    public LeaderboardWatcher(Path file, Runnable onChange) {
        this.file = file.toAbsolutePath();
        this.onChange = Objects.requireNonNull(onChange);
        this.thread = new Thread(this::run, "leaderboard-watcher");
        this.thread.setDaemon(true); // must not keep the JVM alive on exit
    }

    public void start() {
        thread.start();
    }

    private void run() {
        Path folder = file.getParent();
        try (WatchService service = folder.getFileSystem().newWatchService()) {
            folder.register(service, StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
            watchLoop(service);
        } catch (IOException e) {
            LOG.log(Level.INFO, "WatchService not available for " + folder + ", using polling only", e);
            watchLoop(null);
        }
    }

    private void watchLoop(WatchService service) {
        FileTime lastSeen = modifiedTime();
        while (running) {
            try {
                if (service != null) {
                    WatchKey key = service.poll(POLL_MS, TimeUnit.MILLISECONDS);
                    if (key != null) {
                        key.pollEvents(); // we only need "something changed"
                        key.reset();
                    }
                } else {
                    Thread.sleep(POLL_MS);
                }
                FileTime now = modifiedTime();
                if (!Objects.equals(now, lastSeen)) {
                    Thread.sleep(SETTLE_MS);
                    lastSeen = modifiedTime();
                    onChange.run();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // close() was called
                return;
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Leaderboard change handler failed", e); // keep watching
            }
        }
    }

    /** @return last-modified time, or null if the file does not exist (yet) */
    private FileTime modifiedTime() {
        try {
            return Files.getLastModifiedTime(file);
        } catch (IOException e) {
            return null;
        }
    }

    @Override
    public void close() {
        running = false;
        thread.interrupt();
    }
}
