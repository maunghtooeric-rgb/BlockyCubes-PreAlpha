package com.blocky.cubes.server;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.esotericsoftware.kryonet.Server;
import com.blocky.cubes.network.NetworkPackets;
import com.blocky.cubes.network.UPnPManager;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Dedicated server for Blocky Cubes.
 * Runs headlessly without graphics, managing player connections and world state.
 */
public class DedicatedServer {
    private static final int BUFFER_SIZE = 8192;
    private static final float TICK_RATE = 20f; // 20 ticks per second
    private static final float TICK_INTERVAL = 1f / TICK_RATE;
    
    private final String serverName;
    private final int port;
    private final long worldSeed;
    private final boolean enableUPnP;
    
    private Server server;
    private UPnPManager upnpManager;
    private boolean running = false;
    
    // Player management
    private int nextPlayerId = 1;
    private final Map<Connection, PlayerInfo> players = new ConcurrentHashMap<>();
    private final Map<Integer, Connection> playerConnections = new ConcurrentHashMap<>();
    
    // Server statistics
    private long startTime;
    private int totalConnections = 0;
    
    /**
     * Simple player info for tracking connected players.
     */
    public static class PlayerInfo {
        public int playerId;
        public String playerName;
        public float x, y, z;
        public float yaw, pitch;
        public long joinTime;
        
