package signalmaze.cloud;

import com.sun.net.httpserver.HttpServer;
import signalmaze.exceptions.CloudSyncException;
import signalmaze.exceptions.CorruptedDataException;
import signalmaze.model.ScoreEntry;
import signalmaze.util.FileManager;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/**
 * Tests for the online leaderboard. Called from {@code signalmaze.model.SelfTest};
 * lives in this package to reach package-private helpers. No internet needed:
 * a tiny local HTTP server plays the role of Firebase.
 */
public final class CloudSelfTest {

    private static final ScoreEntry ALICE = new ScoreEntry("Alice", 7, "Normal", LocalDate.of(2026, 12, 1));
    private static final ScoreEntry BOB = new ScoreEntry("Bob", 9, "Hard", LocalDate.of(2026, 12, 2));

    private CloudSelfTest() {
    }

    public static void run(BiConsumer<Boolean, String> check) throws Exception {
        jsonParsing(check);
        scoreJsonRoundTrip(check);
        liveEventsUpdateCache(check);
        httpStatusMessages(check);
        addressValidation(check);
        offlineScoresWaitInOutbox(check);
        talksToLocalFirebase(check);
    }

    private static void jsonParsing(BiConsumer<Boolean, String> check) throws CorruptedDataException {
        Object parsed = MiniJson.parse("{\"a\": [1, 2.5, true, null], \"b\": \"x\\\"y\\u0041\"}");
        check.accept(parsed instanceof Map<?, ?> m && m.get("a") instanceof List<?> list && list.size() == 4
                && "x\"yA".equals(m.get("b")), "json: object, array, escapes");
        check.accept(MiniJson.parse("null") == null, "json: null");
        check.accept("Сан \"q\" \\ tab\t".equals(MiniJson.parse(MiniJson.quote("Сан \"q\" \\ tab\t"))),
                "json: quote() round trip");
        for (String bad : new String[]{"{\"a\":}", "[1,2", "{} x", "", "{\"a\" 1}"}) {
            try {
                MiniJson.parse(bad);
                check.accept(false, "json: '" + bad + "' must be rejected");
            } catch (CorruptedDataException e) {
                check.accept(true, "json: rejected '" + bad + "'");
            }
        }
    }

    private static void scoreJsonRoundTrip(BiConsumer<Boolean, String> check) throws CorruptedDataException {
        ScoreEntry back = FirebaseLeaderboard.fromJson(MiniJson.parse(FirebaseLeaderboard.toJson(ALICE)));
        check.accept(ALICE.equals(back), "cloud json: score round trip");
        String[] bad = {
            "{\"name\":\"A\",\"level\":2.5,\"difficulty\":\"Easy\",\"date\":\"2026-01-01\"}",
            "{\"name\":\"A\",\"level\":0,\"difficulty\":\"Easy\",\"date\":\"2026-01-01\"}",
            "{\"name\":\"<b>\",\"level\":3,\"difficulty\":\"Easy\",\"date\":\"2026-01-01\"}",
            "{\"name\":\"A\",\"level\":\"3\",\"difficulty\":\"Easy\",\"date\":\"2026-01-01\"}",
            "{\"name\":\"A,B\",\"level\":3,\"difficulty\":\"Easy\",\"date\":\"2026-01-01\"}"
        };
        int rejected = 0;
        for (String json : bad) {
            try {
                FirebaseLeaderboard.fromJson(MiniJson.parse(json));
            } catch (CorruptedDataException e) {
                rejected++;
            }
        }
        check.accept(rejected == bad.length, "cloud json: invalid scores rejected (" + rejected + "/" + bad.length + ")");
        List<ScoreEntry> parsed = FirebaseLeaderboard.parseScores(MiniJson.parse(
                "{\"k1\":" + FirebaseLeaderboard.toJson(BOB) + ",\"k2\":{\"name\":\"X\"}}"));
        check.accept(parsed.equals(List.of(BOB)), "cloud json: broken child skipped, valid kept");
        check.accept(FirebaseLeaderboard.parseScores(null).isEmpty(), "cloud json: empty database -> no scores");
    }

    private static void liveEventsUpdateCache(BiConsumer<Boolean, String> check) throws CorruptedDataException {
        LiveScoreCache cache = new LiveScoreCache();
        cache.apply("put", "{\"path\":\"/\",\"data\":{\"k1\":" + FirebaseLeaderboard.toJson(ALICE) + "}}");
        check.accept(cache.snapshot().equals(List.of(ALICE)), "live events: initial snapshot");
        cache.apply("put", "{\"path\":\"/k2\",\"data\":" + FirebaseLeaderboard.toJson(BOB) + "}");
        check.accept(cache.snapshot().size() == 2, "live events: new child added");
        cache.apply("put", "{\"path\":\"/k1\",\"data\":null}");
        check.accept(cache.snapshot().equals(List.of(BOB)), "live events: deleted child removed");
        cache.apply("patch", "{\"path\":\"/\",\"data\":{\"k3\":" + FirebaseLeaderboard.toJson(ALICE) + "}}");
        check.accept(cache.snapshot().size() == 2, "live events: patch merges children");
        check.accept(!cache.apply("keep-alive", "null"), "live events: keep-alive changes nothing");
        check.accept(!cache.apply("put", "{\"path\":\"/k2/level\",\"data\":99}"), "live events: deep path ignored");
        cache.apply("put", "{\"path\":\"/\",\"data\":null}");
        check.accept(cache.snapshot().isEmpty(), "live events: put null at root clears all");
    }

