package com.blocky.cubes.world;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Frustum;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

public class ChunkManager {
    private final int chunkSizeX;
    private final int chunkSizeY;
    private final int chunkSizeZ;
    private final float blockSize;
    private final Texture atlas;
    private final Map<Integer, Texture> vegetationTextures = new HashMap<>();
    private final int tilesPerRow;
    private int renderDistance;
    private final TerrainGenerator terrainGenerator;

    private boolean cullFaces = true;
    private boolean forceEmissive = false;
    private boolean flipV = false;
    private float ambientFloor = 0.3f;
    // Global sky light multiplier (from day/night cycle)
    private float globalSkyLight = 1f;
    
    public TerrainGenerator getTerrainGenerator() {
        return terrainGenerator;
    }

    private final Map<Long, Chunk> chunks = new HashMap<>();
    private final Array<ModelInstance> visibleInstances = new Array<>();
    private final Array<ModelInstance> visibleTransparentInstances = new Array<>();  // For water, glass
    
    // Frustum culling
    private PerspectiveCamera camera;
    private int chunksRendered = 0;
    private int chunksCulled = 0;

    // Global light storage: key = chunk key, value = 3D light array
    private final Map<Long, int[][][]> globalBlockLight = new HashMap<>();
    
    // Multi-threaded chunk building
    private final ChunkThreadPool threadPool;
    private final Set<Long> chunksBeingBuilt = new HashSet<>(); // Chunks with pending build tasks
    private int chunksBuiltThisFrame = 0;
    private int terrainTasksThisFrame = 0; // Track terrain generation tasks per frame
    private static final int MAX_MESH_UPLOADS_PER_FRAME = 4; // Limit GPU uploads per frame
    
    // Prioritized chunk loading
    private final Array<Long> chunkLoadQueue = new Array<>(); // Chunks waiting to be built
    private static final int MAX_CHUNKS_PER_FRAME = 1; // Max chunks to submit per frame for smooth loading
    private static final int MAX_TERRAIN_TASKS_PER_FRAME = 2; // Max terrain generation tasks per frame
    
    // Save/Load system
    private final WorldSaveManager saveManager = new WorldSaveManager();
    
    // Lighting optimization
    private boolean lightingDirty = true; // Only recompute when this is true
    private final Set<Long> lightSourcePositions = new HashSet<>(); // Track light sources (packed x,y,z)
    private int lastLightCenterCX = Integer.MIN_VALUE;
    private int lastLightCenterCZ = Integer.MIN_VALUE;
    
    // Occlusion culling system
    private final Set<Long> occludedChunks = new HashSet<>(); // Chunks hidden by other chunks
    private static final int OCCLUSION_RAYS_PER_CHUNK = 4; // Rays per chunk for occlusion testing
    private static final float OCCLUSION_MAX_DISTANCE = 50f; // Max distance for occlusion rays
    private int occlusionUpdateTimer = 0;
    private static final int OCCLUSION_UPDATE_INTERVAL = 10; // Update every 10 frames

    // Background lighting task
    private boolean lightingInProgress = false;
    private volatile LightingResult pendingLightingResult = null;
    private static class LightingResult {
        final Map<Long, int[][][]> lightData;
        final int centerCX, centerCZ;
        LightingResult(Map<Long, int[][][]> lightData, int centerCX, int centerCZ) {
            this.lightData = lightData;
            this.centerCX = centerCX;
            this.centerCZ = centerCZ;
        }
    }

    // Neighbor offsets for 6 directions
    private static final int[][] NEIGHBORS = {
        {1, 0, 0}, {-1, 0, 0},
        {0, 1, 0}, {0, -1, 0},
        {0, 0, 1}, {0, 0, -1}
    };

    public ChunkManager(int chunkSizeX, int chunkSizeY, int chunkSizeZ, float blockSize,
                        Texture atlas, int tilesPerRow, int renderDistance, long seed) {
        this.chunkSizeX = chunkSizeX;
        this.chunkSizeY = chunkSizeY;
        this.chunkSizeZ = chunkSizeZ;
        this.blockSize = blockSize;
        this.atlas = atlas;
        this.tilesPerRow = tilesPerRow;
        this.renderDistance = renderDistance;
        this.terrainGenerator = new TerrainGenerator(seed);
        this.threadPool = new ChunkThreadPool();
        
        loadVegetationTextures();
    }

    private void loadVegetationTextures() {
        vegetationTextures.put(ChunkMeshData.MAT_DEAD_BUSH, new Texture(Gdx.files.internal("flowers/dead_bush.png")));
        vegetationTextures.put(ChunkMeshData.MAT_FERN, new Texture(Gdx.files.internal("flowers/fern.png")));
        vegetationTextures.put(ChunkMeshData.MAT_FLOWER, new Texture(Gdx.files.internal("flowers/flower.png")));
        vegetationTextures.put(ChunkMeshData.MAT_GRASS, new Texture(Gdx.files.internal("flowers/grass.png")));
        
        for (Texture tex : vegetationTextures.values()) {
            tex.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        }
    }

    public void setCullFaces(boolean enabled) {
        this.cullFaces = enabled;
        for (Chunk chunk : chunks.values()) {
            chunk.world.setCullFaces(enabled);
            chunk.dirty = true;
        }
    }

    public void setForceEmissive(boolean enabled) {
        this.forceEmissive = enabled;
        for (Chunk chunk : chunks.values()) {
            chunk.world.setForceEmissive(enabled);
            chunk.dirty = true;
        }
    }

    public void setFlipV(boolean enabled) {
        this.flipV = enabled;
        for (Chunk chunk : chunks.values()) {
            chunk.world.setFlipV(enabled);
            chunk.dirty = true;
        }
    }

    public void setAmbientFloor(float value) {
        this.ambientFloor = Math.max(0f, Math.min(1f, value));
        for (Chunk chunk : chunks.values()) {
            chunk.world.setAmbientFloor(this.ambientFloor);
            chunk.dirty = true;
        }
    }
    
    /**
     * Set the camera for frustum culling.
     */
    public void setCamera(PerspectiveCamera camera) {
        this.camera = camera;
    }
    
    /**
     * Get render statistics for debugging.
     */
    public int getChunksRendered() { return chunksRendered; }
    public int getChunksCulled() { return chunksCulled; }
    public int getTotalChunks() { return chunks.size(); }
    public int getChunksBuilding() { return chunksBeingBuilt.size(); }
    public int getChunksBuiltThisFrame() { return chunksBuiltThisFrame; }
    public int getThreadCount() { return threadPool.getThreadCount(); }
    public float getAvgBuildTimeMs() { return threadPool.getAverageBuildTimeMs(); }

    public float getBlockSize() {
        return blockSize;
    }

    public int getRenderDistance() {
        return renderDistance;
    }

    public Array<ModelInstance> getVisibleInstances() {
        return visibleInstances;
    }

    /**
     * Get visible transparent instances (water, glass) for separate rendering pass.
     */
    public Array<ModelInstance> getTransparentInstances() {
        return visibleTransparentInstances;
    }

