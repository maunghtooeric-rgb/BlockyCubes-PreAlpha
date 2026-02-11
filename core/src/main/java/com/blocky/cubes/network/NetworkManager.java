package com.blocky.cubes.network;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector3;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryonet.Client;
import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.esotericsoftware.kryonet.Server;

/**
 * Handles all network communication for LAN multiplayer.
 * Can operate as either server (host) or client (joiner).
 */
public class NetworkManager {
    public static final int DEFAULT_PORT = 5567;
    private static final int BUFFER_SIZE = 8192;
    private static final float POSITION_UPDATE_INTERVAL = 0.05f; // 20 updates per second

    // Network mode
    public enum Mode { NONE, SERVER, CLIENT }
    private Mode mode = Mode.NONE;

    // KryoNet instances
    private Server server;
    private Client client;

    // Player management
    private int localPlayerId = -1;
    private String localPlayerName = "Player";
    private final Map<Integer, RemotePlayerData> remotePlayers = new ConcurrentHashMap<>();
    private int nextPlayerId = 1; // Server assigns IDs starting from 1

    // Connection tracking (server side)
    private final Map<Connection, Integer> connectionToPlayerId = new ConcurrentHashMap<>();

    // World seed (set by server, received by client)
    private long worldSeed;

    // Event listeners
    private final List<NetworkListener> listeners = new CopyOnWriteArrayList<>();

    // Position update timing
    private float positionUpdateTimer = 0f;
    private final Vector3 lastSentPosition = new Vector3();
    private float lastSentYaw = 0f, lastSentPitch = 0f;

    private volatile float authoritativeTimeOfDay = 0.25f;

    // Connection status
    private boolean connected = false;
    private String statusMessage = "";

    /**
     * Data structure for tracking remote players.
     */
    public static class RemotePlayerData {
        public int playerId;
        public String playerName;
        public float x, y, z;
        public float yaw, pitch;
        // For interpolation
        public float targetX, targetY, targetZ;
        public float targetYaw;

        public RemotePlayerData(int playerId, String playerName) {
            this.playerId = playerId;
            this.playerName = playerName;
        }

        public void setPosition(float x, float y, float z, float yaw, float pitch) {
            this.targetX = x;
            this.targetY = y;
            this.targetZ = z;
            this.targetYaw = yaw;
            this.pitch = pitch;
        }

        public void interpolate(float delta) {
            float t = Math.min(1f, delta * 15f); // Smooth interpolation
            x += (targetX - x) * t;
            y += (targetY - y) * t;
            z += (targetZ - z) * t;
            // Interpolate yaw carefully (handle wrap-around)
            float yawDiff = targetYaw - yaw;
            if (yawDiff > 180) yawDiff -= 360;
            if (yawDiff < -180) yawDiff += 360;
            yaw += yawDiff * t;
        }
    }

    public void setAuthoritativeTimeOfDay(float timeOfDay) {
        authoritativeTimeOfDay = timeOfDay;
    }

    public void sendTimeOfDay(float timeOfDay) {
        if (!connected || mode != Mode.SERVER) return;
        authoritativeTimeOfDay = timeOfDay;
        server.sendToAllUDP(new NetworkPackets.TimeOfDaySync(timeOfDay));
    }

    /**
     * Interface for receiving network events.
     */
    public interface NetworkListener {
        default void onPlayerJoined(int playerId, String playerName) {}
        default void onPlayerLeft(int playerId) {}
        default void onBlockPlaced(int playerId, int x, int y, int z, int blockType) {}
        default void onBlockBroken(int playerId, int x, int y, int z) {}
        default void onChatMessage(int playerId, String message) {}
        default void onConnected(int playerId, long worldSeed) {}
        default void onDisconnected(String reason) {}
        default void onConnectionFailed(String reason) {}
        default void onTimeOfDay(float timeOfDay) {}
        // Entity events (for clients receiving from host)
        default void onEntitySpawn(int entityId, int entityType, float x, float y, float z, float yaw) {}
        default void onEntityDespawn(int entityId) {}
        default void onEntityPosition(int entityId, float x, float y, float z, float yaw, 
                                      float vx, float vy, float vz, boolean onGround) {}
    }

