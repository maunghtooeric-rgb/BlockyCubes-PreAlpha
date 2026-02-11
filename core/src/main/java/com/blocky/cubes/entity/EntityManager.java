package com.blocky.cubes.entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.blocky.cubes.network.NetworkManager;
import com.blocky.cubes.network.NetworkPackets;
import com.blocky.cubes.world.ChunkManager;

/**
 * Manages all entities in the world.
 * Handles spawning, updating, and rendering.
 * Supports network syncing for multiplayer.
 */
public class EntityManager {
    private final Array<Entity> entities = new Array<>();
    private final Array<Entity> toRemove = new Array<>();
    private ChunkManager world;
    private final float blockSize;
    private final Random random = new Random();
    
    // Network syncing
    private NetworkManager networkManager;
    private boolean isNetworkHost = false;  // True if we're the host and should simulate + broadcast
    private boolean isNetworkClient = false; // True if we're a client and should only receive updates
    private int nextEntityId = 1;
    private final Map<Integer, Entity> entityById = new HashMap<>();
    private float entitySyncTimer = 0f;
    private static final float ENTITY_SYNC_INTERVAL = 0.1f; // Send updates 10 times per second
    
    // Track which chunks have spawned entities
    private final Set<Long> spawnedChunks = new HashSet<>();
    
    // Spawn settings - Pigs
    private int minPigsPerChunk = 1;
    private int maxPigsPerChunk = 10;
    
    // Spawn settings - Zombies
    private int minZombiesPerChunk = 0;
    private int maxZombiesPerChunk = 2;
    private float zombieSpawnChance = 0.3f; // 30% chance per chunk
    
    // Spawn settings - Archers
    private int minArchersPerChunk = 0;
    private int maxArchersPerChunk = 2;
    private float archerSpawnChance = 0.2f; // 20% chance per chunk
    
    private int maxTotalEntities = 200;
    
    // Chunk tracking
    private int lastCenterChunkX = Integer.MIN_VALUE;
    private int lastCenterChunkZ = Integer.MIN_VALUE;
    private int renderDistance = 2;
    private int chunkSizeX;
    private int chunkSizeZ;
    
    // Player damage callback
    private ZombieEntity.PlayerDamageCallback damageCallback;
    
    // Arrow rendering models (reusable)
    private com.badlogic.gdx.graphics.g3d.Model arrowModel1;
    private com.badlogic.gdx.graphics.g3d.Model arrowModel2;
    private boolean arrowModelsInitialized = false;
    
    // Time of day (for night spawning)
    private float currentTimeOfDay = 0.25f;
    private float globalSkyLight = 1f; // Sky light multiplier (0-1)
    
    public EntityManager(ChunkManager world, float blockSize, int chunkSizeX, int chunkSizeZ, int renderDistance) {
        this.world = world;
        this.blockSize = blockSize;
        this.chunkSizeX = chunkSizeX;
        this.chunkSizeZ = chunkSizeZ;
        this.renderDistance = renderDistance;
    }
    
    /**
     * Set the callback for when zombies damage the player.
     */
    public void setPlayerDamageCallback(ZombieEntity.PlayerDamageCallback callback) {
        this.damageCallback = callback;
    }
    