    public void update(Vector3 playerPos) {
        int playerChunkX = Math.floorDiv((int) Math.floor(playerPos.x / blockSize), chunkSizeX);
        int playerChunkZ = Math.floorDiv((int) Math.floor(playerPos.z / blockSize), chunkSizeZ);
        
        // Reset per-frame counters
        terrainTasksThisFrame = 0;

        // First pass: ensure all chunks exist (terrain generation) and update water animation
        for (int cx = playerChunkX - renderDistance; cx <= playerChunkX + renderDistance; cx++) {
            for (int cz = playerChunkZ - renderDistance; cz <= playerChunkZ + renderDistance; cz++) {
                Chunk chunk = getOrCreateChunk(cx, cz);
                if (chunk != null && chunk.world != null) {
                    chunk.world.updateWaterAnimation(0.016f);  // ~60 FPS delta time
                }
            }
        }

        // Dispose chunks that are too far away (outside render distance + buffer)
        disposeDistantChunks(playerChunkX, playerChunkZ);

        // Second pass: handle asynchronous lighting computation
        if (pendingLightingResult != null && !lightingInProgress) {
            // Apply results from finished background task
            for (Map.Entry<Long, int[][][]> entry : pendingLightingResult.lightData.entrySet()) {
                globalBlockLight.put(entry.getKey(), entry.getValue());
            }
            lastLightCenterCX = pendingLightingResult.centerCX;
            lastLightCenterCZ = pendingLightingResult.centerCZ;
            pendingLightingResult = null;
            
            // Mark all visible chunks as dirty to rebuild with new light data
            for (Chunk chunk : chunks.values()) {
                chunk.dirty = true;
            }
        }

        boolean playerMovedChunk = (playerChunkX != lastLightCenterCX || playerChunkZ != lastLightCenterCZ);
        if ((lightingDirty || playerMovedChunk) && !lightingInProgress) {
            triggerBackgroundLighting(playerChunkX, playerChunkZ);
            lightingDirty = false;
        }

        // Third pass: process completed async builds (upload meshes to GPU)
        chunksBuiltThisFrame = 0;
        processCompletedBuilds();

        // Fourth pass: build prioritized chunk queue and submit limited chunks per frame
        buildChunkLoadQueue(playerChunkX, playerChunkZ);
        submitChunksFromQueue();

        // Fifth pass: update occlusion culling (periodically)
        updateOcclusionCulling(playerChunkX, playerChunkZ);

        // Sixth pass: collect visible instances (with frustum + occlusion culling)
        visibleInstances.clear();
        visibleTransparentInstances.clear(); // Clear transparent instances too
        chunksRendered = 0;
        chunksCulled = 0;
        
        Frustum frustum = camera != null ? camera.frustum : null;
        
        for (int cx = playerChunkX - renderDistance; cx <= playerChunkX + renderDistance; cx++) {
            for (int cz = playerChunkZ - renderDistance; cz <= playerChunkZ + renderDistance; cz++) {
                Chunk chunk = chunks.get(pack(cx, cz));
                if (chunk == null) continue;
                
                // Only render chunks that have been built
                if (!chunk.instances.isEmpty() || !chunk.transparentInstances.isEmpty()) {
                    long chunkKey = pack(cx, cz);
                    
                    // Frustum culling: only add instances if chunk is visible
                    boolean frustumVisible = (frustum == null || isChunkVisible(chunk, frustum));
                    
                    // Occlusion culling: check if chunk is hidden by other chunks
                    boolean occluded = occludedChunks.contains(chunkKey);
                    
                    if (frustumVisible && !occluded) {
                        visibleInstances.addAll(chunk.instances);
                        visibleTransparentInstances.addAll(chunk.transparentInstances); // Add transparent instances
                        chunksRendered++;
                    } else if (!frustumVisible) {
                        chunksCulled++;
                    }
                }
            }
        }
    }
    
    /**
     * Build a prioritized queue of chunks to be built, sorted by distance from player.
     * Closest chunks are built first for smooth loading experience.
     */
    private void buildChunkLoadQueue(int playerChunkX, int playerChunkZ) {
        chunkLoadQueue.clear();
        
        // Create list of all chunks that need building with their distances
        Array<ChunkPriority> candidates = new Array<>();
        
        for (int cx = playerChunkX - renderDistance; cx <= playerChunkX + renderDistance; cx++) {
            for (int cz = playerChunkZ - renderDistance; cz <= playerChunkZ + renderDistance; cz++) {
                Chunk chunk = chunks.get(pack(cx, cz));
                if (chunk != null && chunk.dirty && !chunk.building && !chunksBeingBuilt.contains(pack(cx, cz))) {
                    float distance = (float) Math.sqrt((cx - playerChunkX) * (cx - playerChunkX) + 
                                             (cz - playerChunkZ) * (cz - playerChunkZ));
                    candidates.add(new ChunkPriority(pack(cx, cz), distance));
                }
            }
        }
        
        // Sort by distance (closest first)
        candidates.sort((a, b) -> Float.compare(a.distance, b.distance));
        
        // Add sorted keys to queue
        for (ChunkPriority candidate : candidates) {
            chunkLoadQueue.add(candidate.chunkKey);
        }
    }
    
    /**
     * Submit a limited number of chunks from the prioritized queue.
     * This prevents lag spikes by spreading chunk generation over multiple frames.
     */
    private void submitChunksFromQueue() {
        int submitted = 0;
        while (submitted < MAX_CHUNKS_PER_FRAME && !chunkLoadQueue.isEmpty()) {
            Long chunkKey = chunkLoadQueue.first();
            chunkLoadQueue.removeIndex(0);
            
            Chunk chunk = chunks.get(chunkKey);
            if (chunk != null && chunk.dirty && !chunk.building) {
                submitChunkForBuilding(chunk);
                submitted++;
            }
        }
    }
    
    /**
     * Helper class for chunk priority sorting.
     */
    private static class ChunkPriority {
        final long chunkKey;
        final float distance;
        
        ChunkPriority(long chunkKey, float distance) {
            this.chunkKey = chunkKey;
            this.distance = distance;
        }
    }
    
    /**
     * Submit a chunk for async mesh building.
     */
    private void submitChunkForBuilding(Chunk chunk) {
        long key = pack(chunk.cx, chunk.cz);
        if (chunksBeingBuilt.contains(key)) return; // Already being built
        
        chunk.building = true;
        chunksBeingBuilt.add(key);
        
        // Copy block data for thread safety
        int[][][] blocksCopy = copyBlockData(chunk.world);
        int[][][] blockLight = globalBlockLight.get(key);
        int[][][] blockLightCopy = blockLight != null ? copyLightData(blockLight) : null;
        
        // Get neighbor data for cross-chunk culling
        int[] neighborXPos = getNeighborEdgeData(chunk.cx + 1, chunk.cz, 0); // x=0 edge of +X neighbor
        int[] neighborXNeg = getNeighborEdgeData(chunk.cx - 1, chunk.cz, chunkSizeX - 1); // x=max edge of -X neighbor
        int[] neighborZPos = getNeighborEdgeDataZ(chunk.cx, chunk.cz + 1, 0); // z=0 edge of +Z neighbor
        int[] neighborZNeg = getNeighborEdgeDataZ(chunk.cx, chunk.cz - 1, chunkSizeZ - 1); // z=max edge of -Z neighbor
        
        // Create and submit task
        ChunkBuildTask task = new ChunkBuildTask(
            chunk.cx, chunk.cz, chunkSizeX, chunkSizeY, chunkSizeZ, blockSize,
            blocksCopy, blockLightCopy,
            cullFaces, flipV, ambientFloor, tilesPerRow,
            chunk.world.getBiomeTint(),
            neighborXPos, neighborXNeg, neighborZPos, neighborZNeg
            , globalSkyLight
        );
        
        threadPool.submitTask(task);
    }

    /**
     * Update global sky light multiplier from day/night cycle.
     * NO CHUNK REBUILDS - shader handles the lighting dynamically.
     */
    public void setGlobalSkyLight(float skyLight) {
        this.globalSkyLight = MathUtils.clamp(skyLight, 0f, 1f);
        // Don't rebuild chunks - shader applies lighting in real-time
    }
    
