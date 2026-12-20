package pl.edu.bidroom.client.ui;

import com.fasterxml.jackson.databind.JsonNode;
import pl.edu.bidroom.common.Models.Auction;
import pl.edu.bidroom.common.Models.Bid;
import pl.edu.bidroom.common.Models.Status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;

/** UTF-8 BOM semicolon-delimited CSV exporter compatible with Polish Excel. */
public final class CsvExporter {
    private static final String UTF8_BOM = "\uFEFF";
    private static final String SEP = ";";

    private CsvExporter() { }

    public static String auctionsCsv(List<Auction> auctions,
                                     Function<String, String> categoryName,
                                     Function<Status, String> statusName,
                                     Function<Instant, String> formatDate) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        row(sb, "Nr", "Tytuł", "Kategoria", "Stan", "Wystawiający",
            "Cena wywoławcza (pkt)", "Cena aktualna/końcowa (pkt)",
            "Liczba ofert", "Lider / Zwycięzca", "Termin (Europe/Warsaw)");
        for (Auction a : auctions) {
            String leader = a.status() == Status.CANCELLED || a.leaderName() == null ? "—" : a.leaderName();
            long price = a.currentPrice() == null ? a.startingPrice() : a.currentPrice();
            row(sb,
                String.valueOf(a.auctionNumber()),
                a.title(),
                categoryName.apply(a.category()),
                statusName.apply(a.status()),
                a.ownerName(),
                String.valueOf(a.startingPrice()),
                String.valueOf(price),
                String.valueOf(a.bidCount()),
                leader,
                formatDate.apply(a.endAt()));
        }
        return sb.toString();
    }

    public static String bidsCsv(Auction auction, List<Bid> bids, Function<Instant, String> formatDate) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        row(sb, "Aukcja", "Lp", "Licytujący", "ID licytującego", "Kwota (pkt)", "Czas przyjęcia (Europe/Warsaw)");
        String label = "#" + auction.auctionNumber() + " " + auction.title();
        for (Bid b : bids) {
            row(sb,
                label,
                String.valueOf(b.sequence()),
                b.bidderName(),
                String.valueOf(b.bidderId()),
                String.valueOf(b.amount()),
                formatDate.apply(b.acceptedAt()));
        }
        return sb.toString();
    }

    public static String logsCsv(List<JsonNode> logs,
                                 Function<String, String> formatDate,
                                 Function<String, String> eventLabel,
                                 Function<JsonNode, String> userLabel) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        row(sb, "Otrzymano (Europe/Warsaw)", "Czas zdarzenia", "Źródło", "Poziom",
            "Użytkownik", "ID użytkownika", "Zdarzenie", "Kod zdarzenia",
            "Aukcja", "Wiadomość", "ID żądania");
        for (JsonNode n : logs) {
            String auction = n.hasNonNull("auctionNumber")
                ? "#" + n.path("auctionNumber").asLong() + " " + n.path("auctionTitle").asText("")
                : n.path("auctionId").asText("");
            String rawType = n.path("eventType").asText("");
            row(sb,
                formatDate.apply(n.path("receivedAt").asText("")),
                formatDate.apply(n.path("clientOccurredAt").asText("")),
                n.path("origin").asText(""),
                n.path("level").asText(""),
                userLabel.apply(n),
                n.path("reportedByUserId").asText(""),
                eventLabel.apply(rawType),
                rawType,
                auction.strip(),
                n.path("message").asText(""),
                n.path("commandRequestId").asText(""));
        }
        return sb.toString();
    }

    public static String logsText(List<JsonNode> logs,
                                  String exportedAt,
                                  String filterSummary,
                                  Function<String, String> formatDate,
                                  Function<String, String> eventLabel,
                                  Function<JsonNode, String> userLabel) {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\r\n");
        sb.append("BidRoom — Eksport logów diagnostycznych (klient i serwer)\r\n");
        sb.append("Wygenerowano: ").append(exportedAt).append(" (Europe/Warsaw)\r\n");
        sb.append("Filtry: ").append(filterSummary).append("\r\n");
        sb.append("Liczba wpisów: ").append(logs.size()).append("\r\n");
        sb.append("================================================================================\r\n\r\n");
        for (JsonNode n : logs) {
            String rec = formatDate.apply(n.path("receivedAt").asText(""));
            String orig = n.path("origin").asText("");
            String lvl = n.path("level").asText("");
            String rawType = n.path("eventType").asText("");
            String label = eventLabel.apply(rawType);
            String usr = userLabel.apply(n);
            String msg = n.path("message").asText("");
            sb.append("[").append(rec).append("] ")
                .append(String.format("%-6s", orig)).append(" | ")
                .append(String.format("%-5s", lvl)).append(" | ")
                .append(usr).append(" | ")
                .append(label).append(" (").append(rawType).append(")\r\n");
            sb.append("    ").append(msg).append("\r\n");
            if (n.hasNonNull("auctionNumber") || n.hasNonNull("auctionId")) {
                String auc = n.hasNonNull("auctionNumber")
                    ? "#" + n.path("auctionNumber").asLong() + " " + n.path("auctionTitle").asText("") + " (" + n.path("auctionId").asText("") + ")"
                    : n.path("auctionId").asText("");
                sb.append("    Aukcja: ").append(auc.strip()).append("\r\n");
            }
            if (n.hasNonNull("commandRequestId")) {
                sb.append("    ID żądania: ").append(n.path("commandRequestId").asText("")).append("\r\n");
            }
            sb.append("\r\n");
        }
        return sb.toString();
    }

    public static String chatLogsCsv(List<JsonNode> messages,
                                     Function<String, String> formatDate,
                                     Function<JsonNode, String> scopeLabel,
                                     Function<JsonNode, String> targetLabel) {
        StringBuilder sb = new StringBuilder(UTF8_BOM);
        row(sb, "ID", "Czas (Europe/Warsaw)", "Zakres", "Nadawca", "Login nadawcy", "ID nadawcy",
            "Status konta nadawcy", "Odbiorca / Aukcja", "Treść wiadomości");
        for (JsonNode n : messages) {
            row(sb,
                String.valueOf(n.path("id").asLong()),
                formatDate.apply(n.path("createdAt").asText("")),
                scopeLabel.apply(n),
                n.path("senderName").asText(""),
                "@" + n.path("senderLogin").asText(""),
                String.valueOf(n.path("senderId").asLong()),
                n.path("senderEnabled").asBoolean(true) ? "Aktywne" : "Zablokowane",
                targetLabel.apply(n),
                n.path("body").asText(""));
        }
        return sb.toString();
    }

    public static String chatLogsText(List<JsonNode> messages,
                                      String exportedAt,
                                      String filterSummary,
                                      Function<String, String> formatDate,
                                      Function<JsonNode, String> scopeLabel,
                                      Function<JsonNode, String> targetLabel) {
        StringBuilder sb = new StringBuilder();
        sb.append("================================================================================\r\n");
        sb.append("BidRoom — Eksport logów czatu (moderacja)\r\n");
        sb.append("Wygenerowano: ").append(exportedAt).append(" (Europe/Warsaw)\r\n");
        sb.append("Filtry: ").append(filterSummary).append("\r\n");
        sb.append("Liczba wiadomości: ").append(messages.size()).append("\r\n");
        sb.append("================================================================================\r\n\r\n");
        for (JsonNode n : messages) {
            String time = formatDate.apply(n.path("createdAt").asText(""));
            String sender = n.path("senderName").asText("") + " (@" + n.path("senderLogin").asText("") + ", #" + n.path("senderId").asLong() + ")";
            String status = n.path("senderEnabled").asBoolean(true) ? "AKTYWNE" : "ZABLOKOWANE";
            sb.append("[#").append(n.path("id").asLong()).append(" | ").append(time).append("] ")
                .append(scopeLabel.apply(n)).append(" | ")
                .append(sender).append(" [").append(status).append("] -> ")
                .append(targetLabel.apply(n)).append("\r\n");
            sb.append("    ").append(n.path("body").asText("")).append("\r\n\r\n");
        }
        return sb.toString();
    }

    public static void write(Path destination, String csv) throws IOException {
        Files.writeString(destination, csv, StandardCharsets.UTF_8);
    }

    private static void row(StringBuilder sb, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) sb.append(SEP);
            sb.append(escape(cells[i]));
        }
        sb.append("\r\n");
    }

    static String escape(String value) {
        if (value == null) return "";
        boolean needsQuotes = value.contains(SEP) || value.contains("\"")
            || value.contains("\n") || value.contains("\r");
        if (!needsQuotes) return value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