    /**
     * Update all entities and handle spawning based on player position.
     * @param delta Time since last frame
     * @param playerPos Player position
     * @param timeOfDay Current time of day (0-1, where 0.25 is noon, 0.75 is midnight)
     */
    public void update(float delta, Vector3 playerPos, float timeOfDay) {
        this.currentTimeOfDay = timeOfDay;
        
        // Calculate global sky light from time of day (same logic as day/night cycle)
        // 0.25 = noon (brightest), 0.75 = midnight (darkest)
        float dayFactor;
        if (timeOfDay < 0.25f) {
            // Dawn: 0.0 -> 0.25 (getting brighter)
            dayFactor = timeOfDay / 0.25f;
        } else if (timeOfDay < 0.5f) {
            // Morning to afternoon: 0.25 -> 0.5 (bright)
            dayFactor = 1f;
        } else if (timeOfDay < 0.75f) {
            // Dusk: 0.5 -> 0.75 (getting darker)
            dayFactor = 1f - ((timeOfDay - 0.5f) / 0.25f);
        } else {
            // Night: 0.75 -> 1.0 (dark)
            dayFactor = 0f;
        }
        this.globalSkyLight = 0.15f + 0.85f * dayFactor; // Min 15% light at night
        
        // If we're a network CLIENT, skip spawning - we receive entities from host
        if (!isNetworkClient) {
            // Check if we need to spawn entities in new chunks
            int centerChunkX = (int) Math.floor(playerPos.x / blockSize / chunkSizeX);
            int centerChunkZ = (int) Math.floor(playerPos.z / blockSize / chunkSizeZ);
            
            if (centerChunkX != lastCenterChunkX || centerChunkZ != lastCenterChunkZ) {
                // Player moved to a new chunk area, check for spawning
                checkSpawns(centerChunkX, centerChunkZ);
                lastCenterChunkX = centerChunkX;
                lastCenterChunkZ = centerChunkZ;
            }
        }
        
        // Update all entities
        for (Entity entity : entities) {
            // Only update entities in visible chunks
            if (isEntityInVisibleChunk(entity)) {
                // Pass global sky light for entity lighting
                entity.setGlobalSkyLight(globalSkyLight);

                // If we're a CLIENT, only interpolate positions (no AI/physics)
                if (isNetworkClient) {
                    entity.interpolateNetwork(delta);
                } else {
                    // Dead entities should still be updated for death animation
                    entity.update(delta, playerPos);
                }
            }

            // Mark for removal if too far from player (only host manages this)
            // Don't remove dead entities - they should stay visible as corpses until cleanup timer expires
            if (!isNetworkClient) {
                if (!entity.isDead()) {
                    // Despawn if too far (beyond render distance + buffer)
                    float dx = entity.getPosition().x - playerPos.x;
                    float dz = entity.getPosition().z - playerPos.z;
                    float distSq = dx * dx + dz * dz;
                    float maxDist = (renderDistance + 2) * chunkSizeX * blockSize;
                    if (distSq > maxDist * maxDist) {
                        toRemove.add(entity);
                    }
                } else {
                    // Check if dead entity should be cleaned up after 5 seconds
                    if (entity.shouldRemoveDeadEntity()) {
                        toRemove.add(entity);
                    }
                }
            }
        }
        
        // Remove dead/despawned entities and notify network
        for (Entity entity : toRemove) {
            int entityId = entity.getNetworkId();
            if (isNetworkHost && entityId > 0 && networkManager != null) {
                networkManager.sendEntityDespawn(entityId);
            }
            entityById.remove(entityId);
            entity.dispose();
            entities.removeValue(entity, true);
        }
        toRemove.clear();
        
        // If we're the HOST, send entity position updates periodically
        if (isNetworkHost && networkManager != null) {
            entitySyncTimer += delta;
            if (entitySyncTimer >= ENTITY_SYNC_INTERVAL) {
                entitySyncTimer = 0f;
                sendEntityPositionUpdates();
            }
        }
    }
    
    /**
     * Send position updates for all entities to clients (host only).
     */
    private void sendEntityPositionUpdates() {
        if (!isNetworkHost || networkManager == null) return;
        
        for (Entity entity : entities) {
            int entityId = entity.getNetworkId();
            if (entityId > 0 && isEntityInVisibleChunk(entity)) {
                Vector3 pos = entity.getPosition();
                Vector3 vel = entity.getVelocity();
                networkManager.sendEntityPosition(entityId, pos.x, pos.y, pos.z, 
                    entity.getYaw(), vel.x, vel.y, vel.z, entity.isOnGround());
            }
        }
    }
    
    /**
     * Check if an entity is within a visible (loaded) chunk.
     */
    private boolean isEntityInVisibleChunk(Entity entity) {
        Vector3 pos = entity.getPosition();
        int entityChunkX = (int) Math.floor(pos.x / blockSize / chunkSizeX);
        int entityChunkZ = (int) Math.floor(pos.z / blockSize / chunkSizeZ);
        
        // Check if within render distance of current center chunk
        return Math.abs(entityChunkX - lastCenterChunkX) <= renderDistance &&
               Math.abs(entityChunkZ - lastCenterChunkZ) <= renderDistance;
    }
    