    /**
     * Process completed async builds - upload meshes to GPU on main thread.
     */
    private void processCompletedBuilds() {
        // Poll for completed tasks
        threadPool.pollCompletedTasks(MAX_MESH_UPLOADS_PER_FRAME * 2);
        
        // Upload completed meshes to GPU (limit per frame to avoid stuttering)
        int uploaded = 0;
        while (uploaded < MAX_MESH_UPLOADS_PER_FRAME && threadPool.hasCompletedResults()) {
            ChunkBuildTask.Result result = threadPool.getNextResult();
            if (result != null) {
                uploadMeshToGPU(result);
                uploaded++;
                chunksBuiltThisFrame++;
            }
        }
    }
    
    /**
     * Upload mesh data to GPU (must be called on main/render thread).
     */
    private void uploadMeshToGPU(ChunkBuildTask.Result result) {
        long key = pack(result.chunkX, result.chunkZ);
        Chunk chunk = chunks.get(key);
        
        if (chunk == null) {
            // Chunk was disposed while building
            result.meshData.clear();
            chunksBeingBuilt.remove(key);
            return;
        }
        
        // Log optimization statistics
        if (result.optimizationStats != null) {
            Gdx.app.log("GreedyMeshing", "Chunk [" + result.chunkX + "," + result.chunkZ + "] " + 
                       result.optimizationStats.toString());
        }
        
        // Dispose old models
        chunk.disposeModels();
        
        // Cache mesh data for future use
        chunk.cacheMeshData(result.meshData);
        
        // Create new model from opaque mesh data
        if (result.meshData.hasFaces()) {
            Model model = createModelFromFaces(result.meshData.getFaces());
            chunk.models.add(model);
            
            // Create instance
            float originX = chunk.cx * chunkSizeX * blockSize;
            float originZ = chunk.cz * chunkSizeZ * blockSize;
            ModelInstance instance = new ModelInstance(model);
            instance.transform.setToTranslation(originX, 0f, originZ);
            chunk.instances.add(instance);
        }

        // Create new model from transparent mesh data
        if (result.meshData.hasTransparentFaces()) {
            Model model = createModelFromFaces(result.meshData.getTransparentFaces());
            chunk.transparentModels.add(model);
            
            // Create instance
            float originX = chunk.cx * chunkSizeX * blockSize;
            float originZ = chunk.cz * chunkSizeZ * blockSize;
            ModelInstance instance = new ModelInstance(model);
            instance.transform.setToTranslation(originX, 0f, originZ);
            chunk.transparentInstances.add(instance);
        }
        
        // Clean up
        result.meshData.clear();
        chunksBeingBuilt.remove(key);
        
        // Handle light source cache in case terrain gen finished while building
        if (chunk.dirtyDuringBuild) {
            // Re-collect light sources just in case (though onTerrainGenerationComplete should handle it)
            collectLightSources(chunk, chunk.cx, chunk.cz);
        }
        
        // Fix race condition: if dirty was re-set during the build, don't clear it
        if (!chunk.dirtyDuringBuild) {
            chunk.dirty = false;
        }
        chunk.dirtyDuringBuild = false;
        chunk.building = false;
    }
    
    /**
     * Create a Model from a list of faces (GPU upload).
     */
    private Model createModelFromFaces(java.util.List<ChunkMeshData.Face> facesList) {
        ModelBuilder builder = new ModelBuilder();
        builder.begin();
        
        // Group faces by materialId
        Map<Integer, Array<ChunkMeshData.Face>> groupedFaces = new HashMap<>();
        for (ChunkMeshData.Face face : facesList) {
            groupedFaces.computeIfAbsent(face.materialId, k -> new Array<>()).add(face);
        }
        
        // Create a MeshPart for each material
        for (Map.Entry<Integer, Array<ChunkMeshData.Face>> entry : groupedFaces.entrySet()) {
            int materialId = entry.getKey();
            Array<ChunkMeshData.Face> faces = entry.getValue();
            
            Material material;
            if (materialId == ChunkMeshData.MAT_ATLAS) {
                material = new Material(
                    TextureAttribute.createDiffuse(atlas),
                    ColorAttribute.createDiffuse(Color.WHITE)
                );
            } else if (materialId == ChunkMeshData.MAT_WATER) {
                material = new Material(
                    TextureAttribute.createDiffuse(atlas),
                    ColorAttribute.createDiffuse(Color.WHITE),
                    new com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
                );
            } else if (materialId == ChunkMeshData.MAT_LEAVES) {
                material = new Material(
                    TextureAttribute.createDiffuse(atlas),
                    ColorAttribute.createDiffuse(Color.WHITE),
                    new com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
                );
            } else {
                Texture tex = vegetationTextures.get(materialId);
                material = new Material(
                    TextureAttribute.createDiffuse(tex),
                    ColorAttribute.createDiffuse(Color.WHITE),
                    // Use alpha blending for vegetation
                    new com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
                );
            }
            
            if (forceEmissive) {
                material.set(ColorAttribute.createEmissive(Color.WHITE));
            }
            
            MeshPartBuilder mpb = builder.part(
                "chunk_mat_" + materialId,
                GL20.GL_TRIANGLES,
                Usage.Position | Usage.Normal | Usage.TextureCoordinates | Usage.ColorUnpacked,
                material
            );
            
            for (ChunkMeshData.Face face : faces) {
                MeshPartBuilder.VertexInfo v1 = new MeshPartBuilder.VertexInfo()
                    .set(face.v1.position, face.v1.normal, face.v1.color, face.v1.uv);
                MeshPartBuilder.VertexInfo v2 = new MeshPartBuilder.VertexInfo()
                    .set(face.v2.position, face.v2.normal, face.v2.color, face.v2.uv);
                MeshPartBuilder.VertexInfo v3 = new MeshPartBuilder.VertexInfo()
                    .set(face.v3.position, face.v3.normal, face.v3.color, face.v3.uv);
                MeshPartBuilder.VertexInfo v4 = new MeshPartBuilder.VertexInfo()
                    .set(face.v4.position, face.v4.normal, face.v4.color, face.v4.uv);
                mpb.rect(v1, v2, v3, v4);
            }
        }
        
        return builder.end();
    }
    
    /**
     * Copy block data for thread safety.
     */
    private int[][][] copyBlockData(BlockWorld world) {
        int[][][] copy = new int[chunkSizeX][chunkSizeY][chunkSizeZ];
        int[][][] raw = world.getBlocksRaw();
        for (int x = 0; x < chunkSizeX; x++) {
            for (int y = 0; y < chunkSizeY; y++) {
                System.arraycopy(raw[x][y], 0, copy[x][y], 0, chunkSizeZ);
            }
        }
        return copy;
    }
    
    /**
     * Copy light data for thread safety.
     */
    private int[][][] copyLightData(int[][][] light) {
        int[][][] copy = new int[chunkSizeX][chunkSizeY][chunkSizeZ];
        for (int x = 0; x < chunkSizeX; x++) {
            for (int y = 0; y < chunkSizeY; y++) {
                System.arraycopy(light[x][y], 0, copy[x][y], 0, chunkSizeZ);
            }
        }
        return copy;
    }
    
    /**
     * Get edge data from neighbor chunk for cross-chunk culling (X direction).
     */
    private int[] getNeighborEdgeData(int cx, int cz, int edgeX) {
        Chunk neighbor = chunks.get(pack(cx, cz));
        if (neighbor == null) return null;
        
        int[] edge = new int[chunkSizeY * chunkSizeZ];
        for (int y = 0; y < chunkSizeY; y++) {
            for (int z = 0; z < chunkSizeZ; z++) {
                edge[y * chunkSizeZ + z] = neighbor.world.getBlock(edgeX, y, z);
            }
        }
        return edge;
    }
    
