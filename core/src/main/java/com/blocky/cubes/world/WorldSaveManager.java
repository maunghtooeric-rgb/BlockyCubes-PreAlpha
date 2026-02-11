package com.blocky.cubes.world;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonWriter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Manages saving and loading world data to/from level.dat file.
 * Only stores block modifications (not the entire world) for efficiency.
 */
public class WorldSaveManager {
    
    private static final String SAVE_FILE = "level.dat";
    
    // Track block modifications (key: "x,y,z", value: blockType)
    private final Map<String, Integer> blockModifications = new HashMap<>();
    
    /**
     * World save data structure.
     */
    public static class WorldData {
        // World seed
        public long seed;
        
        // Player position
        public float playerX, playerY, playerZ;
        public float playerYaw, playerPitch;
        
        // Time of day (0-1)
        public float timeOfDay;
        
        // Block modifications (list of BlockChange)
        public List<BlockChange> blockChanges = new ArrayList<>();
    }
    
    /**
     * Represents a single block modification.
     */
    public static class BlockChange {
        public int x, y, z;
        public int blockType;
        
        public BlockChange() {} // Required for JSON deserialization
        
        public BlockChange(int x, int y, int z, int blockType) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockType = blockType;
        }
    }
    
    /**
     * Record a block modification.
     */
    public void recordBlockChange(int x, int y, int z, int blockType) {
        String key = x + "," + y + "," + z;
        blockModifications.put(key, blockType);
        Gdx.app.debug("WorldSave", "Recorded block change at " + key + " -> " + blockType);
    }
    
    /**
     * Get all recorded block modifications.
     */
    public Map<String, Integer> getBlockModifications() {
        return blockModifications;
    }

    /**
     * Get block modifications specifically for a chunk.
     * @param cx Chunk X coordinate
     * @param cz Chunk Z coordinate
     * @param chunkSizeX Number of blocks per chunk in X
     * @param chunkSizeZ Number of blocks per chunk in Z
     * @return List of block changes for this chunk
     */
    public List<BlockChange> getModificationsForChunk(int cx, int cz, int chunkSizeX, int chunkSizeZ) {
        List<BlockChange> changes = new ArrayList<>();
        int minX = cx * chunkSizeX;
        int maxX = minX + chunkSizeX;
        int minZ = cz * chunkSizeZ;
        int maxZ = minZ + chunkSizeZ;

        for (Map.Entry<String, Integer> entry : blockModifications.entrySet()) {
            String[] coords = entry.getKey().split(",");
            int x = Integer.parseInt(coords[0]);
            int y = Integer.parseInt(coords[1]);
            int z = Integer.parseInt(coords[2]);

            if (x >= minX && x < maxX && z >= minZ && z < maxZ) {
                changes.add(new BlockChange(x, y, z, entry.getValue()));
            }
        }
        return changes;
    }
    
    /**
     * Clear all recorded modifications (used after loading).
     */
    public void clearModifications() {
        blockModifications.clear();
    }
    
    /**
     * Check if a save file exists.
     */
    public boolean saveExists() {
        FileHandle file = Gdx.files.local(SAVE_FILE);
        return file.exists();
    }
    
    /**
     * Save the world data to level.dat.
     */
    public void save(long seed, Vector3 playerPos, float yaw, float pitch, float timeOfDay) {
        WorldData data = new WorldData();
        data.seed = seed;
        data.playerX = playerPos.x;
        data.playerY = playerPos.y;
        data.playerZ = playerPos.z;
        data.playerYaw = yaw;
        data.playerPitch = pitch;
        data.timeOfDay = timeOfDay;
        
        // Convert block modifications to list
        for (Map.Entry<String, Integer> entry : blockModifications.entrySet()) {
            String[] coords = entry.getKey().split(",");
            int x = Integer.parseInt(coords[0]);
            int y = Integer.parseInt(coords[1]);
            int z = Integer.parseInt(coords[2]);
            data.blockChanges.add(new BlockChange(x, y, z, entry.getValue()));
        }
        
        // Write to file
        Json json = new Json();
        json.setOutputType(JsonWriter.OutputType.json); // Pretty print
        String jsonStr = json.prettyPrint(data);
        
        FileHandle file = Gdx.files.local(SAVE_FILE);
        file.writeString(jsonStr, false);
        
        Gdx.app.log("WorldSave", "Saved world to " + file.path() + " (" + data.blockChanges.size() + " block changes)");
    }
    
    /**
     * Load world data from level.dat.
     * Returns null if no save file exists.
     */
    public WorldData load() {
        FileHandle file = Gdx.files.local(SAVE_FILE);
        if (!file.exists()) {
            Gdx.app.log("WorldSave", "No save file found at " + file.path());
            return null;
        }
        
        try {
            String jsonStr = file.readString();
            Json json = new Json();
            WorldData data = json.fromJson(WorldData.class, jsonStr);
            
            // Populate block modifications map from loaded data
            blockModifications.clear();
            for (BlockChange change : data.blockChanges) {
                String key = change.x + "," + change.y + "," + change.z;
                blockModifications.put(key, change.blockType);
            }
            
            Gdx.app.log("WorldSave", "Loaded world from " + file.path() + " (" + data.blockChanges.size() + " block changes)");
            return data;
        } catch (Exception e) {
            Gdx.app.error("WorldSave", "Failed to load save file: " + e.getMessage());
            return null;
        }
    }
    
    /**
     * Delete the save file.
     */
    public boolean deleteSave() {
        FileHandle file = Gdx.files.local(SAVE_FILE);
        if (file.exists()) {
            file.delete();
            blockModifications.clear();
            Gdx.app.log("WorldSave", "Deleted save file");
            return true;
        }
        return false;
    }
    
    /**
     * Get the number of block modifications.
     */
    public int getModificationCount() {
        return blockModifications.size();
    }
}