    public NetworkManager() {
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
        kryo.register(NetworkPackets.TimeOfDaySync.class);
        kryo.register(NetworkPackets.BlockPlace.class);
        kryo.register(NetworkPackets.BlockBreak.class);
        kryo.register(NetworkPackets.ChatMessage.class);
        kryo.register(NetworkPackets.Ping.class);
        kryo.register(NetworkPackets.Pong.class);
        kryo.register(NetworkPackets.PlayerListRequest.class);
        kryo.register(NetworkPackets.PlayerInfo.class);
        kryo.register(NetworkPackets.ServerShutdown.class);
        // Entity packets
        kryo.register(NetworkPackets.EntitySpawn.class);
        kryo.register(NetworkPackets.EntityDespawn.class);
        kryo.register(NetworkPackets.EntityPosition.class);
        kryo.register(NetworkPackets.EntityPositionBatch.class);
        kryo.register(int[].class);
        kryo.register(float[].class);
    }

    /**
     * Start hosting a game on the specified port.
     */
    public boolean hostGame(int port, long worldSeed, String playerName) {
        if (mode != Mode.NONE) {
            Gdx.app.error("Network", "Already in a game!");
            return false;
        }

        this.worldSeed = worldSeed;
        this.localPlayerName = playerName;

        Gdx.app.log("Network", "Starting server on port " + port + "...");

        try {
            server = new Server(BUFFER_SIZE, BUFFER_SIZE);
            registerPackets(server.getKryo());

            server.addListener(new Listener() {
                @Override
                public void connected(Connection connection) {
                    String clientAddr = connection.getRemoteAddressTCP() != null ? 
                        connection.getRemoteAddressTCP().toString() : "unknown";
                    Gdx.app.log("Network", "Client connected from: " + clientAddr + " (ID: " + connection.getID() + ")");
                }

                @Override
                public void disconnected(Connection connection) {
                    handleClientDisconnected(connection);
                }

                @Override
                public void received(Connection connection, Object object) {
                    handleServerReceived(connection, object);
                }
            });

            // Bind to all network interfaces (0.0.0.0) - important for LAN!
            server.bind(port, port); // TCP and UDP on same port
            server.start();

            mode = Mode.SERVER;
            connected = true;
            localPlayerId = 0; // Host is always player 0
            statusMessage = "Hosting on port " + port;

            Gdx.app.log("Network", "Server started successfully!");
            Gdx.app.log("Network", "TCP Port: " + port + ", UDP Port: " + port);
            Gdx.app.log("Network", "Waiting for connections...");
            return true;

        } catch (IOException e) {
            Gdx.app.error("Network", "Failed to start server: " + e.getMessage());
            Gdx.app.error("Network", "Make sure port " + port + " is not already in use");
            statusMessage = "Failed to host: " + e.getMessage();
            if (server != null) {
                server.stop();
                server = null;
            }
            return false;
        }
    }