    /**
     * Check chunks around player and spawn entities in new chunks.
     */
    private void checkSpawns(int centerCX, int centerCZ) {
        // Spawn in new chunks
        for (int cx = centerCX - renderDistance; cx <= centerCX + renderDistance; cx++) {
            for (int cz = centerCZ - renderDistance; cz <= centerCZ + renderDistance; cz++) {
                long chunkKey = packChunkKey(cx, cz);
                if (!spawnedChunks.contains(chunkKey)) {
                    spawnedChunks.add(chunkKey);
                    trySpawnInChunk(cx, cz);
                }
            }
        }
        
        // Clean up old spawn tracking for distant chunks (prevent memory leak)
        cleanupDistantSpawnTracking(centerCX, centerCZ);
    }
    
    /**
     * Remove spawn tracking for chunks that are far away to prevent memory leak.
     */
    private void cleanupDistantSpawnTracking(int centerCX, int centerCZ) {
        int cleanupDistance = renderDistance + 5; // Keep slightly more than render distance
        spawnedChunks.removeIf(key -> {
            int cx = (int) (key >> 32);
            int cz = (int) (key & 0xffffffffL);
            return Math.abs(cx - centerCX) > cleanupDistance || Math.abs(cz - centerCZ) > cleanupDistance;
        });
    }
    
    /**
     * Try to spawn entities in a chunk.
     */
    private void trySpawnInChunk(int cx, int cz) {
        if (entities.size >= maxTotalEntities) return;
        
        // Spawn 1-10 pigs per chunk (day or night)
        int pigsToSpawn = minPigsPerChunk + random.nextInt(maxPigsPerChunk - minPigsPerChunk + 1);
        
        for (int i = 0; i < pigsToSpawn && entities.size < maxTotalEntities; i++) {
            spawnPigInChunk(cx, cz);
        }
        
        // Spawn zombies ONLY at night (with chance)
        if (isNightTime() && random.nextFloat() < zombieSpawnChance) {
            int zombiesToSpawn = minZombiesPerChunk + random.nextInt(maxZombiesPerChunk - minZombiesPerChunk + 1);
            for (int i = 0; i < zombiesToSpawn && entities.size < maxTotalEntities; i++) {
                spawnZombieInChunk(cx, cz);
            }
        }
        
        // Spawn archers ANY time (day or night) with chance
        if (random.nextFloat() < archerSpawnChance) {
            int archersToSpawn = minArchersPerChunk + random.nextInt(maxArchersPerChunk - minArchersPerChunk + 1);
            for (int i = 0; i < archersToSpawn && entities.size < maxTotalEntities; i++) {
                spawnArcherInChunk(cx, cz);
            }
        }
    }
    
    /**
     * Check if it's currently night time.
     * Night is roughly from 0.7 to 1.0 and 0.0 to 0.3 (0.25 is noon, 0.75 is midnight)
     */
    private boolean isNightTime() {
        // Night: 0.65 - 1.0 and 0.0 - 0.10 (roughly 6 PM to 6 AM)
        return currentTimeOfDay >= 0.65f || currentTimeOfDay <= 0.10f;
    }
    
    /**
     * Spawn a pig at a random surface location in the chunk.
     */
    private void spawnPigInChunk(int cx, int cz) {
        // Random position within chunk
        float localX = random.nextFloat() * chunkSizeX;
        float localZ = random.nextFloat() * chunkSizeZ;
        
        float worldX = (cx * chunkSizeX + localX) * blockSize;
        float worldZ = (cz * chunkSizeZ + localZ) * blockSize;
        
        // Find surface Y
        float surfaceY = findSurfaceY(worldX, worldZ);
        if (surfaceY < 0) return; // No valid surface
        
        // Create pig with network ID
        PigEntity pig = new PigEntity(world, blockSize);
        pig.setPosition(worldX, surfaceY, worldZ);
        
        int entityId = nextEntityId++;
        pig.setNetworkId(entityId);
        entityById.put(entityId, pig);
        entities.add(pig);
        
        // Notify network if hosting
        if (isNetworkHost && networkManager != null) {
            networkManager.sendEntitySpawn(entityId, NetworkPackets.ENTITY_PIG, 
                worldX, surfaceY, worldZ, pig.getYaw());
        }
    }
    