    /**
     * Get edge data from neighbor chunk for cross-chunk culling (Z direction).
     */
    private int[] getNeighborEdgeDataZ(int cx, int cz, int edgeZ) {
        Chunk neighbor = chunks.get(pack(cx, cz));
        if (neighbor == null) return null;
        
        int[] edge = new int[chunkSizeY * chunkSizeX];
        for (int y = 0; y < chunkSizeY; y++) {
            for (int x = 0; x < chunkSizeX; x++) {
                edge[y * chunkSizeX + x] = neighbor.world.getBlock(x, y, edgeZ);
            }
        }
        return edge;
    }
    
    /**
     * Check if a chunk's bounding box is visible in the camera frustum.
     */
    private boolean isChunkVisible(Chunk chunk, Frustum frustum) {
        float minX = chunk.cx * chunkSizeX * blockSize;
        float minZ = chunk.cz * chunkSizeZ * blockSize;
        float maxX = minX + chunkSizeX * blockSize;
        float maxZ = minZ + chunkSizeZ * blockSize;
        float minY = 0;
        float maxY = chunkSizeY * blockSize;
        
        // Check if the chunk's bounding box intersects the frustum
        return frustum.boundsInFrustum(
            minX, minY, minZ,
            maxX, maxY, maxZ
        );
    }
    
    /**
     * Dispose chunks that are outside render distance + buffer.
     */
    private void disposeDistantChunks(int centerCX, int centerCZ) {
        int buffer = 2; // Keep chunks slightly beyond render distance
        Array<Long> toRemove = new Array<>();
        
        for (Map.Entry<Long, Chunk> entry : chunks.entrySet()) {
            Chunk chunk = entry.getValue();
            int dx = Math.abs(chunk.cx - centerCX);
            int dz = Math.abs(chunk.cz - centerCZ);
            
            if (dx > renderDistance + buffer || dz > renderDistance + buffer) {
                toRemove.add(entry.getKey());
            }
        }
        
        for (Long key : toRemove) {
            Chunk chunk = chunks.remove(key);
            if (chunk != null) {
                chunk.dispose();
            }
            globalBlockLight.remove(key);
        }
    }

    private void triggerBackgroundLighting(final int centerCX, final int centerCZ) {
        lightingInProgress = true;
        
        // Take a snapshot of light source positions and chunk references for thread safety
        // We only copy the references to the chunks, not the data itself.
        // Reading block data from the chunks concurrently is safe enough for lighting purposes
        // (worst case: a block is placed while lighting is computing, resulting in 1-frame light lag)
        final Set<Long> sources = new HashSet<>();
        final Map<Long, Chunk> chunkSnapshot = new HashMap<>();
        
        for (int cx = centerCX - renderDistance; cx <= centerCX + renderDistance; cx++) {
            for (int cz = centerCZ - renderDistance; cz <= centerCZ + renderDistance; cz++) {
                long key = pack(cx, cz);
                Chunk chunk = chunks.get(key);
                if (chunk != null) {
                    chunkSnapshot.put(key, chunk);
                    
                    // Ensure light sources are collected for this chunk
                    collectLightSources(chunk, cx, cz);
                    
                    // Use the cached light sources
                    for (long localPackedPos : chunk.cachedLightSources) {
                        int ly = (int)((localPackedPos >> 20) & 0x3FFFFF);
                        int lx = (int)((localPackedPos >> 42) & 0x3FFFFF) - 1048576;
                        int lz = (int)(localPackedPos & 0xFFFFF) - 524288;
                        int worldX = cx * chunkSizeX + lx;
                        int worldZ = cz * chunkSizeZ + lz;
                        sources.add(packPosition(worldX, ly, worldZ));
                    }
                }
            }
        }

        threadPool.submitTask(() -> {
            try {
                Map<Long, int[][][]> lightMap = computeGlobalBlockLightInternal(centerCX, centerCZ, sources, chunkSnapshot);
                pendingLightingResult = new LightingResult(lightMap, centerCX, centerCZ);
            } finally {
                lightingInProgress = false;
            }
        });
    }

    private Map<Long, int[][][]> computeGlobalBlockLightInternal(int centerCX, int centerCZ, 
                                                              Set<Long> lightSources, 
                                                              Map<Long, Chunk> chunkSnapshot) {
        Map<Long, int[][][]> lightMap = new HashMap<>();
        
        // Initialize light arrays
        for (int cx = centerCX - renderDistance; cx <= centerCX + renderDistance; cx++) {
            for (int cz = centerCZ - renderDistance; cz <= centerCZ + renderDistance; cz++) {
                long key = pack(cx, cz);
                if (chunkSnapshot.containsKey(key)) {
                    lightMap.put(key, new int[chunkSizeX][chunkSizeY][chunkSizeZ]);
                }
            }
        }

        if (lightSources.isEmpty()) return lightMap;

        // BFS setup
        int estimatedSize = lightSources.size() * 15 * 15 * 15;
        estimatedSize = Math.min(estimatedSize, 1000000);
        int[] qwx = new int[estimatedSize];
        int[] qwy = new int[estimatedSize];
        int[] qwz = new int[estimatedSize];
        int[] ql = new int[estimatedSize];
        int head = 0;
        int tail = 0;

        // Seed
        for (long pos : lightSources) {
            int wx = unpackX(pos);
            int wy = unpackY(pos);
            int wz = unpackZ(pos);
            setLightInMap(lightMap, wx, wy, wz, 15);

            for (int[] n : NEIGHBORS) {
                int nx = wx + n[0], ny = wy + n[1], nz = wz + n[2];
                if (ny >= 0 && ny < chunkSizeY && !isOpaqueInSnapshot(chunkSnapshot, nx, ny, nz)) {
                    if (getLightInMap(lightMap, nx, ny, nz) < 14) {
                        setLightInMap(lightMap, nx, ny, nz, 14);
                        if (tail < estimatedSize) {
                            qwx[tail] = nx; qwy[tail] = ny; qwz[tail] = nz; ql[tail] = 14;
                            tail++;
                        }
                    }
                }
            }
        }

        // BFS fill
        while (head < tail) {
            int wx = qwx[head], wy = qwy[head], wz = qwz[head], level = ql[head];
            head++;
            if (level <= 1) continue;
            int nextLevel = level - 1;

            for (int[] n : NEIGHBORS) {
                int nx = wx + n[0], ny = wy + n[1], nz = wz + n[2];
                if (ny >= 0 && ny < chunkSizeY && !isOpaqueInSnapshot(chunkSnapshot, nx, ny, nz)) {
                    if (getLightInMap(lightMap, nx, ny, nz) < nextLevel) {
                        setLightInMap(lightMap, nx, ny, nz, nextLevel);
                        if (tail < estimatedSize) {
                            qwx[tail] = nx; qwy[tail] = ny; qwz[tail] = nz; ql[tail] = nextLevel;
                            tail++;
                        }
                    }
                }
            }
        }
        return lightMap;
    }
    
    private boolean isOpaqueInSnapshot(Map<Long, Chunk> chunkSnapshot, int wx, int wy, int wz) {
        int cx = Math.floorDiv(wx, chunkSizeX), cz = Math.floorDiv(wz, chunkSizeZ);
        Chunk chunk = chunkSnapshot.get(pack(cx, cz));
        if (chunk == null) return false; // Assume transparent if not loaded
        return chunk.world.isOpaqueForLight(floorMod(wx, chunkSizeX), wy, floorMod(wz, chunkSizeZ));
    }