    /**
     * Join a game at the specified address and port.
     */
    public boolean joinGame(String host, int port, String playerName) {
        if (mode != Mode.NONE) {
            Gdx.app.error("Network", "Already in a game!");
            return false;
        }

        // Clean up the host address (trim whitespace)
        final String cleanHost = host.trim();
        this.localPlayerName = playerName;

        Gdx.app.log("Network", "Attempting to connect to " + cleanHost + ":" + port);

        try {
            client = new Client(BUFFER_SIZE, BUFFER_SIZE);
            registerPackets(client.getKryo());

            client.addListener(new Listener() {
                @Override
                public void connected(Connection connection) {
                    Gdx.app.log("Network", "TCP connection established, sending join request...");
                    // Send join request
                    client.sendTCP(new NetworkPackets.JoinRequest(localPlayerName));
                }

                @Override
                public void disconnected(Connection connection) {
                    Gdx.app.log("Network", "Disconnected from server");
                    handleDisconnected();
                }

                @Override
                public void received(Connection connection, Object object) {
                    handleClientReceived(object);
                }
            });

            client.start();
            
            // Use a separate thread for connection to avoid blocking the main thread
            final int finalPort = port;
            new Thread(() -> {
                try {
                    Gdx.app.log("Network", "Connecting to " + cleanHost + ":" + finalPort + " (TCP) and " + finalPort + " (UDP)...");
                    client.connect(5000, cleanHost, finalPort, finalPort); // 5 second timeout
                    Gdx.app.log("Network", "Connection successful!");
                } catch (IOException e) {
                    Gdx.app.error("Network", "Connection failed: " + e.getMessage());
                    Gdx.app.postRunnable(() -> {
                        statusMessage = "Unable to connect: " + e.getMessage();
                        mode = Mode.NONE;
                        for (NetworkListener listener : listeners) {
                            listener.onConnectionFailed("Unable to connect to " + cleanHost + ":" + finalPort + " - " + e.getMessage());
                        }
                        if (client != null) {
                            client.stop();
                            client = null;
                        }
                    });
                }
            }, "NetworkConnect").start();

            mode = Mode.CLIENT;
            statusMessage = "Connecting to " + cleanHost + ":" + port + "...";

            return true;

        } catch (Exception e) {
            Gdx.app.error("Network", "Failed to initialize client: " + e.getMessage());
            statusMessage = "Failed to connect: " + e.getMessage();
            for (NetworkListener listener : listeners) {
                listener.onConnectionFailed(e.getMessage());
            }
            return false;
        }
    }

    /**
     * Handle incoming packets on the server.
     */
    private void handleServerReceived(Connection connection, Object object) {
        if (object instanceof NetworkPackets.JoinRequest) {
            NetworkPackets.JoinRequest request = (NetworkPackets.JoinRequest) object;
            handleJoinRequest(connection, request);
        }
        else if (object instanceof NetworkPackets.PlayerPosition) {
            NetworkPackets.PlayerPosition pos = (NetworkPackets.PlayerPosition) object;
            // Update and relay to other clients
            Integer playerId = connectionToPlayerId.get(connection);
            if (playerId != null) {
                pos.playerId = playerId;
                updateRemotePlayer(pos);
                // Relay to all other clients
                for (Connection c : server.getConnections()) {
                    if (c != connection) {
                        c.sendUDP(pos);
                    }
                }
            }
        }
        else if (object instanceof NetworkPackets.BlockPlace) {
            NetworkPackets.BlockPlace block = (NetworkPackets.BlockPlace) object;
            Integer playerId = connectionToPlayerId.get(connection);
            if (playerId != null) {
                block.playerId = playerId;
                // Notify local listeners
                for (NetworkListener listener : listeners) {
                    listener.onBlockPlaced(playerId, block.x, block.y, block.z, block.blockType);
                }
                // Relay to all clients (including sender for confirmation)
                server.sendToAllTCP(block);
            }
        }
        else if (object instanceof NetworkPackets.BlockBreak) {
            NetworkPackets.BlockBreak block = (NetworkPackets.BlockBreak) object;
            Integer playerId = connectionToPlayerId.get(connection);
            if (playerId != null) {
                block.playerId = playerId;
                // Notify local listeners
                for (NetworkListener listener : listeners) {
                    listener.onBlockBroken(playerId, block.x, block.y, block.z);
                }
                // Relay to all clients
                server.sendToAllTCP(block);
            }
        }
        else if (object instanceof NetworkPackets.ChatMessage) {
            NetworkPackets.ChatMessage chat = (NetworkPackets.ChatMessage) object;
            Integer playerId = connectionToPlayerId.get(connection);
            if (playerId != null) {
                chat.playerId = playerId;
                // Notify local listeners
                for (NetworkListener listener : listeners) {
                    listener.onChatMessage(playerId, chat.message);
                }
                // Relay to all clients
                server.sendToAllTCP(chat);
            }
        }
        else if (object instanceof NetworkPackets.TimeOfDaySync) {
            // Clients should never send time updates; ignore.
        }
    }