    /**
     * Spawn a zombie at a random surface location in the chunk.
     */
    private void spawnZombieInChunk(int cx, int cz) {
        // Random position within chunk
        float localX = random.nextFloat() * chunkSizeX;
        float localZ = random.nextFloat() * chunkSizeZ;
        
        float worldX = (cx * chunkSizeX + localX) * blockSize;
        float worldZ = (cz * chunkSizeZ + localZ) * blockSize;
        
        // Find surface Y
        float surfaceY = findSurfaceY(worldX, worldZ);
        if (surfaceY < 0) return; // No valid surface
        
        // Create zombie with network ID
        ZombieEntity zombie = new ZombieEntity(world, blockSize);
        zombie.setPosition(worldX, surfaceY, worldZ);
        zombie.setDamageCallback(damageCallback);
        
        int entityId = nextEntityId++;
        zombie.setNetworkId(entityId);
        entityById.put(entityId, zombie);
        entities.add(zombie);
        
        // Notify network if hosting
        if (isNetworkHost && networkManager != null) {
            networkManager.sendEntitySpawn(entityId, NetworkPackets.ENTITY_ZOMBIE, 
                worldX, surfaceY, worldZ, zombie.getYaw());
        }
    }
    
    /**
     * Spawn an archer at a random surface location in the chunk.
     */
    private void spawnArcherInChunk(int cx, int cz) {
        // Random position within chunk
        float localX = random.nextFloat() * chunkSizeX;
        float localZ = random.nextFloat() * chunkSizeZ;
        
        float worldX = (cx * chunkSizeX + localX) * blockSize;
        float worldZ = (cz * chunkSizeZ + localZ) * blockSize;
        
        // Find surface Y
        float surfaceY = findSurfaceY(worldX, worldZ);
        if (surfaceY < 0) return; // No valid surface
        
        // Create archer with network ID
        ArcherEntity archer = new ArcherEntity(world, worldX, surfaceY, worldZ, blockSize);
        archer.setPlayerDamageCallback(new ArcherEntity.PlayerDamageCallback() {
            @Override
            public void onPlayerDamaged(float damage) {
                if (damageCallback != null) {
                    damageCallback.onPlayerDamaged((int)damage);
                }
            }
        });
        
        int entityId = nextEntityId++;
        archer.setNetworkId(entityId);
        entityById.put(entityId, archer);
        entities.add(archer);
        
        // Notify network if hosting
        if (isNetworkHost && networkManager != null) {
            networkManager.sendEntitySpawn(entityId, NetworkPackets.ENTITY_ZOMBIE, // TODO: Add ENTITY_ARCHER
                worldX, surfaceY, worldZ, archer.getYaw());
        }
    }
    
    /**
     * Find the surface Y position at the given world X/Z.
     */
    private float findSurfaceY(float worldX, float worldZ) {
        int bx = (int) Math.floor(worldX / blockSize);
        int bz = (int) Math.floor(worldZ / blockSize);
        
        // Scan from top down to find surface (max terrain height is 123)
        for (int y = 127; y >= 0; y--) {
            if (world.isSolid(bx, y, bz) && !world.isSolid(bx, y + 1, bz)) {
                // Found surface
                return (y + 1) * blockSize;
            }
        }
        return -1; // No surface found
    }
    