    private int getLightInMap(Map<Long, int[][][]> lightMap, int wx, int wy, int wz) {
        int cx = Math.floorDiv(wx, chunkSizeX), cz = Math.floorDiv(wz, chunkSizeZ);
        int[][][] array = lightMap.get(pack(cx, cz));
        if (array == null) return 0;
        return array[floorMod(wx, chunkSizeX)][wy][floorMod(wz, chunkSizeZ)];
    }

    private void setLightInMap(Map<Long, int[][][]> lightMap, int wx, int wy, int wz, int val) {
        int cx = Math.floorDiv(wx, chunkSizeX), cz = Math.floorDiv(wz, chunkSizeZ);
        int[][][] array = lightMap.get(pack(cx, cz));
        if (array != null) array[floorMod(wx, chunkSizeX)][wy][floorMod(wz, chunkSizeZ)] = val;
    }



    /**
     * Get block light at world coordinates.
     */
    private int getGlobalLight(int worldX, int worldY, int worldZ) {
        int cx = Math.floorDiv(worldX, chunkSizeX);
        int cz = Math.floorDiv(worldZ, chunkSizeZ);
        long key = pack(cx, cz);
        int[][][] light = globalBlockLight.get(key);
        if (light == null) return 0;
        int lx = floorMod(worldX, chunkSizeX);
        int lz = floorMod(worldZ, chunkSizeZ);
        if (worldY < 0 || worldY >= chunkSizeY) return 0;
        return light[lx][worldY][lz];
    }

    /**
     * Clear a light array (reset all values to 0).
     * OPTIMIZED: Only clear the height range that could actually contain light.
     */
    private void clearLightArray(int[][][] array, int maxY) {
        for (int x = 0; x < chunkSizeX; x++) {
            for (int y = 0; y <= maxY; y++) {
                java.util.Arrays.fill(array[x][y], 0);
            }
        }
    }
    
    private void collectLightSources(Chunk chunk, int cx, int cz) {
        // If chunk is already scanned, use cache.
        if (chunk.lightScanned) return;
        
        chunk.cachedLightSources.clear();
        chunk.minCachedLightY = chunkSizeY;
        chunk.maxCachedLightY = -1;

        for (int lx = 0; lx < chunkSizeX; lx++) {
            for (int ly = 0; ly < chunkSizeY; ly++) {
                for (int lz = 0; lz < chunkSizeZ; lz++) {
                    if (chunk.world.getBlock(lx, ly, lz) == BlockWorld.BLOCK_LIGHT_SOURCE) {
                        chunk.cachedLightSources.add(packPosition(lx, ly, lz));
                        chunk.minCachedLightY = Math.min(chunk.minCachedLightY, ly);
                        chunk.maxCachedLightY = Math.max(chunk.maxCachedLightY, ly);
                    }
                }
            }
        }
        chunk.lightScanned = true;
    }
    
    /**
     * Pack world coordinates into a long for light source tracking.
     */
    private static long packPosition(int x, int y, int z) {
        // x: bits 42-63 (22 bits, signed)
        // y: bits 20-41 (22 bits, but we only use 0-127)
        // z: bits 0-19 (20 bits, signed - shifted)
        return ((long)(x + 1048576) << 42) | ((long)y << 20) | (long)(z + 524288);
    }
    
    private static int unpackX(long packed) {
        return (int)((packed >> 42) & 0x3FFFFF) - 1048576;
    }
    
    private static int unpackY(long packed) {
        return (int)((packed >> 20) & 0x3FFFFF);
    }
    
    private static int unpackZ(long packed) {
        return (int)(packed & 0xFFFFF) - 524288;
    }
    
    /**
     * Set block light at world coordinates.
     */
    private void setGlobalLight(int worldX, int worldY, int worldZ, int value) {
        int cx = Math.floorDiv(worldX, chunkSizeX);
        int cz = Math.floorDiv(worldZ, chunkSizeZ);
        long key = pack(cx, cz);
        int[][][] light = globalBlockLight.get(key);
        if (light == null) return;
        int lx = floorMod(worldX, chunkSizeX);
        int lz = floorMod(worldZ, chunkSizeZ);
        if (worldY >= 0 && worldY < chunkSizeY) {
            light[lx][worldY][lz] = value;
        }
    }

    /**
     * Check if a block at world coordinates is opaque for light.
     */
    private boolean isOpaqueForLight(int worldX, int worldY, int worldZ) {
        if (worldY < 0 || worldY >= chunkSizeY) return false;
        int cx = Math.floorDiv(worldX, chunkSizeX);
        int cz = Math.floorDiv(worldZ, chunkSizeZ);
        Chunk chunk = chunks.get(pack(cx, cz));
        if (chunk == null) return false;
        int lx = floorMod(worldX, chunkSizeX);
        int lz = floorMod(worldZ, chunkSizeZ);
        return chunk.world.isOpaqueForLight(lx, worldY, lz);
    }

    public boolean isSolid(int x, int y, int z) {
        if (y < 0) return true;
        if (y >= chunkSizeY) return false;
        Chunk chunk = getOrCreateChunkFromWorld(x, z);
        int localX = floorMod(x, chunkSizeX);
        int localZ = floorMod(z, chunkSizeZ);
        return chunk.world.isSolid(localX, y, localZ);
    }
    
    /**
     * Get the light level at a world position (for entity lighting).
     * Returns a value between 0.0 (dark) and 1.0 (bright).
     * Combines block light and sky light.
     * 
     * @param worldX World X coordinate
     * @param worldY World Y coordinate
     * @param worldZ World Z coordinate
     * @param globalSkyLight Global sky light multiplier (from day/night cycle, 0-1)
     * @return Light level between 0 and 1
     */
    public float getLightLevelAt(float worldX, float worldY, float worldZ, float globalSkyLight) {
        int bx = (int) Math.floor(worldX / blockSize);
        int by = (int) Math.floor(worldY / blockSize);
        int bz = (int) Math.floor(worldZ / blockSize);
        
        // Get block light (from light sources)
        int blockLight = getGlobalLight(bx, by, bz);
        
        // Get sky light (check if exposed to sky above)
        int skyLight = computeSkyLightAt(bx, by, bz);
        
        // Combine: use the brighter of block light or sky light (affected by day/night)
        float blockBrightness = blockLight / 15f; // Block light max is 15
        float skyBrightness = (skyLight / 15f) * globalSkyLight; // Sky light affected by time
        
        // Use the maximum of the two light sources
        float brightness = Math.max(blockBrightness, skyBrightness);
        
        // Apply ambient floor (never fully dark)
        return ambientFloor + (1f - ambientFloor) * brightness;
    }
    
    /**
     * Compute sky light at a position by checking for blocks above.
     */
    private int computeSkyLightAt(int bx, int by, int bz) {
        // Check if there's a clear path to the sky
        for (int y = by; y < chunkSizeY; y++) {
            if (isSolid(bx, y, bz)) {
                // Blocked - reduce sky light based on depth
                int depth = y - by;
                return Math.max(0, 15 - depth);
            }
        }
        // Clear sky above - full sky light
        return 15;
    }

    public boolean isInBounds(int x, int y, int z) {
        return y >= 0 && y < chunkSizeY;
    }

    public boolean setBlock(int x, int y, int z, int type) {
        return setBlock(x, y, z, type, true);
    }
    