    private static void httpStatusMessages(BiConsumer<Boolean, String> check) {
        try {
            FirebaseLeaderboard.checkStatus(204);
            check.accept(true, "http: 204 accepted");
        } catch (CloudSyncException e) {
            check.accept(false, "http: 204 accepted");
        }
        for (int status : new int[]{400, 401, 404, 500}) {
            try {
                FirebaseLeaderboard.checkStatus(status);
                check.accept(false, "http: " + status + " must throw");
            } catch (CloudSyncException e) {
                check.accept(e.getStatusCode() == status, "http: " + status + " -> " + e.getMessage());
            }
        }
    }

    private static void addressValidation(BiConsumer<Boolean, String> check) {
        for (String bad : new String[]{"http://example.com", "my-db.firebaseio.com", "", "https://x.com/?ns=a"}) {
            try {
                new FirebaseLeaderboard(bad);
                check.accept(false, "address: '" + bad + "' must be rejected");
            } catch (IllegalArgumentException e) {
                check.accept(true, "address: rejected '" + bad + "'");
            }
        }
        FirebaseLeaderboard ok = new FirebaseLeaderboard("https://demo-default-rtdb.firebaseio.com/");
        check.accept("demo-default-rtdb.firebaseio.com".equals(ok.describe()), "address: trailing slash ok");
    }

    /** A fake cloud that can be switched off, to test the outbox without a network. */
    private static final class FakeRemote implements RemoteLeaderboard {
        final List<ScoreEntry> stored = new ArrayList<>();
        boolean online;

        @Override
        public String describe() {
            return "fake";
        }

        @Override
        public List<ScoreEntry> fetchAll() {
            return List.copyOf(stored);
        }

        @Override
        public void submit(ScoreEntry entry) throws IOException, CloudSyncException {
            if (!online) {
                throw new IOException("offline");
            }
            if (entry.playerName().equals("Rejected")) {
                throw new CloudSyncException("rules", 400);
            }
            stored.add(entry);
        }

        @Override
        public void startLive(java.util.function.Consumer<List<ScoreEntry>> onScores,
                              java.util.function.Consumer<String> onStatus) {
        }

        @Override
        public void close() {
        }
    }

    private static void offlineScoresWaitInOutbox(BiConsumer<Boolean, String> check) throws IOException {
        Path folder = Files.createTempDirectory("signalmaze-outbox");
        Path outbox = folder.resolve("outbox.csv");
        FileManager files = FileManager.getInstance();
        FakeRemote remote = new FakeRemote();
        CloudScoreService service = new CloudScoreService(remote, files, outbox);
        try {
            String message = service.sendPending(ALICE);
            check.accept(remote.stored.isEmpty() && files.loadScoreList(outbox).equals(List.of(ALICE)),
                    "outbox: offline score kept in file (" + message + ")");
            remote.online = true;
            service.sendPending(new ScoreEntry("Rejected", 3, "Easy", LocalDate.of(2026, 1, 1)));
            check.accept(remote.stored.equals(List.of(ALICE)), "outbox: old score sent when back online");
            check.accept(!Files.exists(outbox), "outbox: rejected score dropped, file removed when empty");
        } finally {
            service.close();
            Files.deleteIfExists(outbox);
            Files.deleteIfExists(folder);
        }
    }

    /** Full HTTP round trip against a local server that speaks the Firebase REST protocol. */
    private static void talksToLocalFirebase(BiConsumer<Boolean, String> check) throws Exception {
        List<String> posted = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/signalmaze/scores.json", exchange -> {
            String accept = exchange.getRequestHeaders().getFirst("Accept");
            if ("POST".equals(exchange.getRequestMethod())) {
                posted.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)
                        + " " + exchange.getRequestURI().getQuery());
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
            } else if ("text/event-stream".equals(accept)) {
                exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, 0);
                try (OutputStream out = exchange.getResponseBody()) {
                    String events = "event: put\ndata: {\"path\":\"/\",\"data\":{\"k1\":"
                            + FirebaseLeaderboard.toJson(ALICE) + "}}\n\n"
                            + "event: keep-alive\ndata: null\n\n"
                            + "event: put\ndata: {\"path\":\"/k2\",\"data\":"
                            + FirebaseLeaderboard.toJson(BOB) + "}\n\n";
                    out.write(events.getBytes(StandardCharsets.UTF_8));
                    out.flush();
                    Thread.sleep(1500); // keep the stream open like Firebase does
                } catch (InterruptedException | IOException ignored) {
                    // client closed the stream
                }
            } else {
                byte[] body = ("{\"k1\":" + FirebaseLeaderboard.toJson(ALICE) + "}").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            }
        });
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        try (FirebaseLeaderboard cloud = new FirebaseLeaderboard(url)) {
            check.accept(cloud.fetchAll().equals(List.of(ALICE)), "firebase http: GET reads scores");
            cloud.submit(BOB);
            check.accept(posted.size() == 1 && posted.get(0).contains("\"name\":\"Bob\"")
                    && posted.get(0).endsWith("print=silent"), "firebase http: POST sends JSON");

            CountDownLatch twoScores = new CountDownLatch(1);
            List<String> statuses = new CopyOnWriteArrayList<>();
            cloud.startLive(scores -> {
                if (scores.size() == 2) {
                    twoScores.countDown();
                }
            }, statuses::add);
            boolean live = twoScores.await(5, TimeUnit.SECONDS);
            check.accept(live, "firebase http: live stream delivered both scores");
            check.accept(statuses.contains("live"), "firebase http: status 'live' reported");
        } finally {
            server.stop(0);
        }
    }
}