    /**
     * Render entities that are in visible chunks only.
     */
    public void render(ModelBatch batch, Environment environment) {
        int totalEntities = entities.size;
        int renderedEntities = 0;
        int archerEntities = 0;
        int culledEntities = 0;
        
        for (Entity entity : entities) {
            if (entity instanceof ArcherEntity) {
                archerEntities++;
            }
            
            // Only render entities in visible chunks
            boolean inVisibleChunk = isEntityInVisibleChunk(entity);
            if (inVisibleChunk) {
                entity.render(batch, environment);
                renderedEntities++;
                
                // Debug logging for Archer entities
                if (entity instanceof ArcherEntity && com.badlogic.gdx.Gdx.graphics.getFrameId() % 60 == 0) {
                    Vector3 pos = entity.getPosition();
                    Gdx.app.log("EntityManager", String.format("Rendering Archer at: (%.1f, %.1f, %.1f)", 
                        pos.x, pos.y, pos.z));
                }
            } else {
                culledEntities++;
            }
        }
        
        // Debug logging every 60 frames (approximately once per second)
        if (com.badlogic.gdx.Gdx.graphics.getFrameId() % 60 == 0 && (totalEntities > 0 || archerEntities > 0)) {
            Gdx.app.log("EntityManager", String.format("Entities: %d total, %d rendered, %d culled, %d archers", 
                totalEntities, renderedEntities, culledEntities, archerEntities));
        }
    }
    
    /**
     * Initialize arrow rendering models (call once during setup).
     */
    private void initializeArrowModels() {
        if (arrowModelsInitialized) return;
        
        com.badlogic.gdx.graphics.g3d.utils.ModelBuilder builder = new com.badlogic.gdx.graphics.g3d.utils.ModelBuilder();
        com.badlogic.gdx.graphics.g3d.Material arrowMaterial = new com.badlogic.gdx.graphics.g3d.Material(
            com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute.createDiffuse(com.badlogic.gdx.graphics.Color.RED)
        );
        
        // Create X shape using two thin boxes
        arrowModel1 = builder.createBox(
            blockSize * 0.1f, blockSize * 0.8f, blockSize * 0.1f,
            arrowMaterial,
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Position | 
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Normal
        );
        
        arrowModel2 = builder.createBox(
            blockSize * 0.8f, blockSize * 0.1f, blockSize * 0.1f,
            arrowMaterial,
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Position | 
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Normal
        );
        
        arrowModelsInitialized = true;
    }
    
    /**
     * Render arrows from archer entities.
     */
    public void renderArrows(com.badlogic.gdx.graphics.g3d.ModelBatch batch, com.badlogic.gdx.graphics.g3d.Environment environment) {
        // Initialize arrow models if needed
        if (!arrowModelsInitialized) {
            initializeArrowModels();
        }
        
        for (Entity entity : entities) {
            if (entity instanceof ArcherEntity && isEntityInVisibleChunk(entity)) {
                ArcherEntity archer = (ArcherEntity) entity;
                renderArcherArrows(batch, environment, archer);
            }
        }
    }
    
    /**
     * Render arrows for a specific archer.
     */
    private void renderArcherArrows(com.badlogic.gdx.graphics.g3d.ModelBatch batch, com.badlogic.gdx.graphics.g3d.Environment environment, ArcherEntity archer) {
        java.util.List<Vector3> arrowPositions = archer.getArrowPositions();
        
        for (Vector3 pos : arrowPositions) {
            // Create reusable ModelInstances
            com.badlogic.gdx.graphics.g3d.ModelInstance instance1 = new com.badlogic.gdx.graphics.g3d.ModelInstance(arrowModel1);
            instance1.transform.setToTranslation(pos);
            instance1.transform.rotate(0, 1, 0, 45);
            
            com.badlogic.gdx.graphics.g3d.ModelInstance instance2 = new com.badlogic.gdx.graphics.g3d.ModelInstance(arrowModel2);
            instance2.transform.setToTranslation(pos);
            instance2.transform.rotate(0, 1, 0, 45);
            
            batch.render(instance1, environment);
            batch.render(instance2, environment);
        }
    }
    
