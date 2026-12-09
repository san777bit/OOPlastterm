package signalmaze.cloud;

import signalmaze.exceptions.CloudSyncException;
import signalmaze.model.ScoreEntry;
import signalmaze.util.AppLog;
import signalmaze.util.FileManager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Sends scores to the online leaderboard without blocking the game.
 *
 * <p>Every score first goes into an outbox file. A single background thread then
 * tries to send everything in the outbox; whatever could not be sent (no internet)
 * stays there and is sent on the next attempt, e.g. at the next start. So a score is
 * never lost, even if the game is closed while offline.
 */
public class CloudScoreService implements AutoCloseable {

    private static final Logger LOG = AppLog.get(CloudScoreService.class);

    private final RemoteLeaderboard remote;
    private final FileManager files;
    private final Path outbox;
    // One thread = scores are sent one after another, the outbox file is never written twice at once.
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cloud-sender");
        t.setDaemon(true);
        return t;
    });

    public CloudScoreService(RemoteLeaderboard remote, FileManager files, Path outbox) {
        this.remote = remote;
        this.files = files;
        this.outbox = outbox;
    }

    public String describe() {
        return remote.describe();
    }

    /** Blocking read of all cloud scores; call from a background thread. */
    public List<ScoreEntry> fetchAll() throws IOException, CloudSyncException {
        return remote.fetchAll();
    }

    public void startLive(Consumer<List<ScoreEntry>> onScores, Consumer<String> onStatus) {
        remote.startLive(onScores, onStatus);
    }

    /**
     * Queues a score and tries to send it (and older unsent scores) in the background.
     *
     * @param onResult receives a short message for the status line (background thread)
     */
    public void submit(ScoreEntry entry, Consumer<String> onResult) {
        sender.execute(() -> onResult.accept(sendPending(entry)));
    }

    /** Tries to send scores left over from an earlier offline session. */
    public void retryOutbox(Consumer<String> onResult) {
        sender.execute(() -> {
            String message = sendPending(null);
            if (!message.isEmpty()) {
                onResult.accept(message);
            }
        });
    }

    /** @return status text, "" if there was nothing to send */
    String sendPending(ScoreEntry newEntry) {
        List<ScoreEntry> pending;
        try {
            pending = files.loadScoreList(outbox);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot read the cloud outbox", e);
            return "Cloud: cannot read " + outbox.getFileName() + ": " + e.getMessage();
        }
        if (newEntry != null) {
            pending.add(newEntry);
        }
        if (pending.isEmpty()) {
            return "";
        }
        int sent = 0;
        String problem = null;
        Iterator<ScoreEntry> it = pending.iterator();
        while (it.hasNext()) {
            ScoreEntry entry = it.next();
            try {
                remote.submit(entry);
                it.remove(); // Iterator.remove: safe removal while looping
                sent++;
            } catch (CloudSyncException e) {
                if (e.getStatusCode() == 400) {
                    // The rules reject this score; retrying would never help.
                    LOG.warning("Cloud rejected " + entry.toCsv() + ": " + e.getMessage());
                    it.remove();
                    continue;
                }
                problem = e.getMessage();
                break;
            } catch (IOException e) {
                LOG.info("Cloud not reachable: " + e);
                problem = "no internet connection";
                break;
            }
        }
        try {
            files.saveScoreList(outbox, pending);
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Cannot write the cloud outbox", e);
        }
        if (problem == null) {
            return "Cloud: " + sent + " score(s) sent.";
        }
        return "Cloud: " + problem + ". " + pending.size() + " score(s) will be sent later.";
    }

    @Override
    public void close() {
        remote.close();
        sender.shutdown();
        try {
            // give a score that is being sent right now a moment to finish
            sender.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