    /**
     * Set a block at world coordinates.
     * @param recordChange If true, record this change for saving. Set false when loading from save.
     */
    public boolean setBlock(int x, int y, int z, int type, boolean recordChange) {
        if (y < 0 || y >= chunkSizeY) return false;
        Chunk chunk = getOrCreateChunkFromWorld(x, z);
        int localX = floorMod(x, chunkSizeX);
        int localZ = floorMod(z, chunkSizeZ);
        
        // Check if this affects lighting (before change)
        int oldType = chunk.world.getBlock(localX, y, localZ);
        boolean wasLightSource = (oldType == BlockWorld.BLOCK_LIGHT_SOURCE);
        boolean isLightSource = (type == BlockWorld.BLOCK_LIGHT_SOURCE);
        boolean affectsLighting = wasLightSource || isLightSource || 
                                  (oldType == BlockWorld.BLOCK_AIR) != (type == BlockWorld.BLOCK_AIR);
        
        boolean changed = chunk.world.setBlock(localX, y, localZ, type);
        if (changed) {
            // Increment mesh version to invalidate cache
            chunk.incrementMeshVersion();
            
            // Update light source cache
            long localPacked = packPosition(localX, y, localZ);
            if (isLightSource) {
                chunk.cachedLightSources.add(localPacked);
                chunk.minCachedLightY = Math.min(chunk.minCachedLightY, y);
                chunk.maxCachedLightY = Math.max(chunk.maxCachedLightY, y);
            } else if (wasLightSource) {
                chunk.cachedLightSources.remove(localPacked);
                // If it was the min/max, we'd need to re-scan to be perfect, 
                // but keeping them as "conservative bounds" is fine for performance.
                // Just ensuring max doesn't stay 1000 if we remove the only light at 1000.
            }

            chunk.dirty = true;
            // Mark neighboring chunks dirty if near border (for light propagation)
            markNeighborsDirtyIfNearBorder(x, z, localX, localZ);
            
            // Only mark lighting dirty if it actually affects lighting
            if (affectsLighting) {
                lightingDirty = true;
            }
            
            // Record block change for saving (only if not loading from save)
            if (recordChange) {
                saveManager.recordBlockChange(x, y, z, type);
            }
        }
        return changed;
    }
    
    /**
     * Get the block type at world coordinates.
     */
    /**
     * Get the block type at world coordinates.
     */
    public int getBlock(int worldX, int worldY, int worldZ) {
        int chunkX = Math.floorDiv(worldX, chunkSizeX);
        int chunkZ = Math.floorDiv(worldZ, chunkSizeZ);
        int localX = floorMod(worldX, chunkSizeX);
        int localZ = floorMod(worldZ, chunkSizeZ);
        
        Chunk chunk = getOrCreateChunk(chunkX, chunkZ);
        if (chunk != null && chunk.world != null) {
            return chunk.world.getBlock(localX, worldY, localZ);
        }
        return BlockWorld.BLOCK_AIR;
    }

    /**
     * Mark neighboring chunks dirty if the modified block is near a chunk border.
     * This ensures light propagation and face culling are recalculated across boundaries.
     */
    private void markNeighborsDirtyIfNearBorder(int worldX, int worldZ, int localX, int localZ) {
        int cx = Math.floorDiv(worldX, chunkSizeX);
        int cz = Math.floorDiv(worldZ, chunkSizeZ);

        // Check if at X borders (for face culling, only immediate neighbors matter)
        if (localX == 0) {
            Chunk neighbor = chunks.get(pack(cx - 1, cz));
            if (neighbor != null) neighbor.dirty = true;
        }
        if (localX == chunkSizeX - 1) {
            Chunk neighbor = chunks.get(pack(cx + 1, cz));
            if (neighbor != null) neighbor.dirty = true;
        }
        // Check if at Z borders
        if (localZ == 0) {
            Chunk neighbor = chunks.get(pack(cx, cz - 1));
            if (neighbor != null) neighbor.dirty = true;
        }
        if (localZ == chunkSizeZ - 1) {
            Chunk neighbor = chunks.get(pack(cx, cz + 1));
            if (neighbor != null) neighbor.dirty = true;
        }
        
        // Also check for light propagation (larger range)
        if (localX <= 14) {
            Chunk neighbor = chunks.get(pack(cx - 1, cz));
            if (neighbor != null) neighbor.dirty = true;
        }
        if (localX >= chunkSizeX - 15) {
            Chunk neighbor = chunks.get(pack(cx + 1, cz));
            if (neighbor != null) neighbor.dirty = true;
        }
        if (localZ <= 14) {
            Chunk neighbor = chunks.get(pack(cx, cz - 1));
            if (neighbor != null) neighbor.dirty = true;
        }
        if (localZ >= chunkSizeZ - 15) {
            Chunk neighbor = chunks.get(pack(cx, cz + 1));
            if (neighbor != null) neighbor.dirty = true;
        }
    }

    /**
     * Get the save manager for this world.
     */
    public WorldSaveManager getSaveManager() {
        return saveManager;
    }
    
    /**
     * Apply block changes from a loaded save.
     * This applies all block modifications without recording them again.
     */
    public void applyBlockChanges(java.util.List<WorldSaveManager.BlockChange> changes) {
        Set<Long> affectedChunks = new HashSet<>();
        
        for (WorldSaveManager.BlockChange change : changes) {
            // Get the chunk coordinates
            int cx = Math.floorDiv(change.x, chunkSizeX);
            int cz = Math.floorDiv(change.z, chunkSizeZ);
            long chunkKey = pack(cx, cz);
            
            // Ensure chunk exists
            Chunk chunk = chunks.get(chunkKey);
            if (chunk != null) {
                // Apply block change directly to the BlockWorld
                int localX = floorMod(change.x, chunkSizeX);
                int localZ = floorMod(change.z, chunkSizeZ);
                chunk.world.setBlock(localX, change.y, localZ, change.blockType);
                affectedChunks.add(chunkKey);
            }
        }
        
        // Force rebuild all affected chunks
        for (Long key : affectedChunks) {
            Chunk chunk = chunks.get(key);
            if (chunk != null) {
                // Cancel any pending build and force rebuild
                chunk.building = false;
                chunksBeingBuilt.remove(key);
                chunk.dirty = true;
                
                // CRITICAL: Reset light scanned flag so lighting system re-scans for light sources
                chunk.lightScanned = false;
            }
        }
        
        // Mark lighting dirty since blocks changed
        lightingDirty = true;
        
        com.badlogic.gdx.Gdx.app.log("ChunkManager", "Applied " + changes.size() + " block changes to " + affectedChunks.size() + " chunks");
    }

    public void dispose() {
        // Shutdown thread pool first
        threadPool.shutdown();
        chunksBeingBuilt.clear();
        
        for (Chunk chunk : chunks.values()) {
            chunk.dispose();
        }
        chunks.clear();
        for (Texture tex : vegetationTextures.values()) {
            tex.dispose();
        }
        vegetationTextures.clear();
        threadPool.shutdown();
        globalBlockLight.clear();
    }

    private Chunk getOrCreateChunkFromWorld(int worldX, int worldZ) {
        int cx = Math.floorDiv(worldX, chunkSizeX);
        int cz = Math.floorDiv(worldZ, chunkSizeZ);
        return getOrCreateChunk(cx, cz);
    }

    /**
     * Submit terrain generation to thread pool.
     * This runs the expensive terrain generation on background threads.
     */
    private void submitTerrainGeneration(Chunk chunk, int cx, int cz) {
        long key = pack(cx, cz);
        chunksBeingBuilt.add(key);
        
        // Submit terrain generation task
        threadPool.submitTask(new TerrainGenTask(chunk, cx, cz, terrainGenerator, 
            chunkSizeX, chunkSizeY, chunkSizeZ, this));
    }
    
