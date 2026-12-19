package pl.edu.bidroom.server.service;

import com.fasterxml.jackson.databind.JsonNode;
import pl.edu.bidroom.common.*;
import pl.edu.bidroom.common.DurableLog.Entry;
import pl.edu.bidroom.server.persistence.*;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public final class LogService implements AutoCloseable {
    private record ServerEvent(String level, String type, Long userId, UUID auctionId, String message) { }

    private final Database db;
    private final DurableLog spool;
    private final Clock clock;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final ArrayBlockingQueue<ServerEvent> queue = new ArrayBlockingQueue<>(512);
    private final ConcurrentHashMap<UUID, Long> serverEventUsers = new ConcurrentHashMap<>();
    private volatile Runnable onSaved = () -> { };
    private volatile boolean closed;

    public LogService(Database db, Path path, TaskRegistry tasks, Clock clock) throws Exception {
        this.db = db;
        this.clock = clock;
        spool = new DurableLog(path.resolve("diagnostics"));
        executor.submit(tasks.track("LOGS", "zapis logów", this::drain));
    }

    public void onSaved(Runnable listener) {
        this.onSaved = listener == null ? () -> { } : listener;
    }

    public void record(String type, String message) {
        record("INFO", type, null, null, message);
    }

    public void record(String level, String type, Long userId, UUID auctionId, String message) {
        String safeLevel = Set.of("INFO", "WARN", "ERROR").contains(level) ? level : "INFO";
        String safeType = type == null || type.isBlank() ? "SERVER_EVENT" : type.length() > 60 ? type.substring(0, 60) : type;
        String safeMessage = message == null ? "" : message.length() > 1000 ? message.substring(0, 1000) : message;
        if (!queue.offer(new ServerEvent(safeLevel, safeType, userId, auctionId, safeMessage))) {
            System.err.println("Przepełnienie kolejki diagnostycznej");
        }
    }

    public List<UUID> clientBatch(Long user, List<Entry> entries) throws Exception {
        BusinessException.require(entries.size() <= 50, "BAD_REQUEST", "Paczka może mieć do 50 wpisów.");
        for (Entry e : entries) {
            BusinessException.require(e.eventId() != null && e.installationId() != null && e.clientOccurredAt() != null,
                "BAD_REQUEST", "Niepełny wpis logu.");
            AuthService.text(e.message(), 0, 1000, "Wiadomość");
            AuthService.text(e.eventType(), 1, 60, "Typ zdarzenia");
            BusinessException.require(Set.of("INFO", "WARN", "ERROR").contains(e.level()),
                "BAD_REQUEST", "Nieprawidłowy poziom logu.");
        }
        List<UUID> saved = save("CLIENT", user, entries);
        if (!saved.isEmpty()) notifySaved();
        return saved;
    }

    private List<UUID> save(String origin, Long user, List<Entry> batch) throws Exception {
        return db.transaction(c -> {
            for (Entry e : batch) {
                Long actorId = user != null ? user : serverEventUsers.get(e.eventId());
                Sql.update(c,
                    "INSERT INTO diagnostic_log VALUES(?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT DO NOTHING",
                    UUID.randomUUID(), origin, e.installationId(), e.eventId(), actorId,
                    e.clientOccurredAt(), clock.instant(), e.level(), e.eventType(),
                    e.auctionId(), e.commandRequestId(), e.message());
            }
            return batch.stream().map(Entry::eventId).toList();
        });
    }

    private Void drain() {
        try {
            while (!closed || !queue.isEmpty()) {
                ServerEvent event = queue.poll(1, TimeUnit.SECONDS);
                if (event != null) {
                    enqueueToSpool(event);
                    ServerEvent extra;
                    int drained = 0;
                    while (drained < 40 && (extra = queue.poll()) != null) {
                        enqueueToSpool(extra);
                        drained++;
                    }
                }
                flush();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            ServerEvent e;
            while ((e = queue.poll()) != null) enqueueToSpool(e);
            flush();
        }
        return null;
    }

    private void enqueueToSpool(ServerEvent ev) {
        UUID eventId = spool.appendEntry(ev.level(), ev.type(), ev.message(), ev.auctionId(), null);
        if (ev.userId() != null) serverEventUsers.put(eventId, ev.userId());
    }

    private void flush() {
        var batch = spool.batch();
        if (batch.isEmpty()) return;
        try {
            List<UUID> acked = save("SERVER", null, batch);
            spool.acknowledge(acked);
            acked.forEach(serverEventUsers::remove);
            if (!acked.isEmpty()) notifySaved();
        } catch (Exception ignored) {
            /* Retained on disk until DB recovers. */
        }
    }

    private void notifySaved() {
        try {
            onSaved.run();
        } catch (Exception ignored) { }
    }

    public enum LogOrder { RECEIVED_AT, CLIENT_OCCURRED_AT }

    public List<JsonNode> query(String origin, String user, String auction, String level, Instant from, Instant to,
                                LogOrder order, boolean descending, int offset, int limit) throws Exception {
        return query(origin, user, auction, level, "", from, to, order, descending, offset, limit);
    }

    public List<JsonNode> query(String origin, String user, String auction, String level, String queryText,
                                Instant from, Instant to, LogOrder order, boolean descending, int offset, int limit) throws Exception {
        String direction = descending ? " DESC" : " ASC";
        String sort = switch (order) {
            case RECEIVED_AT -> "d.received_at" + direction + ", d.id";
            case CLIENT_OCCURRED_AT -> "d.client_occurred_at" + direction + " NULLS LAST, d.received_at DESC, d.id";
        };
        String userFilter = user == null ? "" : user.strip();
        String userLike = "%" + escapeLike(userFilter.toLowerCase(Locale.ROOT)) + "%";
        String auctionFilter = auction == null ? "" : auction.strip();
        String auctionClean = auctionFilter.startsWith("#") ? auctionFilter.substring(1) : auctionFilter;
        String textFilter = queryText == null ? "" : queryText.strip();
        String textLike = "%" + escapeLike(textFilter.toLowerCase(Locale.ROOT)) + "%";

        String sql =
            "SELECT d.id, d.origin, d.level, d.event_type, d.message, d.reported_by_user_id, "
                + "d.auction_id, d.command_request_id, d.received_at, d.client_occurred_at, "
                + "u.login_normalized, u.display_name, u.role, "
                + "a.auction_number, a.title AS auction_title "
                + "FROM diagnostic_log d "
                + "LEFT JOIN app_user u ON u.id = d.reported_by_user_id "
                + "LEFT JOIN auction a ON a.id = d.auction_id "
                + "WHERE (? = '' OR d.origin = ?) "
                + "  AND (? = '' OR d.reported_by_user_id::text = ? "
                + "       OR lower(coalesce(u.login_normalized, '')) LIKE ? ESCAPE '\\' "
                + "       OR lower(coalesce(u.display_name, '')) LIKE ? ESCAPE '\\') "
                + "  AND (? = '' OR d.auction_id::text = ? OR a.auction_number::text = ?) "
                + "  AND (? = '' OR d.level = ?) "
                + "  AND (? = '' OR lower(d.message) LIKE ? ESCAPE '\\' "
                + "       OR lower(d.event_type) LIKE ? ESCAPE '\\' "
                + "       OR lower(coalesce(u.login_normalized, '')) LIKE ? ESCAPE '\\' "
                + "       OR lower(coalesce(u.display_name, '')) LIKE ? ESCAPE '\\' "
                + "       OR lower(coalesce(a.title, '')) LIKE ? ESCAPE '\\') "
                + "  AND d.received_at >= ? AND d.received_at <= ? "
                + "ORDER BY " + sort + " LIMIT ? OFFSET ?";

        return db.read(c -> Sql.<JsonNode>list(c, sql, r -> {
            var o = Json.object();
            o.put("id", r.getString("id"));
            o.put("origin", r.getString("origin"));
            o.put("level", r.getString("level"));
            o.put("eventType", r.getString("event_type"));
            o.put("message", r.getString("message"));
            o.put("reportedByUserId", r.getString("reported_by_user_id"));
            o.put("userLogin", r.getString("login_normalized"));
            o.put("userDisplayName", r.getString("display_name"));
            o.put("userRole", r.getString("role"));
            o.put("auctionId", r.getString("auction_id"));
            long num = r.getLong("auction_number");
            if (r.wasNull()) o.putNull("auctionNumber");
            else o.put("auctionNumber", num);
            o.put("auctionTitle", r.getString("auction_title"));
            o.put("commandRequestId", r.getString("command_request_id"));
            o.put("receivedAt", Sql.time(r, "received_at").toString());
            var time = Sql.time(r, "client_occurred_at");
            o.put("clientOccurredAt", time == null ? null : time.toString());
            return o;
        }, origin, origin,
            userFilter, userFilter, userLike, userLike,
            auctionFilter, auctionFilter, auctionClean,
            level, level,
            textFilter, textLike, textLike, textLike, textLike, textLike,
            from, to, limit, offset));
    }

    private static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    @Override public void close() {
        closed = true;
        executor.shutdown();
        try {
            if (!executor.awaitTermination(4, TimeUnit.SECONDS)) executor.shutdownNow();
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
