package signalmaze.cloud;

import signalmaze.exceptions.CloudSyncException;
import signalmaze.exceptions.CorruptedDataException;
import signalmaze.model.ScoreEntry;
import signalmaze.util.AppLog;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Shared leaderboard stored in a Firebase Realtime Database, using only the JDK
 * {@link HttpClient} (no SDK, nothing to download).
 *
 * <ul>
 *   <li>{@code GET  .../signalmaze/scores.json} reads all scores,</li>
 *   <li>{@code POST .../signalmaze/scores.json} adds one score under a new unique key,</li>
 *   <li>the same GET with {@code Accept: text/event-stream} keeps the connection open and
 *       Firebase pushes every change as a {@code put}/{@code patch} event (live updates).</li>
 * </ul>
 */
public class FirebaseLeaderboard implements RemoteLeaderboard {

    private static final Logger LOG = AppLog.get(FirebaseLeaderboard.class);
    private static final String SCORES_PATH = "/signalmaze/scores";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);
    private static final long MAX_RETRY_DELAY_MS = 30_000;

    private final String scoresUrl;
    private final HttpClient http;

    private volatile boolean running;
    private volatile Thread liveThread;
    private volatile Stream<String> liveStream;

    /**
     * @param databaseUrl e.g. {@code https://my-game-default-rtdb.firebaseio.com}
     * @throws IllegalArgumentException if the address is not an https URL
     */
    public FirebaseLeaderboard(String databaseUrl) {
        String url = databaseUrl == null ? "" : databaseUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Not a valid address: " + databaseUrl, e);
        }
        boolean local = "http".equalsIgnoreCase(uri.getScheme())
                && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()));
        if (uri.getHost() == null || !("https".equalsIgnoreCase(uri.getScheme()) || local)) {
            // plain http is allowed only for a test server on this computer
            throw new IllegalArgumentException("The database address must start with https://");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Use only the database address, without '?' or '#' parts");
        }
        this.scoresUrl = url + SCORES_PATH;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL) // Firebase may answer 307
                .build();
    }

    @Override
    public String describe() {
        return URI.create(scoresUrl).getHost();
    }

    // ================================================================ one-shot requests

    @Override
    public List<ScoreEntry> fetchAll() throws IOException, CloudSyncException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(scoresUrl + ".json"))
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();
        HttpResponse<String> response = send(request);
        checkStatus(response.statusCode());
        try {
            return parseScores(MiniJson.parse(response.body()));
        } catch (CorruptedDataException e) {
            throw new CloudSyncException("The cloud sent unreadable data: " + e.getMessage(), 0);
        }
    }

    @Override
    public void submit(ScoreEntry entry) throws IOException, CloudSyncException {
        // print=silent: Firebase answers 204 No Content instead of echoing the new key.
        HttpRequest request = HttpRequest.newBuilder(URI.create(scoresUrl + ".json?print=silent"))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(toJson(entry)))
                .build();
        checkStatus(send(request).statusCode());
        LOG.info("Score sent to the cloud: " + entry.toCsv());
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // keep the interrupt flag for the caller
            throw new IOException("Request was interrupted", e);
        }
    }

    /** Turns an HTTP error status into an exception with a message a player understands. */
    static void checkStatus(int status) throws CloudSyncException {
        if (status >= 200 && status < 300) {
            return;
        }
        String message = switch (status) {
            case 401, 403 -> "Access denied by the database rules (check the Firebase rules).";
            case 404 -> "Database not found. Check the address in data/cloud.properties.";
            case 400 -> "The cloud rejected the score (it does not pass the database rules).";
            case 423 -> "The database is locked (for example the free plan limit was reached).";
            default -> status >= 500 ? "Firebase server problem, try again later."
                    : "The cloud answered with HTTP " + status + ".";
        };
        throw new CloudSyncException(message, status);
    }

    // ================================================================ live stream

    @Override
    public synchronized void startLive(Consumer<List<ScoreEntry>> onScores, Consumer<String> onStatus) {
        if (running) {
            return;
        }
        running = true;
        Thread thread = new Thread(() -> liveLoop(onScores, onStatus), "firebase-live");
        thread.setDaemon(true); // must not keep the JVM alive after the window closes
        liveThread = thread;
        thread.start();
    }

    private void liveLoop(Consumer<List<ScoreEntry>> onScores, Consumer<String> onStatus) {
        long retryDelay = 1_000;
        while (running) {
            try {
                onStatus.accept("connecting...");
                listenOnce(onScores, onStatus);
                retryDelay = 1_000; // the server closed a healthy stream: reconnect quickly
            } catch (CloudSyncException e) {
                LOG.warning("Live stream refused: " + e.getMessage());
                onStatus.accept("cloud error: " + e.getMessage());
                retryDelay = MAX_RETRY_DELAY_MS; // rules or URL problem: do not hammer the server
            } catch (IOException | RuntimeException e) {
                if (!running) {
                    break; // close() cancelled the stream on purpose
                }
                LOG.info("Live stream lost: " + e);
                onStatus.accept("offline, retrying...");
            }
            try {
                Thread.sleep(retryDelay);
            } catch (InterruptedException e) {
                break;
            }
            retryDelay = Math.min(retryDelay * 2, MAX_RETRY_DELAY_MS); // exponential back-off
        }
        onStatus.accept("stopped");
    }

    private void listenOnce(Consumer<List<ScoreEntry>> onScores, Consumer<String> onStatus)
            throws IOException, CloudSyncException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(scoresUrl + ".json"))
                .header("Accept", "text/event-stream")
                .GET() // no timeout: the stream stays open, Firebase sends keep-alive events
                .build();
        HttpResponse<Stream<String>> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofLines());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
        try (Stream<String> lines = response.body()) {
            checkStatus(response.statusCode());
            liveStream = lines;
            onStatus.accept("live");
            LiveScoreCache cache = new LiveScoreCache();
            String event = null;
            Iterator<String> it = lines.iterator();
            while (running && it.hasNext()) {
                String line = it.next();
                if (line.startsWith("event:")) {
                    event = line.substring(6).trim();
                } else if (line.startsWith("data:") && event != null) {
                    handleEvent(event, line.substring(5).trim(), cache, onScores);
                } else if (line.isEmpty()) {
                    event = null; // end of one event
                }
            }
        } finally {
            liveStream = null;
        }
    }

    private void handleEvent(String event, String data, LiveScoreCache cache,
                             Consumer<List<ScoreEntry>> onScores) throws CloudSyncException {
        switch (event) {
            case "keep-alive" -> { /* nothing to do */ }
            case "cancel" -> throw new CloudSyncException("Reading was cancelled by the database rules.", 401);
            case "auth_revoked" -> throw new CloudSyncException("Access was revoked.", 401);
            default -> {
                try {
                    if (cache.apply(event, data)) {
                        onScores.accept(cache.snapshot());
                    }
                } catch (CorruptedDataException e) {
                    LOG.warning("Ignored unreadable live event: " + e.getMessage());
                }
            }
        }
    }

    @Override
    public void close() {
        running = false;
        Stream<String> stream = liveStream;
        if (stream != null) {
            stream.close(); // cancels the HTTP response, the reader thread wakes up
        }
        Thread thread = liveThread;
        if (thread != null) {
            thread.interrupt(); // wakes it from the retry sleep
        }
    }

    // ================================================================ JSON <-> ScoreEntry

    static String toJson(ScoreEntry e) {
        return "{\"name\":" + MiniJson.quote(e.playerName())
                + ",\"level\":" + e.level()
                + ",\"difficulty\":" + MiniJson.quote(e.difficulty())
                + ",\"date\":" + MiniJson.quote(e.date().toString()) + "}";
    }

    /**
     * Converts one stored JSON object into a score, with the same validation as
     * a CSV row (name rules, level range, known difficulty, real date).
     */
    static ScoreEntry fromJson(Object value) throws CorruptedDataException {
        if (!(value instanceof Map<?, ?> map)) {
            throw new CorruptedDataException("score is not an object");
        }
        if (!(map.get("level") instanceof Number level) || level.doubleValue() != Math.rint(level.doubleValue())) {
            throw new CorruptedDataException("level is not a whole number");
        }
        String name = String.valueOf(map.get("name"));
        String difficulty = String.valueOf(map.get("difficulty"));
        String date = String.valueOf(map.get("date"));
        return ScoreEntry.fromCsv(name + "," + level.longValue() + "," + difficulty + "," + date);
    }

    /** {@code null} (empty database) or an object of key -> score. Invalid scores are skipped. */
    static List<ScoreEntry> parseScores(Object root) throws CorruptedDataException {
        List<ScoreEntry> result = new ArrayList<>();
        if (root == null) {
            return result;
        }
        if (!(root instanceof Map<?, ?> children)) {
            throw new CorruptedDataException("scores are not an object");
        }
        for (Map.Entry<?, ?> child : children.entrySet()) {
            try {
                result.add(fromJson(child.getValue()));
            } catch (CorruptedDataException e) {
                LOG.warning("Skipped invalid cloud score " + child.getKey() + ": " + e.getMessage());
            }
        }
        return result;
    }
}