    /**
     * Called by TerrainGenTask when terrain generation fails.
     * Must be called on main thread.
     */
    void onTerrainGenerationError(int cx, int cz) {
        long key = pack(cx, cz);
        chunksBeingBuilt.remove(key);
        Gdx.app.error("ChunkManager", "Failed to generate terrain for chunk [" + cx + "," + cz + "]");
    }
    
    /**
     * Called by TerrainGenTask when terrain generation completes.
     * Must be called on main thread.
     */
    void onTerrainGenerationComplete(Chunk chunk, int cx, int cz, int[][][] terrain) {
        long key = pack(cx, cz);
        
        // Apply terrain data to chunk
        chunk.world.setBlocks(terrain);
        
        // Generate trees (this is fast, can run on main thread)
        chunk.generateTrees();

        // APPLY SAVED MODIFICATIONS HERE
        // This ensures modifications are not overwritten by terrain or trees
        java.util.List<WorldSaveManager.BlockChange> changes = saveManager.getModificationsForChunk(cx, cz, chunkSizeX, chunkSizeZ);
        for (WorldSaveManager.BlockChange change : changes) {
            int localX = floorMod(change.x, chunkSizeX);
            int localZ = floorMod(change.z, chunkSizeZ);
            chunk.world.setBlock(localX, change.y, localZ, change.blockType);
        }
        
        // Scan for light sources AFTER applying modifications so light sources are detected
        collectLightSources(chunk, cx, cz);
        
        // Mark chunk for mesh building
        if (chunk.building) {
            chunk.dirtyDuringBuild = true;
        } else {
            chunk.dirty = true;
        }
        chunksBeingBuilt.remove(key);
        
        // Mark lighting dirty - new chunk may contain light sources
        lightingDirty = true;
        
        // Mark neighboring chunks dirty for cross-chunk face culling
        markNeighborChunksDirty(cx, cz);
    }
    
    private Chunk getOrCreateChunk(int cx, int cz) {
        long key = pack(cx, cz);
        Chunk chunk = chunks.get(key);
        if (chunk != null) return chunk;

        // Create empty chunk immediately to prevent duplicate creation
        BlockWorld world = new BlockWorld(chunkSizeX, chunkSizeY, chunkSizeZ, blockSize, atlas, tilesPerRow);
        world.setCullFaces(cullFaces);
        world.setForceEmissive(forceEmissive);
        world.setFlipV(flipV);
        world.setAmbientFloor(ambientFloor);
        
        Chunk newChunk = new Chunk(cx, cz, world, blockSize, chunkSizeX, chunkSizeZ, chunkSizeY, terrainGenerator);
        chunks.put(key, newChunk);
        
        // Submit terrain generation to thread pool
        submitTerrainGeneration(newChunk, cx, cz);
        
        return newChunk;
    }
    
    /**
     * Mark all adjacent chunks as dirty so they rebuild with proper cross-chunk culling.
     */
    private void markNeighborChunksDirty(int cx, int cz) {
        Chunk neighbor;
        neighbor = chunks.get(pack(cx - 1, cz));
        if (neighbor != null) neighbor.dirty = true;
        neighbor = chunks.get(pack(cx + 1, cz));
        if (neighbor != null) neighbor.dirty = true;
        neighbor = chunks.get(pack(cx, cz - 1));
        if (neighbor != null) neighbor.dirty = true;
        neighbor = chunks.get(pack(cx, cz + 1));
        if (neighbor != null) neighbor.dirty = true;
    }
    
    /**
     * Get the biome tint at a world position (for sky tinting, etc.)
     */
    public com.badlogic.gdx.graphics.Color getBiomeTintAt(float worldX, float worldZ) {
        int bx = (int) Math.floor(worldX / blockSize);
        int bz = (int) Math.floor(worldZ / blockSize);
        float temperature = terrainGenerator.getTemperature(bx, bz);
        float humidity = terrainGenerator.getHumidity(bx, bz);
        return TerrainGenerator.computeBiomeTint(temperature, humidity);
    }
    
    /**
     * Get temperature at a world position (0.0 = cold, 1.0 = hot).
     */
    public float getTemperatureAt(float worldX, float worldZ) {
        int bx = (int) Math.floor(worldX / blockSize);
        int bz = (int) Math.floor(worldZ / blockSize);
        return terrainGenerator.getTemperature(bx, bz);
    }
    
    /**
     * Get humidity at a world position (0.0 = dry, 1.0 = wet).
     */
    public float getHumidityAt(float worldX, float worldZ) {
        int bx = (int) Math.floor(worldX / blockSize);
        int bz = (int) Math.floor(worldZ / blockSize);
        return terrainGenerator.getHumidity(bx, bz);
    }
    
    
    /**
     * Get the player's world position (approximate, for water rendering).
     */
    public com.badlogic.gdx.math.Vector3 getPlayerPosition() {
        // Return camera position if available, otherwise center
        return new com.badlogic.gdx.math.Vector3(0, 0, 0);
    }

    private static long pack(int cx, int cz) {
        return (((long) cx) << 32) ^ (cz & 0xffffffffL);
    }

    private static int floorMod(int x, int m) {
        int r = x % m;
        return r < 0 ? r + m : r;
    }
    
    /**
     * Update occlusion culling system (periodically).
     * Uses ray casting to determine which chunks are hidden behind other chunks.
     */
    private void updateOcclusionCulling(int playerChunkX, int playerChunkZ) {
        // Disabled for now due to visual artifacts
        occludedChunks.clear();
        return;
    }
    
    /**
     * Test if a chunk is occluded by casting rays from camera to chunk corners.
     */
    private boolean isChunkOccluded(Chunk chunk, Vector3 cameraPos) {
        // Calculate chunk center and corners
        float chunkCenterX = chunk.cx * chunkSizeX * blockSize + (chunkSizeX * blockSize * 0.5f);
        float chunkCenterZ = chunk.cz * chunkSizeZ * blockSize + (chunkSizeZ * blockSize * 0.5f);
        float chunkTopY = chunkSizeY * blockSize * 0.8f; // Test at 80% of chunk height
        
        // Test multiple rays to different parts of the chunk
        float[][] testPoints = {
            {chunkCenterX, chunkTopY, chunkCenterZ}, // Center
            {chunkCenterX - chunkSizeX * blockSize * 0.3f, chunkTopY, chunkCenterZ - chunkSizeZ * blockSize * 0.3f}, // Corner
            {chunkCenterX + chunkSizeX * blockSize * 0.3f, chunkTopY, chunkCenterZ + chunkSizeZ * blockSize * 0.3f}, // Opposite corner
        };
        
        int occludedRays = 0;
        int totalRays = testPoints.length;
        
        for (float[] point : testPoints) {
            if (isRayOccluded(cameraPos.x, cameraPos.y, cameraPos.z, point[0], point[1], point[2])) {
                occludedRays++;
            }
        }
        
        // Chunk is considered occluded if majority of rays are blocked
        return occludedRays > totalRays * 0.6f; // 60% threshold
    }
    
    /**
     * Test if a ray from start to end is occluded by solid blocks.
     */
    private boolean isRayOccluded(float startX, float startY, float startZ, 
                                float endX, float endY, float endZ) {
        float dx = endX - startX;
        float dy = endY - startY;
        float dz = endZ - startZ;
        float distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        
        // Skip very short rays
        if (distance < blockSize * 2) return false;
        
        // Normalize direction
        dx /= distance;
        dy /= distance;
        dz /= distance;
        
        // Step along the ray
        float stepSize = blockSize * 0.5f;
        int steps = (int) (distance / stepSize);
        
        for (int i = 1; i < steps; i++) {
            float t = (i * stepSize) / distance;
            float x = startX + dx * distance * t;
            float y = startY + dy * distance * t;
            float z = startZ + dz * distance * t;
            
            // Check if this point is inside a solid block
            int bx = (int) Math.floor(x / blockSize);
            int by = (int) Math.floor(y / blockSize);
            int bz = (int) Math.floor(z / blockSize);
            
            if (isSolid(bx, by, bz)) {
                return true; // Ray is blocked
            }
        }
        
        return false; // Ray reached destination
    }
    