    /**
     * Handle a join request on the server.
     */
    private void handleJoinRequest(Connection connection, NetworkPackets.JoinRequest request) {
        int newPlayerId = nextPlayerId++;
        connectionToPlayerId.put(connection, newPlayerId);

        // Send acceptance with world seed
        NetworkPackets.JoinResponse response = new NetworkPackets.JoinResponse(
            newPlayerId, worldSeed, true, "Welcome to the server!"
        );
        connection.sendTCP(response);

        // Send info about all existing players to the new player
        // First, send info about the host
        NetworkPackets.PlayerInfo hostInfo = new NetworkPackets.PlayerInfo(
            0, localPlayerName, lastSentPosition.x, lastSentPosition.y, lastSentPosition.z, lastSentYaw
        );
        connection.sendTCP(hostInfo);

        connection.sendTCP(new NetworkPackets.TimeOfDaySync(authoritativeTimeOfDay));

        // Then send info about other connected players
        for (RemotePlayerData player : remotePlayers.values()) {
            NetworkPackets.PlayerInfo info = new NetworkPackets.PlayerInfo(
                player.playerId, player.playerName, player.x, player.y, player.z, player.yaw
            );
            connection.sendTCP(info);
        }

        // Add the new player to our tracking
        RemotePlayerData newPlayer = new RemotePlayerData(newPlayerId, request.playerName);
        remotePlayers.put(newPlayerId, newPlayer);

        // Notify all existing clients about the new player
        NetworkPackets.PlayerJoined joined = new NetworkPackets.PlayerJoined(
            newPlayerId, request.playerName, 0, 0, 0, 0
        );
        server.sendToAllExceptTCP(connection.getID(), joined);

        // Notify local listeners
        for (NetworkListener listener : listeners) {
            listener.onPlayerJoined(newPlayerId, request.playerName);
        }

        Gdx.app.log("Network", "Player " + request.playerName + " joined with ID " + newPlayerId);
    }

    /**
     * Handle a client disconnection on the server.
     */
    private void handleClientDisconnected(Connection connection) {
        Integer playerId = connectionToPlayerId.remove(connection);
        if (playerId != null) {
            remotePlayers.remove(playerId);

            // Notify all remaining clients
            server.sendToAllTCP(new NetworkPackets.PlayerLeft(playerId));

            // Notify local listeners
            for (NetworkListener listener : listeners) {
                listener.onPlayerLeft(playerId);
            }

            Gdx.app.log("Network", "Player " + playerId + " disconnected");
        }
    }

