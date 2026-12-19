package pl.edu.bidroom.client.ui;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import pl.edu.bidroom.client.ClientGateway;
import pl.edu.bidroom.common.Models.ChatMessage;
import pl.edu.bidroom.common.Models.User;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/** Reusable real-time chat panel with emoji picker for global chat and live auction rooms. */
final class ChatPanel extends VBox {
    private static final DateTimeFormatter TIME_FMT =
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("Europe/Warsaw"));
    private static final List<String> EMOJIS = List.of(
        "😀", "😂", "😊", "😍", "😎", "🤩", "😮", "🤔",
        "😅", "🙌", "👏", "👍", "👎", "💖", "🔥", "⚡",
        "💰", "💎", "🏆", "🎉", "🚀", "🤝", "👀", "⏳",
        "🔔", "🎁", "🎧", "💻", "🎒", "☕", "🎓", "✨"
    );

    private final ClientGateway gateway;
    private final UUID auctionId;
    private final BiConsumer<String, Boolean> onMessage;
    private final ScrollPane listScroll = new ScrollPane();
    private final VBox messagesBox = new VBox(10);
    private final Label emptyLabel = new Label("Brak wiadomości — napisz pierwszy! 👋");
    private final Label statusLabel = new Label("");
    private final FlowPane emojiTray = new FlowPane(5, 5);
    private final ToggleButton emojiToggle = new ToggleButton("😊");
    private final TextField input = new TextField();
    private final Button sendBtn = new Button("Wyślij");
    private final Set<Long> seenIds = new HashSet<>();
    private boolean sending;
    private boolean loading;

    ChatPanel(ClientGateway gateway, UUID auctionId, String heading, String subtitle,
              double listPrefHeight, BiConsumer<String, Boolean> onMessage) {
        this.gateway = gateway;
        this.auctionId = auctionId;
        this.onMessage = onMessage;

        setId(auctionId == null ? "globalChatPanel" : "auctionChatPanel");
        setSpacing(10);
        setMinWidth(0);
        getStyleClass().addAll("card", "chat-panel");

        Label title = new Label(heading);
        title.getStyleClass().add("card-title");
        Label sub = new Label(subtitle);
        sub.getStyleClass().add("subtitle");
        sub.setWrapText(true);
        statusLabel.getStyleClass().add("card-caption");
        statusLabel.visibleProperty().bind(statusLabel.textProperty().isNotEmpty());
        statusLabel.managedProperty().bind(statusLabel.visibleProperty());

        HBox headerRow = new HBox(10, title, spacer(), statusLabel);
        headerRow.setAlignment(Pos.CENTER_LEFT);
        VBox header = new VBox(3, headerRow, sub);

        emptyLabel.getStyleClass().add("chat-empty");
        emptyLabel.setWrapText(true);

        messagesBox.setFillWidth(true);
        messagesBox.getStyleClass().add("chat-messages");
        messagesBox.getChildren().add(emptyLabel);

        listScroll.setContent(messagesBox);
        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        listScroll.setPrefViewportHeight(listPrefHeight);
        listScroll.setMinViewportHeight(Math.min(180, listPrefHeight));
        listScroll.getStyleClass().add("chat-scroll");

        emojiTray.getStyleClass().add("emoji-tray");
        emojiTray.setAlignment(Pos.CENTER_LEFT);
        for (String emoji : EMOJIS) {
            Button btn = new Button(emoji);
            btn.getStyleClass().addAll("secondary", "emoji-button");
            btn.setFocusTraversable(false);
            btn.setOnAction(e -> insertEmoji(emoji));
            emojiTray.getChildren().add(btn);
        }
        emojiTray.setVisible(false);
        emojiTray.setManaged(false);

        emojiToggle.setId(auctionId == null ? "globalChatEmoji" : "auctionChatEmoji");
        emojiToggle.getStyleClass().addAll("secondary", "chat-emoji-toggle");
        emojiToggle.setTooltip(new Tooltip("Wstaw emotkę"));
        emojiToggle.setOnAction(e -> {
            boolean open = emojiToggle.isSelected();
            emojiTray.setVisible(open);
            emojiTray.setManaged(open);
        });

        input.setId(auctionId == null ? "globalChatInput" : "auctionChatInput");
        input.setPromptText(auctionId == null
            ? "Napisz wiadomość do użytkowników… (Enter, aby wysłać)"
            : "Napisz na czacie tej aukcji… (Enter, aby wysłać)");
        input.getStyleClass().add("chat-input");
        input.setMinWidth(0);
        HBox.setHgrow(input, Priority.ALWAYS);
        input.setOnAction(e -> sendCurrent());

        sendBtn.setId(auctionId == null ? "globalChatSend" : "auctionChatSend");
        sendBtn.setOnAction(e -> sendCurrent());

        HBox composer = new HBox(8, input, emojiToggle, sendBtn);
        composer.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(header, listScroll, emojiTray, composer);
        syncOnline();
        reload();
    }

    UUID auctionId() {
        return auctionId;
    }

    void reload() {
        if (loading || !gateway.online()) return;
        loading = true;
        statusLabel.setText("Ładowanie…");
        gateway.submit(() -> gateway.loadChat(auctionId, 80), (items, error) -> Platform.runLater(() -> {
            loading = false;
            if (getScene() == null) return;
            if (error != null) {
                statusLabel.setText("Nie pobrano historii czatu.");
                return;
            }
            statusLabel.setText(items.isEmpty() ? "" : items.size() + " wiad.");
            seenIds.clear();
            messagesBox.getChildren().clear();
            if (items.isEmpty()) {
                messagesBox.getChildren().add(emptyLabel);
            } else {
                for (ChatMessage msg : items) {
                    if (seenIds.add(msg.id())) messagesBox.getChildren().add(bubbleFor(msg));
                }
                scrollToBottom();
            }
        }));
    }

    void appendMessage(ChatMessage msg) {
        if (msg == null || !Objects.equals(msg.auctionId(), auctionId)) return;
        if (!seenIds.add(msg.id())) return;
        boolean nearBottom = listScroll.getVvalue() >= 0.88 || messagesBox.getChildren().size() <= 3;
        User viewer = gateway.user();
        boolean isOwn = viewer != null && viewer.id().equals(msg.senderId());
        messagesBox.getChildren().remove(emptyLabel);
        messagesBox.getChildren().add(bubbleFor(msg));
        while (messagesBox.getChildren().size() > 150) {
            messagesBox.getChildren().removeFirst();
        }
        statusLabel.setText(seenIds.size() + " wiad.");
        if (nearBottom || isOwn) scrollToBottom();
    }

    void syncOnline() {
        boolean disabled = sending || !gateway.online() || gateway.user() == null;
        if (sendBtn.isDisable() != disabled) sendBtn.setDisable(disabled);
    }

    private void insertEmoji(String emoji) {
        int pos = input.getCaretPosition();
        String current = input.getText() == null ? "" : input.getText();
        int safePos = Math.clamp(pos, 0, current.length());
        String next = current.substring(0, safePos) + emoji + current.substring(safePos);
        if (next.length() <= 500) {
            input.setText(next);
            input.positionCaret(safePos + emoji.length());
        }
        input.requestFocus();
    }

    private void sendCurrent() {
        if (sending || !gateway.online() || gateway.user() == null) return;
        String text = input.getText() == null ? "" : input.getText().strip();
        if (text.isEmpty()) return;
        if (text.length() > 500) {
            onMessage.accept("Wiadomość może mieć maksymalnie 500 znaków.", true);
            return;
        }
        sending = true;
        syncOnline();
        gateway.submit(() -> gateway.sendChat(auctionId, text), (saved, error) -> Platform.runLater(() -> {
            sending = false;
            syncOnline();
            if (getScene() == null) return;
            if (error != null) {
                onMessage.accept(error.getMessage() == null ? "Nie udało się wysłać wiadomości." : error.getMessage(), true);
                return;
            }
            input.clear();
            appendMessage(saved);
            input.requestFocus();
        }));
    }

    private HBox bubbleFor(ChatMessage msg) {
        User viewer = gateway.user();
        boolean own = viewer != null && viewer.id().equals(msg.senderId());

        Label sender = new Label(own ? "Ty" : msg.senderName());
        sender.getStyleClass().add("chat-sender");
        Label time = new Label(formatTime(msg.createdAt()));
        time.getStyleClass().add("chat-time");

        HBox meta = new HBox(6, sender);
        if (msg.senderAdmin()) {
            Label badge = new Label("ADMIN");
            badge.getStyleClass().add("chat-admin-badge");
            meta.getChildren().add(badge);
        }
        meta.getChildren().add(time);
        meta.setAlignment(Pos.CENTER_LEFT);

        Label body = new Label(msg.body());
        body.setWrapText(true);
        body.getStyleClass().add("chat-body");
        body.setMaxWidth(520);

        VBox bubble = new VBox(3, meta, body);
        bubble.getStyleClass().addAll("chat-bubble", own ? "chat-bubble-own" : "chat-bubble-other");
        bubble.setMaxWidth(560);

        HBox row = new HBox(8);
        row.setFillHeight(false);
        if (own) {
            row.setAlignment(Pos.CENTER_RIGHT);
            row.getChildren().add(bubble);
        } else {
            row.setAlignment(Pos.TOP_LEFT);
            row.getChildren().addAll(Visuals.avatar(msg.senderId(), 26), bubble);
        }
        return row;
    }

    private void scrollToBottom() {
        Platform.runLater(() -> {
            messagesBox.applyCss();
            messagesBox.layout();
            listScroll.setVvalue(1.0);
        });
    }

    private static String formatTime(Instant instant) {
        return instant == null ? "" : TIME_FMT.format(instant);
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }
}