    /**
     * Get occlusion culling statistics for debugging.
     */
    public int getOccludedChunksCount() {
        return occludedChunks.size();
    }

    public static class Chunk {
        final int cx;
        final int cz;
        final BlockWorld world;
        final float blockSize;
        final int sizeX;
        final int sizeZ;
        final int sizeY;
        final TerrainGenerator terrainGen;
        final Random random;
        boolean dirty = true;
        boolean building = false; // True while async build is in progress
        boolean dirtyDuringBuild = false; // Track if rebuild is needed again
        
        // Lighting optimization
        boolean lightScanned = false;
        int minCachedLightY = 1000;
        int maxCachedLightY = -1;
        final Set<Long> cachedLightSources = new HashSet<>();
        Array<Model> models = new Array<>();
        Array<ModelInstance> instances = new Array<>();
        
        // Transparent rendering (water, glass)
        Array<Model> transparentModels = new Array<>();
        Array<ModelInstance> transparentInstances = new Array<>();
        
        // Mesh caching system
        private long meshVersion = 0; // Increment when chunk changes
        private long cachedMeshVersion = -1; // Version of cached mesh
        private ChunkMeshData cachedMeshData = null; // Cached mesh data
        private boolean meshCacheValid = false;

        Chunk(int cx, int cz, BlockWorld world, float blockSize, int sizeX, int sizeZ, int sizeY, TerrainGenerator terrainGen) {
            this.cx = cx;
            this.cz = cz;
            this.world = world;
            this.blockSize = blockSize;
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
            this.sizeY = sizeY;
            this.terrainGen = terrainGen;
            // Use seed based on chunk coords for consistent tree placement
            this.random = new Random(terrainGen.getSeed() ^ (cx * 73428767L) ^ (cz * 912931L));
        }

        void generateTrees() {
            int spacing = 8;  // Slightly more spread out
            float chance = 0.25f;  // Less common trees
            for (int x = 3; x < sizeX - 3; x += spacing) {
                for (int z = 3; z < sizeZ - 3; z += spacing) {
                    // Add some randomness to exact position
                    int offsetX = random.nextInt(3) - 1;
                    int offsetZ = random.nextInt(3) - 1;
                    int treeX = x + offsetX;
                    int treeZ = z + offsetZ;
                    
                    if (treeX < 2 || treeX >= sizeX - 2 || treeZ < 2 || treeZ >= sizeZ - 2) continue;
                    if (random.nextFloat() > chance) continue;

                    int worldX = cx * sizeX + treeX;
                    int worldZ = cz * sizeZ + treeZ;
                    Biome biome = terrainGen.getBiome(worldX, worldZ);
                    if (biome == Biome.DESERT || biome == Biome.TUNDRA) continue;
                    
                    int surfaceY = findSurfaceY(treeX, treeZ);
                    if (surfaceY < 0 || surfaceY >= sizeY - 8) continue; // Need room for tree
                    
                    // Only place trees on relatively flat ground
                    int neighborHeight = findSurfaceY(treeX + 1, treeZ);
                    if (Math.abs(neighborHeight - surfaceY) > 2) continue;
                    
                    generateTree(treeX, surfaceY + 1, treeZ);
                }
            }
        }

        int findSurfaceY(int x, int z) {
            for (int y = sizeY - 1; y >= 0; y--) {
                if (world.isSolid(x, y, z) && (y >= sizeY - 1 || !world.isSolid(x, y + 1, z))) {
                    return y;
                }
            }
            return -1;
        }

        void generateTree(int x, int y, int z) {
            int height = 4 + random.nextInt(3);
            for (int i = 0; i < height; i++) {
                if (y + i < sizeY) {
                    world.setBlock(x, y + i, z, BlockWorld.BLOCK_WOOD);
                }
            }

            int leafStart = y + height - 2;
            for (int lx = -2; lx <= 2; lx++) {
                for (int ly = 0; ly <= 3; ly++) {
                    for (int lz = -2; lz <= 2; lz++) {
                        if (Math.abs(lx) + Math.abs(ly) + Math.abs(lz) < 5) {
                            int bx = x + lx;
                            int by = leafStart + ly;
                            int bz = z + lz;
                            if (world.isInBounds(bx, by, bz) && !world.isSolid(bx, by, bz)) {
                                world.setBlock(bx, by, bz, BlockWorld.BLOCK_LEAVES);
                            }
                        }
                    }
                }
            }
        }

        void rebuildIfDirty(int[][][] blockLight, ChunkManager manager) {
            if (!dirty) return;
            
            // Check if we have valid cached mesh data
            if (meshCacheValid && cachedMeshVersion == meshVersion) {
                // Use cached mesh data
                disposeModels();
                rebuildFromCachedMesh();
                dirty = false;
                return;
            }
            
            disposeModels();
            
            // Set up neighbor provider for cross-chunk face culling
            final int chunkX = cx;
            final int chunkZ = cz;
            world.setNeighborProvider((localX, localY, localZ) -> {
                // Convert local coords to world coords
                int worldX = chunkX * sizeX + localX;
                int worldZ = chunkZ * sizeZ + localZ;
                // Use ChunkManager's isSolid which handles cross-chunk lookups
                return manager.isSolid(worldX, localY, worldZ);
            });
            
            models = world.buildCulledModels(blockLight);
            instances = new Array<>(models.size);
            float originX = cx * sizeX * blockSize;
            float originZ = cz * sizeZ * blockSize;
            for (Model model : models) {
                ModelInstance instance = new ModelInstance(model);
                instance.transform.setToTranslation(originX, 0f, originZ);
                instances.add(instance);
            }
            dirty = false;
        }
        
        /**
         * Rebuild chunk from cached mesh data.
         */
        private void rebuildFromCachedMesh() {
            if (cachedMeshData == null) return;
            
            models = cachedMeshData.buildModels();
            instances = new Array<>(models.size);
            float originX = cx * sizeX * blockSize;
            float originZ = cz * sizeZ * blockSize;
            for (Model model : models) {
                ModelInstance instance = new ModelInstance(model);
                instance.transform.setToTranslation(originX, 0f, originZ);
                instances.add(instance);
            }
        }
        
        /**
         * Cache mesh data for future use.
         */
        void cacheMeshData(ChunkMeshData meshData) {
            this.cachedMeshData = meshData;
            this.cachedMeshVersion = meshVersion;
            this.meshCacheValid = true;
        }
        
        /**
         * Increment mesh version when chunk changes.
         */
        void incrementMeshVersion() {
            meshVersion++;
            meshCacheValid = false; // Invalidate cache
        }
        
        /**
         * Check if mesh cache is valid.
         */
        boolean isMeshCacheValid() {
            return meshCacheValid && cachedMeshVersion == meshVersion;
        }

        void dispose() {
            disposeModels();
        }

        void disposeModels() {
            for (Model model : models) {
                model.dispose();
            }
            models.clear();
            instances.clear();
            
            // Also dispose transparent models
            for (Model model : transparentModels) {
                model.dispose();
            }
            transparentModels.clear();
            transparentInstances.clear();
        }
    }
}
