package pl.edu.bidroom.server.service;

import pl.edu.bidroom.common.BusinessException;
import pl.edu.bidroom.common.Models.Auction;
import pl.edu.bidroom.common.Models.ChatMessage;
import pl.edu.bidroom.common.Models.User;
import pl.edu.bidroom.server.persistence.AuctionRepository;
import pl.edu.bidroom.server.persistence.Database;
import pl.edu.bidroom.server.persistence.Sql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import static pl.edu.bidroom.common.BusinessException.require;

public final class ChatService {
    private static final int MAX_BODY_LENGTH = 500;
    private static final int MAX_PER_WINDOW = 20;
    private static final long WINDOW_NANOS = TimeUnit.SECONDS.toNanos(15);

    private final Database db;
    private final AuthService auth;
    private final AuctionRepository auctions;
    private final Clock clock;
    private final ConcurrentHashMap<Long, Deque<Long>> rateWindows = new ConcurrentHashMap<>();
    private Consumer<ChatMessage> onMessage = msg -> { };

    public ChatService(Database db, AuthService auth, AuctionRepository auctions, Clock clock) {
        this.db = db;
        this.auth = auth;
        this.auctions = auctions;
        this.clock = clock;
    }

    public void onMessage(Consumer<ChatMessage> listener) {
        this.onMessage = listener == null ? msg -> { } : listener;
    }

    public ChatMessage send(User actor, UUID auctionId, String rawBody) throws Exception {
        require(actor != null, "AUTH_REQUIRED", "Zaloguj się, aby pisać na czacie.");
        String body = sanitize(rawBody);
        require(!body.isEmpty() && body.length() <= MAX_BODY_LENGTH, "VALIDATION_ERROR",
            "Wiadomość musi mieć od 1 do " + MAX_BODY_LENGTH + " znaków.");
        enforceRateLimit(actor.id());

        Instant now = clock.instant();
        ChatMessage saved = db.transaction(c -> {
            User active = auth.active(c, actor.id(), false);
            if (auctionId != null) {
                Auction auction = auctions.get(c, auctionId, false);
                AuctionRepository.visible(auction, active);
            }
            try (var ps = c.prepareStatement(
                "INSERT INTO chat_message(auction_id, sender_id, body, created_at) VALUES (?, ?, ?, ?) RETURNING id, created_at")) {
                if (auctionId == null) ps.setNull(1, Types.OTHER);
                else ps.setObject(1, auctionId);
                ps.setLong(2, active.id());
                ps.setString(3, body);
                ps.setObject(4, now.atOffset(java.time.ZoneOffset.UTC));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    long id = rs.getLong("id");
                    Instant createdAt = rs.getTimestamp("created_at").toInstant();
                    return new ChatMessage(id, auctionId, active.id(), active.displayName(), active.admin(), body, createdAt);
                }
            }
        });
        onMessage.accept(saved);
        return saved;
    }

    public List<ChatMessage> history(User actor, UUID auctionId, int limit) throws Exception {
        require(actor != null, "AUTH_REQUIRED", "Zaloguj się, aby odczytać czat.");
        int bounded = Math.clamp(limit, 1, 100);
        return db.read(c -> {
            if (auctionId != null) {
                Auction auction = auctions.get(c, auctionId, false);
                AuctionRepository.visible(auction, actor);
            }
            List<ChatMessage> newestFirst;
            if (auctionId == null) {
                newestFirst = Sql.list(c,
                    "SELECT m.id, m.auction_id, m.sender_id, u.display_name, u.role, m.body, m.created_at "
                        + "FROM chat_message m JOIN app_user u ON u.id = m.sender_id "
                        + "WHERE m.auction_id IS NULL ORDER BY m.id DESC LIMIT ?",
                    ChatService::map, bounded);
            } else {
                newestFirst = Sql.list(c,
                    "SELECT m.id, m.auction_id, m.sender_id, u.display_name, u.role, m.body, m.created_at "
                        + "FROM chat_message m JOIN app_user u ON u.id = m.sender_id "
                        + "WHERE m.auction_id = ? ORDER BY m.id DESC LIMIT ?",
                    ChatService::map, auctionId, bounded);
            }
            List<ChatMessage> chronological = new ArrayList<>(newestFirst);
            Collections.reverse(chronological);
            return chronological;
        });
    }

    private void enforceRateLimit(Long userId) {
        long now = System.nanoTime();
        Deque<Long> timestamps = rateWindows.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_NANOS) {
                timestamps.removeFirst();
            }
            if (timestamps.size() >= MAX_PER_WINDOW) {
                throw new BusinessException("RATE_LIMITED", "Wysyłasz wiadomości zbyt szybko. Poczekaj chwilę.");
            }
            timestamps.addLast(now);
        }
    }

    private static String sanitize(String raw) {
        if (raw == null) return "";
        return raw.replace("\r\n", "\n").replace('\r', '\n').strip();
    }

    private static ChatMessage map(ResultSet rs) throws SQLException {
        return new ChatMessage(
            rs.getLong("id"),
            rs.getObject("auction_id", UUID.class),
            rs.getLong("sender_id"),
            rs.getString("display_name"),
            "ADMIN".equals(rs.getString("role")),
            rs.getString("body"),
            rs.getTimestamp("created_at").toInstant()
        );
    }
}
