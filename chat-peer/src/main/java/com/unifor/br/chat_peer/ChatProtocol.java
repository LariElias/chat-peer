package com.unifor.br.chat_peer;

import java.util.Set;

public final class ChatProtocol {

    public enum MessageType {
        HELLO,
        MSG,
        CHAT,
        PEERS,
        PEER_LIST,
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
        MessageType type = parseType(parts[0]);
        return new ParsedMessage(type, parts);
    }

    private static MessageType parseType(String rawType) {
        if (rawType == null) {
            return MessageType.UNKNOWN;
        }
        return switch (rawType) {
            case "HELLO" -> MessageType.HELLO;
            case "MSG" -> MessageType.MSG;
            case "CHAT" -> MessageType.CHAT;
            case "PEERS" -> MessageType.PEERS;
            case "PEER_LIST" -> MessageType.PEER_LIST;
            case "BYE" -> MessageType.BYE;
            default -> MessageType.UNKNOWN;
        };
    }

    public static String hello(String userName, int listenPort) {
        return "HELLO|" + userName + "|" + listenPort;
    }

    public static String buildChat(String messageId, String sender, String text) {
        return "MSG|" + messageId + "|" + sender + "|" + text;
    }

    public static String peers(Set<PeerEndpoint> knownPeers) {
        StringBuilder peers = new StringBuilder();
        for (PeerEndpoint peer : knownPeers) {
            if (peers.length() > 0) {
                peers.append(",");
            }
            peers.append(peer.host()).append(":").append(peer.port());
        }
        return "PEERS|" + peers;
    }

    public static String bye(String userName) {
        return "BYE|" + userName;
    }
}
