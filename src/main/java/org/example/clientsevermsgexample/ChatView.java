package org.example.clientsevermsgexample;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

public class ChatView {
    @FXML private Button button_send;
    @FXML private TextField tf_message;
    @FXML private ScrollPane sp_main;
    @FXML private VBox vbox_messages;
    @FXML private Label connectionStatus;

    private ChatConnection connection;
    private boolean windowClosed;

    void start(boolean server) {
        String otherUser = server ? "User 1" : "User 2";
        tf_message.setDisable(true);
        button_send.setDisable(true);
        button_send.setOnAction(event -> sendMessage());
        tf_message.setOnAction(event -> sendMessage());
        connection = new ChatConnection(
                message -> onUi(() -> addMessage(otherUser, message, false)),
                message -> onUi(() -> addMessage("You", message, true)),
                status -> onUi(() -> connectionStatus.setText(status)),
                connected -> onUi(() -> {
                    button_send.setDisable(!connected);
                    tf_message.setDisable(!connected);
                    if (connected) tf_message.requestFocus();
                }));
        connection.start(server);
    }

    private void sendMessage() {
        String message = tf_message.getText().strip();
        if (message.isEmpty() || button_send.isDisabled()) return;
        if (message.length() > 10000) {
            connectionStatus.setText("Message is too long.");
            return;
        }
        connection.send(message);
        tf_message.clear();
    }

    private void addMessage(String author, String message, boolean outgoing) {
        Label bubble = new Label(author + ": " + message);
        bubble.setWrapText(true);
        bubble.setMaxWidth(280);
        bubble.setStyle(outgoing
                ? "-fx-background-color: #d9eaff; -fx-padding: 8; -fx-background-radius: 8;"
                : "-fx-background-color: #eeeeee; -fx-padding: 8; -fx-background-radius: 8;");
        HBox row = new HBox(bubble);
        row.setAlignment(outgoing ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        vbox_messages.getChildren().add(row);
        Platform.runLater(() -> sp_main.setVvalue(1.0));
    }

    private void onUi(Runnable action) {
        Platform.runLater(() -> {
            if (!windowClosed) action.run();
        });
    }

    void close() {
        windowClosed = true;
        if (connection != null) connection.close();
    }
}