    /**
     * Handle incoming packets on the client.
     */
    private void handleClientReceived(Object object) {
        if (object instanceof NetworkPackets.JoinResponse) {
            NetworkPackets.JoinResponse response = (NetworkPackets.JoinResponse) object;
            if (response.accepted) {
                localPlayerId = response.playerId;
                worldSeed = response.worldSeed;
                connected = true;
                statusMessage = "Connected as Player " + localPlayerId;

                Gdx.app.log("Network", "Joined server with ID " + localPlayerId + ", seed: " + worldSeed);

                for (NetworkListener listener : listeners) {
                    listener.onConnected(localPlayerId, worldSeed);
                }
            } else {
                statusMessage = "Join rejected: " + response.message;
                for (NetworkListener listener : listeners) {
                    listener.onConnectionFailed(response.message);
                }
            }
        }
        else if (object instanceof NetworkPackets.PlayerInfo) {
            NetworkPackets.PlayerInfo info = (NetworkPackets.PlayerInfo) object;
            if (info.playerId != localPlayerId) {
                RemotePlayerData player = new RemotePlayerData(info.playerId, info.playerName);
                player.x = player.targetX = info.x;
                player.y = player.targetY = info.y;
                player.z = player.targetZ = info.z;
                player.yaw = player.targetYaw = info.yaw;
                remotePlayers.put(info.playerId, player);

                for (NetworkListener listener : listeners) {
                    listener.onPlayerJoined(info.playerId, info.playerName);
                }
            }
        }
        else if (object instanceof NetworkPackets.PlayerJoined) {
            NetworkPackets.PlayerJoined joined = (NetworkPackets.PlayerJoined) object;
            if (joined.playerId != localPlayerId) {
                RemotePlayerData player = new RemotePlayerData(joined.playerId, joined.playerName);
                player.x = player.targetX = joined.x;
                player.y = player.targetY = joined.y;
                player.z = player.targetZ = joined.z;
                player.yaw = player.targetYaw = joined.yaw;
                remotePlayers.put(joined.playerId, player);

                for (NetworkListener listener : listeners) {
                    listener.onPlayerJoined(joined.playerId, joined.playerName);
                }
            }
        }
        else if (object instanceof NetworkPackets.PlayerLeft) {
            NetworkPackets.PlayerLeft left = (NetworkPackets.PlayerLeft) object;
            remotePlayers.remove(left.playerId);

            for (NetworkListener listener : listeners) {
                listener.onPlayerLeft(left.playerId);
            }
        }
        else if (object instanceof NetworkPackets.PlayerPosition) {
            NetworkPackets.PlayerPosition pos = (NetworkPackets.PlayerPosition) object;
            updateRemotePlayer(pos);
        }
        else if (object instanceof NetworkPackets.BlockPlace) {
            NetworkPackets.BlockPlace block = (NetworkPackets.BlockPlace) object;
            // Only process if not from ourselves
            if (block.playerId != localPlayerId) {
                for (NetworkListener listener : listeners) {
                    listener.onBlockPlaced(block.playerId, block.x, block.y, block.z, block.blockType);
                }
            }
        }
        else if (object instanceof NetworkPackets.BlockBreak) {
            NetworkPackets.BlockBreak block = (NetworkPackets.BlockBreak) object;
            if (block.playerId != localPlayerId) {
                for (NetworkListener listener : listeners) {
                    listener.onBlockBroken(block.playerId, block.x, block.y, block.z);
                }
            }
        }
        else if (object instanceof NetworkPackets.ChatMessage) {
            NetworkPackets.ChatMessage chat = (NetworkPackets.ChatMessage) object;
            for (NetworkListener listener : listeners) {
                listener.onChatMessage(chat.playerId, chat.message);
            }
        }
        else if (object instanceof NetworkPackets.ServerShutdown) {
            NetworkPackets.ServerShutdown shutdown = (NetworkPackets.ServerShutdown) object;
            handleDisconnected();
            for (NetworkListener listener : listeners) {
                listener.onDisconnected(shutdown.reason);
            }
        }
        else if (object instanceof NetworkPackets.TimeOfDaySync) {
            NetworkPackets.TimeOfDaySync sync = (NetworkPackets.TimeOfDaySync) object;
            for (NetworkListener listener : listeners) {
                listener.onTimeOfDay(sync.timeOfDay);
            }
        }
        // Entity packets
        else if (object instanceof NetworkPackets.EntitySpawn) {
            NetworkPackets.EntitySpawn spawn = (NetworkPackets.EntitySpawn) object;
            for (NetworkListener listener : listeners) {
                listener.onEntitySpawn(spawn.entityId, spawn.entityType, spawn.x, spawn.y, spawn.z, spawn.yaw);
            }
        }
        else if (object instanceof NetworkPackets.EntityDespawn) {
            NetworkPackets.EntityDespawn despawn = (NetworkPackets.EntityDespawn) object;
            for (NetworkListener listener : listeners) {
                listener.onEntityDespawn(despawn.entityId);
            }
        }
        else if (object instanceof NetworkPackets.EntityPosition) {
            NetworkPackets.EntityPosition pos = (NetworkPackets.EntityPosition) object;
            for (NetworkListener listener : listeners) {
                listener.onEntityPosition(pos.entityId, pos.x, pos.y, pos.z, pos.yaw,
                                          pos.velocityX, pos.velocityY, pos.velocityZ, pos.onGround);
            }
        }
        else if (object instanceof NetworkPackets.EntityPositionBatch) {
            NetworkPackets.EntityPositionBatch batch = (NetworkPackets.EntityPositionBatch) object;
            for (int i = 0; i < batch.entityIds.length; i++) {
                int idx = i * 4;
                for (NetworkListener listener : listeners) {
                    listener.onEntityPosition(batch.entityIds[i], 
                                              batch.positions[idx], batch.positions[idx + 1], 
                                              batch.positions[idx + 2], batch.positions[idx + 3],
                                              0, 0, 0, true);
                }
            }
        }
    }

