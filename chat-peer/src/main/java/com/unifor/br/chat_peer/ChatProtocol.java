package com.unifor.br.chat_peer;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;

public final class ChatProtocol {

    public enum MessageType {
        HELLO,
        MSG,
        PEERS,
        BYE,
        UNKNOWN
    }

    public record ParsedMessage(MessageType type, String[] parts) {
    }

    private ChatProtocol() {
    }

    public static ParsedMessage parse(String rawLine) {
        if (rawLine == null || rawLine.isBlank()) {
            return null;
        }
        String[] parts = rawLine.split("\\|", 4);
        if (parts.length == 0) {
            return null;
        }
        MessageType type;
        try {
            type = MessageType.valueOf(parts[0]);
        } catch (IllegalArgumentException ex) {
            type = MessageType.UNKNOWN;
        }
        return new ParsedMessage(type, parts);
    }

    public static String hello(String userName, int listenPort) {
        return "HELLO|" + encode(userName) + "|" + listenPort;
    }

    public static String message(String messageId, String sender, String text) {
        return "MSG|" + messageId + "|" + encode(sender) + "|" + encode(text);
    }

    public static String peers(Set<PeerEndpoint> knownPeers) {
        StringBuilder peers = new StringBuilder();
        for (PeerEndpoint peer : knownPeers) {
            if (peers.length() > 0) {
                peers.append(",");
            }
            peers.append(peer.host()).append(":").append(peer.port());
        }
        return "PEERS|" + encode(peers.toString());
    }

    public static String bye(String userName) {
        return "BYE|" + encode(userName);
    }

    public static String encode(String value) {
        return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    public static String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }
}