        public PlayerInfo(int playerId, String playerName) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.joinTime = System.currentTimeMillis();
        }
    }
    
    public DedicatedServer(String serverName, int port, long worldSeed, boolean enableUPnP) {
        this.serverName = serverName;
        this.port = port;
        this.worldSeed = worldSeed;
        this.enableUPnP = enableUPnP;
    }
    
    /**
     * Start the dedicated server.
     */
    public boolean start() {
        System.out.println("[Server] Starting dedicated server...");
        
        // Setup UPnP if enabled
        if (enableUPnP) {
            upnpManager = new UPnPManager();
            System.out.println("[Server] Discovering UPnP gateway...");
            if (upnpManager.discoverSync()) {
                System.out.println("[Server] Found UPnP gateway: " + upnpManager.getGatewayName());
                if (upnpManager.openPortSync(port)) {
                    System.out.println("[Server] UPnP port forwarding enabled!");
                    System.out.println("[Server] External IP: " + upnpManager.getExternalIPAddress());
                } else {
                    System.out.println("[Server] UPnP port forwarding failed (continuing anyway)");
                }
            } else {
                System.out.println("[Server] UPnP not available (LAN only mode)");
            }
        }
        
        try {
            server = new Server(BUFFER_SIZE, BUFFER_SIZE);
            registerPackets(server.getKryo());
            
            server.addListener(new Listener() {
                @Override
                public void connected(Connection connection) {
                    onClientConnected(connection);
                }
                
                @Override
                public void disconnected(Connection connection) {
                    onClientDisconnected(connection);
                }
                
                @Override
                public void received(Connection connection, Object object) {
                    onReceived(connection, object);
                }
            });
            
            server.bind(port, port);
            server.start();
            
            running = true;
            startTime = System.currentTimeMillis();
            
            System.out.println("[Server] Server started on port " + port);
            System.out.println("[Server] Waiting for players...");
            
            // Start the server tick loop in a separate thread
            new Thread(this::serverLoop, "ServerTick").start();
            
            return true;
            
        } catch (IOException e) {
            System.err.println("[Server] Failed to start: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Main server loop - handles ticking and updates.
     */
    private void serverLoop() {
        long lastTick = System.nanoTime();
        
        while (running) {
            long now = System.nanoTime();
            float delta = (now - lastTick) / 1_000_000_000f;
            
            if (delta >= TICK_INTERVAL) {
                tick(delta);
                lastTick = now;
            }
            
            // Sleep a bit to not spin CPU
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                break;
            }
        }
    }
    
    /**
     * Server tick - called TICK_RATE times per second.
     */
    private void tick(float delta) {
        // Future: Update entity AI, world simulation, etc.
        // For now, the dedicated server just relays packets
    }
    
    /**
     * Stop the server.
     */
    public void stop() {
        if (!running) return;
        
        running = false;
        
        // Notify all players
        if (server != null) {
            server.sendToAllTCP(new NetworkPackets.ServerShutdown("Server shutting down"));
            server.stop();
        }
        
        // Close UPnP ports
        if (upnpManager != null) {
            upnpManager.closePortsSync();
        }
        
        System.out.println("[Server] Server stopped.");
    }
    
    /**
     * Register all packet classes with Kryo.
     */
    private void registerPackets(Kryo kryo) {
        kryo.register(NetworkPackets.JoinRequest.class);
        kryo.register(NetworkPackets.JoinResponse.class);
        kryo.register(NetworkPackets.PlayerJoined.class);
        kryo.register(NetworkPackets.PlayerLeft.class);
        kryo.register(NetworkPackets.PlayerPosition.class);
        kryo.register(NetworkPackets.BlockPlace.class);
        kryo.register(NetworkPackets.BlockBreak.class);
        kryo.register(NetworkPackets.ChatMessage.class);
        kryo.register(NetworkPackets.Ping.class);
        kryo.register(NetworkPackets.Pong.class);
        kryo.register(NetworkPackets.PlayerListRequest.class);
        kryo.register(NetworkPackets.PlayerInfo.class);
        kryo.register(NetworkPackets.ServerShutdown.class);
        kryo.register(NetworkPackets.EntitySpawn.class);
        kryo.register(NetworkPackets.EntityDespawn.class);
        kryo.register(NetworkPackets.EntityPosition.class);
        kryo.register(NetworkPackets.EntityPositionBatch.class);
        kryo.register(int[].class);
        kryo.register(float[].class);
    }
    
    private void onClientConnected(Connection connection) {
        String addr = connection.getRemoteAddressTCP() != null ? 
            connection.getRemoteAddressTCP().toString() : "unknown";
        System.out.println("[Server] Client connecting from: " + addr);
        totalConnections++;
    }
    
    private void onClientDisconnected(Connection connection) {
        PlayerInfo player = players.remove(connection);
        if (player != null) {
            playerConnections.remove(player.playerId);
            
            // Notify other players
            server.sendToAllTCP(new NetworkPackets.PlayerLeft(player.playerId));
            
            System.out.println("[Server] Player " + player.playerName + " (ID: " + player.playerId + ") disconnected");
            System.out.println("[Server] Players online: " + players.size());
        }
    }
    
    private void onReceived(Connection connection, Object object) {
        if (object instanceof NetworkPackets.JoinRequest) {
            handleJoinRequest(connection, (NetworkPackets.JoinRequest) object);
        }
        else if (object instanceof NetworkPackets.PlayerPosition) {
            handlePlayerPosition(connection, (NetworkPackets.PlayerPosition) object);
        }
        else if (object instanceof NetworkPackets.BlockPlace) {
            handleBlockPlace(connection, (NetworkPackets.BlockPlace) object);
        }
        else if (object instanceof NetworkPackets.BlockBreak) {
            handleBlockBreak(connection, (NetworkPackets.BlockBreak) object);
        }
        else if (object instanceof NetworkPackets.ChatMessage) {
            handleChatMessage(connection, (NetworkPackets.ChatMessage) object);
        }
    }
    
    private void handleJoinRequest(Connection connection, NetworkPackets.JoinRequest request) {
        int playerId = nextPlayerId++;
        PlayerInfo player = new PlayerInfo(playerId, request.playerName);
        
        players.put(connection, player);
        playerConnections.put(playerId, connection);
        
        // Send acceptance
        NetworkPackets.JoinResponse response = new NetworkPackets.JoinResponse(
            playerId, worldSeed, true, "Welcome to " + serverName + "!"
        );
        connection.sendTCP(response);
        
        // Send info about existing players
        for (PlayerInfo existingPlayer : players.values()) {
            if (existingPlayer.playerId != playerId) {
                NetworkPackets.PlayerInfo info = new NetworkPackets.PlayerInfo(
                    existingPlayer.playerId, existingPlayer.playerName,
                    existingPlayer.x, existingPlayer.y, existingPlayer.z, existingPlayer.yaw
                );
                connection.sendTCP(info);
            }
        }
        
        // Notify other players about the new player
        NetworkPackets.PlayerJoined joined = new NetworkPackets.PlayerJoined(
            playerId, request.playerName, 0, 0, 0, 0
        );
        server.sendToAllExceptTCP(connection.getID(), joined);
        
        System.out.println("[Server] Player " + request.playerName + " (ID: " + playerId + ") joined");
        System.out.println("[Server] Players online: " + players.size());
    }
    
    private void handlePlayerPosition(Connection connection, NetworkPackets.PlayerPosition pos) {
        PlayerInfo player = players.get(connection);
        if (player != null) {
            player.x = pos.x;
            player.y = pos.y;
            player.z = pos.z;
            player.yaw = pos.yaw;
            player.pitch = pos.pitch;
            pos.playerId = player.playerId;
            
            // Relay to other players
            for (Connection c : server.getConnections()) {
                if (c != connection) {
                    c.sendUDP(pos);
                }
            }
        }
    }
    
    private void handleBlockPlace(Connection connection, NetworkPackets.BlockPlace block) {
        PlayerInfo player = players.get(connection);
        if (player != null) {
            block.playerId = player.playerId;
            server.sendToAllTCP(block);
            // Future: Store block changes for persistence
        }
    }
    
    private void handleBlockBreak(Connection connection, NetworkPackets.BlockBreak block) {
        PlayerInfo player = players.get(connection);
        if (player != null) {
            block.playerId = player.playerId;
            server.sendToAllTCP(block);
            // Future: Store block changes for persistence
        }
    }
    
    private void handleChatMessage(Connection connection, NetworkPackets.ChatMessage chat) {
        PlayerInfo player = players.get(connection);
        if (player != null) {
            chat.playerId = player.playerId;
            System.out.println("[Chat] <" + player.playerName + "> " + chat.message);
            server.sendToAllTCP(chat);
        }
    }
    
    // ==================== Console Commands ====================
    
    /**
     * Print server status.
     */
    public void printStatus() {
        long uptime = System.currentTimeMillis() - startTime;
        long hours = uptime / 3600000;
        long minutes = (uptime % 3600000) / 60000;
        long seconds = (uptime % 60000) / 1000;
        
        System.out.println("=== Server Status ===");
        System.out.println("Name: " + serverName);
        System.out.println("Port: " + port);
        System.out.println("World Seed: " + worldSeed);
        System.out.println("Players: " + players.size());
        System.out.println("Total Connections: " + totalConnections);
        System.out.println("Uptime: " + hours + "h " + minutes + "m " + seconds + "s");
        if (upnpManager != null && upnpManager.isAvailable()) {
            System.out.println("External IP: " + upnpManager.getExternalIPAddress());
        }
        System.out.println("=====================");
    }
    
    /**
     * List all connected players.
     */
    public void listPlayers() {
        if (players.isEmpty()) {
            System.out.println("No players connected.");
            return;
        }
        
        System.out.println("=== Connected Players ===");
        for (PlayerInfo player : players.values()) {
            long sessionTime = (System.currentTimeMillis() - player.joinTime) / 1000;
            System.out.printf("  [%d] %s - at (%.1f, %.1f, %.1f) - %ds online%n",
                player.playerId, player.playerName, player.x, player.y, player.z, sessionTime);
        }
        System.out.println("=========================");
    }
    
    /**
     * Kick a player by ID.
     */
    public void kickPlayer(int playerId) {
        Connection connection = playerConnections.get(playerId);
        if (connection != null) {
            PlayerInfo player = players.get(connection);
            if (player != null) {
                System.out.println("[Server] Kicking player: " + player.playerName);
                connection.sendTCP(new NetworkPackets.ServerShutdown("You have been kicked"));
                connection.close();
            }
        } else {
            System.out.println("[Server] Player ID " + playerId + " not found");
        }
    }
    
    /**
     * Broadcast a message to all players.
     */
    public void broadcast(String message) {
        NetworkPackets.ChatMessage chat = new NetworkPackets.ChatMessage(0, message);
        server.sendToAllTCP(chat);
        System.out.println("[Broadcast] " + message);
    }
    
    // Getters
    public boolean isRunning() { return running; }
    public int getPlayerCount() { return players.size(); }
    public String getServerName() { return serverName; }
}