    /**
     * Handle disconnection from server (client side).
     */
    private void handleDisconnected() {
        connected = false;
        statusMessage = "Disconnected from server";
        remotePlayers.clear();

        for (NetworkListener listener : listeners) {
            listener.onDisconnected("Connection lost");
        }
    }

    /**
     * Update a remote player's position.
     */
    private void updateRemotePlayer(NetworkPackets.PlayerPosition pos) {
        RemotePlayerData player = remotePlayers.get(pos.playerId);
        if (player != null) {
            player.setPosition(pos.x, pos.y, pos.z, pos.yaw, pos.pitch);
        }
    }

    /**
     * Called every frame to update network state and interpolate remote players.
     */
    public void update(float delta, Vector3 localPosition, float yaw, float pitch) {
        if (!connected) return;

        // Interpolate remote player positions
        for (RemotePlayerData player : remotePlayers.values()) {
            player.interpolate(delta);
        }

        // Send position updates at fixed rate
        positionUpdateTimer += delta;
        if (positionUpdateTimer >= POSITION_UPDATE_INTERVAL) {
            positionUpdateTimer = 0f;

            // Only send if position changed significantly
            float dx = localPosition.x - lastSentPosition.x;
            float dy = localPosition.y - lastSentPosition.y;
            float dz = localPosition.z - lastSentPosition.z;
            float distSq = dx * dx + dy * dy + dz * dz;
            float yawDiff = Math.abs(yaw - lastSentYaw);
            float pitchDiff = Math.abs(pitch - lastSentPitch);

            if (distSq > 0.01f || yawDiff > 1f || pitchDiff > 1f) {
                sendPosition(localPosition.x, localPosition.y, localPosition.z, yaw, pitch);
                lastSentPosition.set(localPosition);
                lastSentYaw = yaw;
                lastSentPitch = pitch;
            }
        }
    }

    /**
     * Send local player position to the network.
     */
    public void sendPosition(float x, float y, float z, float yaw, float pitch) {
        if (!connected) return;

        NetworkPackets.PlayerPosition pos = new NetworkPackets.PlayerPosition(
            localPlayerId, x, y, z, yaw, pitch
        );

        if (mode == Mode.SERVER) {
            // Server broadcasts to all clients
            server.sendToAllUDP(pos);
        } else if (mode == Mode.CLIENT) {
            // Client sends to server
            client.sendUDP(pos);
        }
    }

    /**
     * Send a block placement event.
     */
    public void sendBlockPlace(int x, int y, int z, int blockType) {
        if (!connected) return;

        NetworkPackets.BlockPlace block = new NetworkPackets.BlockPlace(localPlayerId, x, y, z, blockType);

        if (mode == Mode.SERVER) {
            // Server notifies all clients and local listeners
            server.sendToAllTCP(block);
            for (NetworkListener listener : listeners) {
                listener.onBlockPlaced(localPlayerId, x, y, z, blockType);
            }
        } else if (mode == Mode.CLIENT) {
            // Client sends to server (server will relay)
            client.sendTCP(block);
        }
    }

    /**
     * Send a block break event.
     */
    public void sendBlockBreak(int x, int y, int z) {
        if (!connected) return;

        NetworkPackets.BlockBreak block = new NetworkPackets.BlockBreak(localPlayerId, x, y, z);

        if (mode == Mode.SERVER) {
            server.sendToAllTCP(block);
            for (NetworkListener listener : listeners) {
                listener.onBlockBroken(localPlayerId, x, y, z);
            }
        } else if (mode == Mode.CLIENT) {
            client.sendTCP(block);
        }
    }

    /**
     * Send a chat message.
     */
    public void sendChatMessage(String message) {
        if (!connected) return;

        NetworkPackets.ChatMessage chat = new NetworkPackets.ChatMessage(localPlayerId, message);

        if (mode == Mode.SERVER) {
            server.sendToAllTCP(chat);
        } else if (mode == Mode.CLIENT) {
            client.sendTCP(chat);
        }
    }
    
