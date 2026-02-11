package com.blocky.cubes.world;

import com.badlogic.gdx.Gdx;

/**
 * Background task for terrain generation.
 * Runs expensive terrain generation on worker threads to prevent freeze spikes.
 */
public class TerrainGenTask implements Runnable {
    private final ChunkManager.Chunk chunk;
    private final int cx, cz;
    private final TerrainGenerator terrainGenerator;
    private final int chunkSizeX, chunkSizeY, chunkSizeZ;
    private final ChunkManager chunkManager;
    
    public TerrainGenTask(ChunkManager.Chunk chunk, int cx, int cz, TerrainGenerator terrainGenerator,
                         int chunkSizeX, int chunkSizeY, int chunkSizeZ, ChunkManager chunkManager) {
        this.chunk = chunk;
        this.cx = cx;
        this.cz = cz;
        this.terrainGenerator = terrainGenerator;
        this.chunkSizeX = chunkSizeX;
        this.chunkSizeY = chunkSizeY;
        this.chunkSizeZ = chunkSizeZ;
        this.chunkManager = chunkManager;
    }
    
    @Override
    public void run() {
        try {
            // Compute biome tint based on temperature and humidity
            float temperature = terrainGenerator.getChunkTemperature(cx, cz, chunkSizeX, chunkSizeZ);
            float humidity = terrainGenerator.getChunkHumidity(cx, cz, chunkSizeX, chunkSizeZ);
            com.badlogic.gdx.graphics.Color biomeTint = TerrainGenerator.computeBiomeTint(temperature, humidity);
            
            // Generate terrain using noise (this is the expensive part)
            int[][][] terrain = terrainGenerator.generateChunk(cx, 0, cz, chunkSizeX, chunkSizeY, chunkSizeZ);
            
            // Fix top layer to be grass blocks (fast operation)
            for (int x = 0; x < chunkSizeX; x++) {
                for (int z = 0; z < chunkSizeZ; z++) {
                    for (int y = chunkSizeY - 1; y >= 0; y--) {
                        if (terrain[x][y][z] == BlockWorld.BLOCK_DIRT) {
                            // Only set grass if it's the topmost solid block
                            if (y == chunkSizeY - 1 || terrain[x][y + 1][z] == BlockWorld.BLOCK_AIR) {
                                terrain[x][y][z] = BlockWorld.BLOCK_GRASS_TERRAIN;
                                break;
                            }
                        }
                    }
                }
            }
            
            // Apply biome tint to chunk world
            chunk.world.setBiomeTint(biomeTint);
            
            // Post result to main thread
            final int[][][] finalTerrain = terrain;
            Gdx.app.postRunnable(() -> {
                chunkManager.onTerrainGenerationComplete(chunk, cx, cz, finalTerrain);
            });
            
        } catch (Exception e) {
            Gdx.app.error("TerrainGenTask", "Error generating terrain for chunk [" + cx + "," + cz + "]", e);
            
            // Remove from being built set on error
            Gdx.app.postRunnable(() -> {
                chunkManager.onTerrainGenerationError(cx, cz);
            });
        }
    }
}