    /**
     * Get the number of visible entities (in loaded chunks).
     */
    public int getVisibleEntityCount() {
        int count = 0;
        for (Entity entity : entities) {
            if (isEntityInVisibleChunk(entity)) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * Spawn a pig at a specific position (for testing).
     */
    public PigEntity spawnPig(float x, float y, float z) {
        PigEntity pig = new PigEntity(world, blockSize);
        pig.setPosition(x, y, z);
        entities.add(pig);
        return pig;
    }
    
    /**
     * Spawn a zombie at a specific position (for testing).
     */
    public ZombieEntity spawnZombie(float x, float y, float z) {
        ZombieEntity zombie = new ZombieEntity(world, blockSize);
        zombie.setPosition(x, y, z);
        zombie.setDamageCallback(damageCallback);
        entities.add(zombie);
        return zombie;
    }
    
    /**
     * Get the number of active entities.
     */
    public int getEntityCount() {
        return entities.size;
    }
    
    /**
     * Get all entities (for hit detection and other operations).
     * Note: This returns the internal array - be careful not to modify it.
     */
    public Array<Entity> getEntities() {
        return entities;
    }
    
    /**
     * Pack chunk coordinates into a long key.
     */
    private static long packChunkKey(int cx, int cz) {
        return (((long) cx) << 32) ^ (cz & 0xffffffffL);
    }
    
    /**
     * Set a new ChunkManager (used when recreating world for multiplayer).
     */
    public void setChunkManager(ChunkManager newWorld) {
        this.world = newWorld;
        // Clear all entities since they reference the old world
        for (Entity entity : entities) {
            entity.dispose();
        }
        entities.clear();
        entityById.clear();
        spawnedChunks.clear();
        lastCenterChunkX = Integer.MIN_VALUE;
        lastCenterChunkZ = Integer.MIN_VALUE;
    }
    
    // ==================== NETWORK METHODS ====================
    
    /**
     * Set the network manager for entity syncing.
     */
    public void setNetworkManager(NetworkManager manager) {
        this.networkManager = manager;
    }
    
    /**
     * Set network mode.
     * @param isHost True if this is the host (simulates and broadcasts entities)
     * @param isClient True if this is a client (receives entity updates)
     */
    public void setNetworkMode(boolean isHost, boolean isClient) {
        this.isNetworkHost = isHost;
        this.isNetworkClient = isClient;
        
        if (isClient) {
            // Clients don't spawn their own entities
            Gdx.app.log("EntityManager", "Network mode: CLIENT (receiving entities from host)");
        } else if (isHost) {
            Gdx.app.log("EntityManager", "Network mode: HOST (simulating and broadcasting entities)");
        } else {
            Gdx.app.log("EntityManager", "Network mode: SINGLE PLAYER");
        }
    }
    
    /**
     * Reset network mode (for disconnecting).
     */
    public void resetNetworkMode() {
        this.isNetworkHost = false;
        this.isNetworkClient = false;
        this.networkManager = null;
        Gdx.app.log("EntityManager", "Network mode reset to single player");
    }
    
    /**
     * Handle entity spawn from network (client only).
     */
    public void onNetworkEntitySpawn(int entityId, int entityType, float x, float y, float z, float yaw) {
        if (!isNetworkClient) return;
        
        // Check if entity already exists
        if (entityById.containsKey(entityId)) {
            Gdx.app.log("EntityManager", "Entity " + entityId + " already exists, ignoring spawn");
            return;
        }
        
        Entity entity;
        switch (entityType) {
            case NetworkPackets.ENTITY_PIG:
                entity = new PigEntity(world, blockSize);
                break;
            case NetworkPackets.ENTITY_ZOMBIE:
                ZombieEntity zombie = new ZombieEntity(world, blockSize);
                zombie.setDamageCallback(damageCallback);
                entity = zombie;
                break;
            default:
                Gdx.app.error("EntityManager", "Unknown entity type: " + entityType);
                return;
        }
        
        entity.setNetworkId(entityId);
        entity.setPosition(x, y, z);
        entity.setYaw(yaw);
        entity.setNetworkTarget(x, y, z, yaw);
        
        entityById.put(entityId, entity);
        entities.add(entity);
        
        Gdx.app.debug("EntityManager", "Spawned network entity " + entityId + " type " + entityType + " at " + x + ", " + y + ", " + z);
    }
    
    /**
     * Handle entity despawn from network (client only).
     */
    public void onNetworkEntityDespawn(int entityId) {
        if (!isNetworkClient) return;
        
        Entity entity = entityById.remove(entityId);
        if (entity != null) {
            entity.dispose();
            entities.removeValue(entity, true);
            Gdx.app.debug("EntityManager", "Despawned network entity " + entityId);
        }
    }
    
    /**
     * Handle entity position update from network (client only).
     */
    public void onNetworkEntityPosition(int entityId, float x, float y, float z, float yaw,
                                        float vx, float vy, float vz, boolean onGround) {
        if (!isNetworkClient) return;
        
        Entity entity = entityById.get(entityId);
        if (entity != null) {
            entity.setNetworkTarget(x, y, z, yaw);
        }
    }
    
    /**
     * Send all current entities to a newly joined client (host only).
     */
    public void sendAllEntitiesToNetwork() {
        if (!isNetworkHost || networkManager == null) return;
        
        for (Entity entity : entities) {
            int entityId = entity.getNetworkId();
            if (entityId > 0) {
                int entityType;
                if (entity instanceof PigEntity) {
                    entityType = NetworkPackets.ENTITY_PIG;
                } else if (entity instanceof ZombieEntity) {
                    entityType = NetworkPackets.ENTITY_ZOMBIE;
                } else {
                    continue; // Unknown type
                }
                
                Vector3 pos = entity.getPosition();
                networkManager.sendEntitySpawn(entityId, entityType, pos.x, pos.y, pos.z, entity.getYaw());
            }
        }
        
        Gdx.app.log("EntityManager", "Sent " + entities.size + " entities to network");
    }

    /**
     * Send all existing entities to a specific player (for new player join).
     * Only called by host when a new player joins.
     */
    public void sendAllEntitiesToPlayer(int playerId) {
        if (!isNetworkHost || networkManager == null) return;
        
        for (Entity entity : entities) {
            int entityId = entity.getNetworkId();
            if (entityId > 0) {
                int entityType;
                if (entity instanceof PigEntity) {
                    entityType = NetworkPackets.ENTITY_PIG;
                } else if (entity instanceof ZombieEntity) {
                    entityType = NetworkPackets.ENTITY_ZOMBIE;
                } else {
                    continue; // Unknown type
                }
                
                Vector3 pos = entity.getPosition();
                networkManager.sendEntitySpawnToPlayer(playerId, entityId, entityType, pos.x, pos.y, pos.z, entity.getYaw());
            }
        }
        
        Gdx.app.log("EntityManager", "Sent " + entities.size + " entities to player " + playerId);
    }

    /**
     * Add an entity to the world.
     */
    public void addEntity(Entity entity) {
        if (entity != null) {
            entities.add(entity);
            entityById.put(nextEntityId++, entity);
        }
    }
    
    /**
     * Add an item entity to the world.
     */
    public void addItemEntity(ItemEntity itemEntity) {
        if (itemEntity != null) {
            entities.add(itemEntity);
            entityById.put(nextEntityId++, itemEntity);
        }
    }
    
    /**
     * Remove an item entity from the world.
     */
    public void removeItemEntity(ItemEntity itemEntity) {
        if (itemEntity != null) {
            toRemove.add(itemEntity);
            entityById.values().remove(itemEntity);
        }
    }
    
    /**
     * Get all item entities.
     */
    public java.util.List<ItemEntity> getItemEntities() {
        java.util.List<ItemEntity> itemEntities = new java.util.ArrayList<>();
        for (Entity entity : entities) {
            if (entity instanceof ItemEntity) {
                itemEntities.add((ItemEntity) entity);
            }
        }
        return itemEntities;
    }

    /**
     * Get the world instance.
     */
    public ChunkManager getWorld() {
        return world;
    }

    /**
     * Clean up all entities.
     */
    public void dispose() {
        for (Entity entity : entities) {
            entity.dispose();
        }
        entities.clear();
        entityById.clear();
        spawnedChunks.clear();
        
        // Dispose arrow models
        if (arrowModel1 != null) {
            arrowModel1.dispose();
            arrowModel1 = null;
        }
        if (arrowModel2 != null) {
            arrowModel2.dispose();
            arrowModel2 = null;
        }
        arrowModelsInitialized = false;
    }
}