    // ==================== ENTITY SYNC METHODS (Host only) ====================
    
    /**
     * Send entity spawn event to all clients (host only).
     */
    public void sendEntitySpawn(int entityId, int entityType, float x, float y, float z, float yaw) {
        if (!connected || mode != Mode.SERVER) return;
        
        NetworkPackets.EntitySpawn spawn = new NetworkPackets.EntitySpawn(entityId, entityType, x, y, z, yaw);
        server.sendToAllTCP(spawn);
    }

    /**
     * Send entity spawn event to a specific player (host only).
     * Used when a new player joins to send existing entities.
     */
    public void sendEntitySpawnToPlayer(int playerId, int entityId, int entityType, float x, float y, float z, float yaw) {
        if (!connected || mode != Mode.SERVER) return;
        
        // Find the connection for this player ID
        Connection targetConnection = null;
        for (Map.Entry<Connection, Integer> entry : connectionToPlayerId.entrySet()) {
            if (entry.getValue() == playerId) {
                targetConnection = entry.getKey();
                break;
            }
        }
        
        if (targetConnection != null) {
            NetworkPackets.EntitySpawn spawn = new NetworkPackets.EntitySpawn(entityId, entityType, x, y, z, yaw);
            targetConnection.sendTCP(spawn);
        }
    }
    
    /**
     * Send entity despawn event to all clients (host only).
     */
    public void sendEntityDespawn(int entityId) {
        if (!connected || mode != Mode.SERVER) return;
        
        NetworkPackets.EntityDespawn despawn = new NetworkPackets.EntityDespawn(entityId);
        server.sendToAllTCP(despawn);
    }
    
    /**
     * Send entity position update to all clients (host only).
     */
    public void sendEntityPosition(int entityId, float x, float y, float z, float yaw,
                                   float vx, float vy, float vz, boolean onGround) {
        if (!connected || mode != Mode.SERVER) return;
        
        NetworkPackets.EntityPosition pos = new NetworkPackets.EntityPosition(
            entityId, x, y, z, yaw, vx, vy, vz, onGround);
        server.sendToAllUDP(pos);
    }
    
    /**
     * Send batch entity position updates to all clients (host only).
     * More efficient for many entities.
     */
    public void sendEntityPositionBatch(int[] entityIds, float[] positions) {
        if (!connected || mode != Mode.SERVER) return;
        
        NetworkPackets.EntityPositionBatch batch = new NetworkPackets.EntityPositionBatch(entityIds, positions);
        server.sendToAllUDP(batch);
    }

    /**
     * Disconnect from the network.
     */
    public void disconnect() {
        if (mode == Mode.SERVER && server != null) {
            // Notify all clients
            server.sendToAllTCP(new NetworkPackets.ServerShutdown("Host closed the game"));
            server.stop();
            server = null;
        } else if (mode == Mode.CLIENT && client != null) {
            client.stop();
            client = null;
        }

        mode = Mode.NONE;
        connected = false;
        localPlayerId = -1;
        remotePlayers.clear();
        connectionToPlayerId.clear();
        statusMessage = "Disconnected";
    }

    /**
     * Clean up resources.
     */
    public void dispose() {
        disconnect();
    }

    // Event listener management
    public void addListener(NetworkListener listener) {
        listeners.add(listener);
    }

    public void removeListener(NetworkListener listener) {
        listeners.remove(listener);
    }

    // Getters
    public Mode getMode() { return mode; }
    public boolean isConnected() { return connected; }
    public boolean isServer() { return mode == Mode.SERVER; }
    public boolean isClient() { return mode == Mode.CLIENT; }
    public int getLocalPlayerId() { return localPlayerId; }
    public String getLocalPlayerName() { return localPlayerName; }
    public long getWorldSeed() { return worldSeed; }
    public String getStatusMessage() { return statusMessage; }
    public Map<Integer, RemotePlayerData> getRemotePlayers() { return remotePlayers; }
    public int getPlayerCount() { return remotePlayers.size() + 1; } // +1 for local player
}
