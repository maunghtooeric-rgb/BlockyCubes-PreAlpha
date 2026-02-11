package com.blocky.cubes.network;

/**
 * Network packet definitions for LAN multiplayer.
 * All packets are simple POJOs for KryoNet serialization.
 */
public class NetworkPackets {

    /**
     * Sent when a player connects to request joining the game.
     */
    public static class JoinRequest {
        public String playerName;

        public JoinRequest() {}

        public JoinRequest(String playerName) {
            this.playerName = playerName;
        }
    }

    /**
     * Server response when a player successfully joins.
     * Contains the assigned player ID and world seed.
     */
    public static class JoinResponse {
        public int playerId;
        public long worldSeed;
        public boolean accepted;
        public String message;

        public JoinResponse() {}

        public JoinResponse(int playerId, long worldSeed, boolean accepted, String message) {
            this.playerId = playerId;
            this.worldSeed = worldSeed;
            this.accepted = accepted;
            this.message = message;
        }
    }

    /**
     * Broadcast when a new player joins the game.
     */
    public static class PlayerJoined {
        public int playerId;
        public String playerName;
        public float x, y, z;
        public float yaw;

        public PlayerJoined() {}

        public PlayerJoined(int playerId, String playerName, float x, float y, float z, float yaw) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }
    }

    /**
     * Broadcast when a player leaves the game.
     */
    public static class PlayerLeft {
        public int playerId;

        public PlayerLeft() {}

        public PlayerLeft(int playerId) {
            this.playerId = playerId;
        }
    }

    /**
     * Position update sent frequently to sync player locations.
     */
    public static class PlayerPosition {
        public int playerId;
        public float x, y, z;
        public float yaw, pitch;

        public PlayerPosition() {}

        public PlayerPosition(int playerId, float x, float y, float z, float yaw, float pitch) {
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    public static class TimeOfDaySync {
        public float timeOfDay;

        public TimeOfDaySync() {}

        public TimeOfDaySync(float timeOfDay) {
            this.timeOfDay = timeOfDay;
        }
    }

    /**
     * Sent when a player places a block.
     */
    public static class BlockPlace {
        public int playerId;
        public int x, y, z;
        public int blockType;

        public BlockPlace() {}

        public BlockPlace(int playerId, int x, int y, int z, int blockType) {
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockType = blockType;
        }
    }

    /**
     * Sent when a player breaks a block.
     */
    public static class BlockBreak {
        public int playerId;
        public int x, y, z;

        public BlockBreak() {}

        public BlockBreak(int playerId, int x, int y, int z) {
            this.playerId = playerId;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    /**
     * Chat message between players.
     */
    public static class ChatMessage {
        public int playerId;
        public String message;

        public ChatMessage() {}

        public ChatMessage(int playerId, String message) {
            this.playerId = playerId;
            this.message = message;
        }
    }

    /**
     * Ping packet for latency measurement.
     */
    public static class Ping {
        public long timestamp;

        public Ping() {}

        public Ping(long timestamp) {
            this.timestamp = timestamp;
        }
    }

    /**
     * Pong response for latency measurement.
     */
    public static class Pong {
        public long timestamp;

        public Pong() {}

        public Pong(long timestamp) {
            this.timestamp = timestamp;
        }
    }

    /**
     * Request to get all current players (sent when joining).
     */
    public static class PlayerListRequest {
        public PlayerListRequest() {}
    }

    /**
     * Response containing info about an existing player.
     */
    public static class PlayerInfo {
        public int playerId;
        public String playerName;
        public float x, y, z;
        public float yaw;

        public PlayerInfo() {}

        public PlayerInfo(int playerId, String playerName, float x, float y, float z, float yaw) {
            this.playerId = playerId;
            this.playerName = playerName;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }
    }

    /**
     * Server is shutting down notification.
     */
    public static class ServerShutdown {
        public String reason;

        public ServerShutdown() {}

        public ServerShutdown(String reason) {
            this.reason = reason;
        }
    }
    
    // ==================== ENTITY PACKETS ====================
    
    /**
     * Entity types for network sync.
     */
    public static final int ENTITY_PIG = 1;
    public static final int ENTITY_ZOMBIE = 2;
    
    /**
     * Sent by host when an entity spawns.
     */
    public static class EntitySpawn {
        public int entityId;
        public int entityType; // ENTITY_PIG, ENTITY_ZOMBIE, etc.
        public float x, y, z;
        public float yaw;
        
        public EntitySpawn() {}
        
        public EntitySpawn(int entityId, int entityType, float x, float y, float z, float yaw) {
            this.entityId = entityId;
            this.entityType = entityType;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
        }
    }
    
    /**
     * Sent by host when an entity despawns/dies.
     */
    public static class EntityDespawn {
        public int entityId;
        
        public EntityDespawn() {}
        
        public EntityDespawn(int entityId) {
            this.entityId = entityId;
        }
    }
    
    /**
     * Position/state update for entities (sent frequently by host).
     */
    public static class EntityPosition {
        public int entityId;
        public float x, y, z;
        public float yaw;
        public float velocityX, velocityY, velocityZ;
        public boolean onGround;
        
        public EntityPosition() {}
        
        public EntityPosition(int entityId, float x, float y, float z, float yaw, 
                              float vx, float vy, float vz, boolean onGround) {
            this.entityId = entityId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.velocityX = vx;
            this.velocityY = vy;
            this.velocityZ = vz;
            this.onGround = onGround;
        }
    }
    
    /**
     * Batch entity position update (more efficient for many entities).
     */
    public static class EntityPositionBatch {
        public int[] entityIds;
        public float[] positions; // x, y, z, yaw for each entity (4 floats per entity)
        
        public EntityPositionBatch() {}
        
        public EntityPositionBatch(int[] entityIds, float[] positions) {
            this.entityIds = entityIds;
            this.positions = positions;
        }
    }
    
    // ==================== SERVER BROWSER / LAN DISCOVERY PACKETS ====================
    
    /**
     * UDP broadcast to discover LAN servers.
     */
    public static class ServerDiscoveryRequest {
        public String clientVersion;
        
        public ServerDiscoveryRequest() {}
        
        public ServerDiscoveryRequest(String clientVersion) {
            this.clientVersion = clientVersion;
        }
    }
    
    /**
     * Response from a server to a discovery request.
     */
    public static class ServerDiscoveryResponse {
        public String serverName;
        public int port;
        public int playerCount;
        public int maxPlayers;
        public String hostName;
        public long worldSeed;
        public String version;
        
        public ServerDiscoveryResponse() {}
        
        public ServerDiscoveryResponse(String serverName, int port, int playerCount, int maxPlayers,
                                       String hostName, long worldSeed, String version) {
            this.serverName = serverName;
            this.port = port;
            this.playerCount = playerCount;
            this.maxPlayers = maxPlayers;
            this.hostName = hostName;
            this.worldSeed = worldSeed;
            this.version = version;
        }
    }
    
    /**
     * Info about a discovered server (for UI display).
     */
    public static class ServerInfo {
        public String serverName;
        public String hostAddress;
        public int port;
        public int playerCount;
        public int maxPlayers;
        public String hostName;
        public int ping; // in milliseconds
        public long lastSeen;
        
        public ServerInfo() {}
        
        public ServerInfo(String serverName, String hostAddress, int port, int playerCount, 
                         int maxPlayers, String hostName) {
            this.serverName = serverName;
            this.hostAddress = hostAddress;
            this.port = port;
            this.playerCount = playerCount;
            this.maxPlayers = maxPlayers;
            this.hostName = hostName;
            this.lastSeen = System.currentTimeMillis();
        }
        
        public String getDisplayString() {
            return serverName + " [" + playerCount + "/" + maxPlayers + "] - " + hostAddress + ":" + port;
        }
    }
}
