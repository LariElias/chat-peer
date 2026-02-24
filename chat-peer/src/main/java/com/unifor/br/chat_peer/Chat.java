package com.unifor.br.chat_peer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Scanner;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public class Chat {

    private static final DateTimeFormatter HOUR_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String CMD_EXIT = "/exit";
    private static final String CMD_PEERS = "/peers";
    private static final String CMD_HISTORY = "/history";
    private static final String CMD_CONNECT = "/connect";

    private final String userName;
    private final int listenPort;
    private final ServerSocket serverSocket;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private final Set<PeerSession> sessions = ConcurrentHashMap.newKeySet();
    private final Set<String> connectedEndpoints = ConcurrentHashMap.newKeySet();
    private final Set<String> seenMessageIds = ConcurrentHashMap.newKeySet();
    private final Set<PeerEndpoint> knownPeers = ConcurrentHashMap.newKeySet();
    private final List<String> history = Collections.synchronizedList(new ArrayList<>());

    public Chat(String userName, int port) {
        this.userName = userName;
        this.listenPort = port;
        try {
            this.serverSocket = new ServerSocket(port);
        } catch (IOException e) {
            throw new RuntimeException("Nao foi possivel abrir a porta " + port, e);
        }
        knownPeers.add(new PeerEndpoint("127.0.0.1", port));
        knownPeers.add(new PeerEndpoint("localhost", port));
        System.out.println("Peer " + userName + " ouvindo na porta: " + port);
    }

    public void start() {
        Runtime.getRuntime().addShutdownHook(new Thread(this::shutdown));
        new Thread(this::listenForConnections, "chat-accept-" + listenPort).start();
        new Thread(this::listenForUserInput, "chat-input-" + listenPort).start();
        printHelp();
    }

    private void printHelp() {
        System.out.println("Comandos:");
        System.out.println("  /peers                - lista peers conhecidos");
        System.out.println("  /history              - mostra historico da sessao");
        System.out.println("  /connect host porta   - conecta manualmente a um peer");
        System.out.println("  /exit                 - encerra com fechamento seguro");
    }

    private void listenForUserInput() {
        try {
            BufferedReader userInput = new BufferedReader(new InputStreamReader(System.in));
            while (running.get()) {
                String input = userInput.readLine();
                if (input == null) {
                    break;
                }
                String line = input.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (CMD_EXIT.equalsIgnoreCase(line)) {
                    shutdown();
                    break;
                }
                if (CMD_PEERS.equalsIgnoreCase(line)) {
                    printPeers();
                    continue;
                }
                if (CMD_HISTORY.equalsIgnoreCase(line)) {
                    printHistory();
                    continue;
                }
                if (line.toLowerCase().startsWith(CMD_CONNECT + " ")) {
                    handleConnectCommand(line);
                    continue;
                }
                sendLocalMessage(line);
            }
        } catch (IOException e) {
            if (running.get()) {
                System.out.println("Falha ao ler entrada do usuario: " + e.getMessage());
            }
        }
    }

    private void handleConnectCommand(String line) {
        String[] parts = line.split("\\s+");
        if (parts.length != 3) {
            System.out.println("Uso: /connect host porta");
            return;
        }
        try {
            int port = Integer.parseInt(parts[2]);
            connectToPeer(parts[1], port);
        } catch (NumberFormatException ex) {
            System.out.println("Porta invalida: " + parts[2]);
        }
    }

    private void sendLocalMessage(String text) {
        String id = UUID.randomUUID().toString();
        sendChatBroadcast(id, text);
    }

    private void sendChatBroadcast(String messageId, String userText) {
        if (sessions.isEmpty()) {
            System.out.println("Nenhum peer conectado. Mensagem nao foi enviada.");
            return;
        }
        String protocolMessage = ChatProtocol.buildChat(messageId, userName, userText);
        seenMessageIds.add(messageId);
        String entry = formatHistoryEntry(userName, userText);
        history.add(entry);
        System.out.println(entry);
        broadcastRaw(protocolMessage, null);
    }

    private void broadcastRaw(String rawMessage, PeerSession except) {
        for (PeerSession session : sessions) {
            if (session != except && session.isActive()) {
                session.send(rawMessage);
            }
        }
    }

    private void listenForConnections() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                PeerSession session = new PeerSession(socket, new PeerSession.Listener() {
                    @Override
                    public void onMessage(PeerSession session, String rawLine) {
                        onMessageReceived(session, rawLine);
                    }

                    @Override
                    public void onClosed(PeerSession session, IOException error) {
                        onSessionClosed(session, error);
                    }
                }, running::get);
                sessions.add(session);
                session.start();
                sendHello(session);
                sendPeerList(session);
            } catch (IOException e) {
                if (running.get()) {
                    System.out.println("Falha ao aceitar conexao: " + e.getMessage());
                }
            }
        }
    }

    public void connectToPeer(String host, int port) {
        if (!running.get()) {
            return;
        }
        if (isSelf(host, port)) {
            System.out.println("Ignorando conexao com o proprio peer.");
            return;
        }
        String endpointKey = endpointKey(host, port);
        if (connectedEndpoints.contains(endpointKey)) {
            return;
        }
        try {
            Socket socket = new Socket(host, port);
            PeerSession session = new PeerSession(socket, new PeerSession.Listener() {
                @Override
                public void onMessage(PeerSession session, String rawLine) {
                    onMessageReceived(session, rawLine);
                }

                @Override
                public void onClosed(PeerSession session, IOException error) {
                    onSessionClosed(session, error);
                }
            }, running::get);
            session.setEndpointKey(endpointKey);
            sessions.add(session);
            connectedEndpoints.add(endpointKey);
            knownPeers.add(new PeerEndpoint(host, port));
            session.start();
            sendHello(session);
            sendPeerList(session);
            System.out.println("Conectado ao peer em " + host + ":" + port);
        } catch (IOException e) {
            System.out.println("Nao foi possivel conectar em " + host + ":" + port + " -> " + e.getMessage());
        }
    }

    private void sendHello(PeerSession session) {
        session.send(ChatProtocol.hello(userName, listenPort));
    }

    private void sendPeerList(PeerSession session) {
        session.send(ChatProtocol.peers(knownPeers));
    }

    private void onMessageReceived(PeerSession source, String rawLine) {
        ChatProtocol.ParsedMessage message = ChatProtocol.parse(rawLine);
        if (message == null) {
            return;
        }
        switch (message.type()) {
            case HELLO:
                handleHello(source, message);
                break;
            case MSG:
            case CHAT:
                handleIncomingMessage(source, message, rawLine);
                break;
            case PEERS:
            case PEER_LIST:
                handlePeerList(message);
                break;
            case BYE:
                source.close();
                break;
            default:
                break;
        }
    }

    private void handleHello(PeerSession session, ChatProtocol.ParsedMessage message) {
        if (message.parts().length < 3) {
            return;
        }
        String remoteName = message.parts()[1];
        int remotePort;
        try {
            remotePort = Integer.parseInt(message.parts()[2]);
        } catch (NumberFormatException e) {
            return;
        }
        session.setRemoteName(remoteName);
        String host = session.getRemoteAddress();
        if (isSelf(host, remotePort)) {
            session.close();
            return;
        }
        String key = endpointKey(host, remotePort);
        if (!connectedEndpoints.add(key)) {
            // Keep the current session if it is already registered with the same endpoint.
            if (!key.equals(session.getEndpointKey())) {
                session.close();
                return;
            }
        } else {
            String previousKey = session.getEndpointKey();
            if (previousKey != null && !previousKey.equals(key)) {
                connectedEndpoints.remove(previousKey);
            }
            session.setEndpointKey(key);
        }
        knownPeers.add(new PeerEndpoint(host, remotePort));
        System.out.println("Peer conectado: " + remoteName + " (" + host + ":" + remotePort + ")");
        sendPeerList(session);
    }

    private void handleIncomingMessage(PeerSession source, ChatProtocol.ParsedMessage message, String rawLine) {
        if (message.type() == ChatProtocol.MessageType.CHAT) {
            handleLegacyIncomingMessage(source, message, rawLine);
            return;
        }
        if (message.parts().length < 4) {
            return;
        }
        String id = message.parts()[1];
        if (!seenMessageIds.add(id)) {
            return;
        }
        String sender = message.parts()[2];
        String text = message.parts()[3];
        String entry = formatHistoryEntry(sender, text);
        history.add(entry);
        System.out.println(entry);
        broadcastRaw(rawLine, source);
    }

    private void handleLegacyIncomingMessage(PeerSession source, ChatProtocol.ParsedMessage message, String rawLine) {
        if (message.parts().length < 3) {
            return;
        }
        String id = "legacy-" + Integer.toHexString(rawLine.hashCode());
        if (!seenMessageIds.add(id)) {
            return;
        }
        String sender = message.parts()[1];
        String text = message.parts()[2];
        String entry = formatHistoryEntry(sender, text);
        history.add(entry);
        System.out.println(entry);
        broadcastRaw(rawLine, source);
    }

    private void handlePeerList(ChatProtocol.ParsedMessage message) {
        if (message.parts().length < 2) {
            return;
        }
        String peersRaw = message.parts()[1];
        if (peersRaw.isBlank()) {
            return;
        }
        String[] peers = peersRaw.split(",");
        for (String peer : peers) {
            String value = peer.trim();
            if (value.isEmpty()) {
                continue;
            }
            int idx = value.lastIndexOf(':');
            if (idx <= 0 || idx == value.length() - 1) {
                continue;
            }
            String host = value.substring(0, idx);
            int port;
            try {
                port = Integer.parseInt(value.substring(idx + 1));
            } catch (NumberFormatException e) {
                continue;
            }
            PeerEndpoint endpoint = new PeerEndpoint(host, port);
            if (knownPeers.add(endpoint) && !isSelf(host, port)) {
                connectToPeer(host, port);
            }
        }
    }

    private void onSessionClosed(PeerSession session, IOException error) {
        removeSession(session);
        if (error != null && running.get()) {
            System.out.println("Conexao encerrada com " + session.getRemoteName() + ": " + error.getMessage());
        }
    }

    private void printPeers() {
        System.out.println("Peers conhecidos:");
        for (PeerEndpoint peer : knownPeers) {
            System.out.println("  - " + peer.host() + ":" + peer.port());
        }
    }

    private void printHistory() {
        System.out.println("Historico da sessao:");
        synchronized (history) {
            if (history.isEmpty()) {
                System.out.println("  (sem mensagens)");
                return;
            }
            for (String line : history) {
                System.out.println("  " + line);
            }
        }
    }

    private String formatHistoryEntry(String sender, String message) {
        return "[" + LocalTime.now().format(HOUR_FORMAT) + "] " + sender + ": " + message;
    }

    private boolean isSelf(String host, int port) {
        return port == listenPort && ("127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host));
    }

    private String endpointKey(String host, int port) {
        return host + ":" + port;
    }

    private void removeSession(PeerSession session) {
        sessions.remove(session);
        String key = session.getEndpointKey();
        if (key != null) {
            connectedEndpoints.remove(key);
        }
    }

    public void shutdown() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        for (PeerSession session : new ArrayList<>(sessions)) {
            session.send(ChatProtocol.bye(userName));
            session.close();
        }
        try {
            serverSocket.close();
        } catch (IOException e) {
            System.out.println("Falha ao fechar socket do servidor: " + e.getMessage());
        }
        System.out.println("Chat encerrado.");
    }

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        System.out.println("Digite o nome do usuario:");
        String userName = scanner.nextLine();

        System.out.println("Digite a porta para escutar:");
        int port = scanner.nextInt();
        scanner.nextLine();

        Chat peer = new Chat(userName, port);

        System.out.println("Deseja conectar a outro peer? (s/n):");
        String resposta = scanner.nextLine();

        if (resposta.equalsIgnoreCase("s")) {
            System.out.println("Digite endereco do outro host:");
            String peerHost = scanner.nextLine();

            System.out.println("Digite a porta de outro peer:");
            int peerPort = scanner.nextInt();
            scanner.nextLine();

            peer.connectToPeer(peerHost, peerPort);
        }
        peer.start();
    }
}
