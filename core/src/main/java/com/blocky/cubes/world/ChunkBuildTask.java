package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.render.AmbientOcclusionConfig;
import java.util.concurrent.Callable;

/**
 * A task that builds chunk mesh data on a background thread.
 *
 * This separates the CPU-intensive mesh calculation from the GPU operations,
 * allowing chunk building to happen in parallel on multiple cores.
 *
 * The result (ChunkMeshData) is then consumed on the main thread to create
 * the actual OpenGL mesh.
 */
public class ChunkBuildTask implements Callable<ChunkBuildTask.Result> {

    /**
     * Result of the chunk build task.
     */
    public static class Result {

        public final int chunkX;
        public final int chunkZ;
        public final ChunkMeshData meshData;
        public final long buildTimeNanos;
        public final OptimizedMeshBuilder.OptimizationStats optimizationStats;

        public Result(
            int chunkX,
            int chunkZ,
            ChunkMeshData meshData,
            long buildTimeNanos,
            OptimizedMeshBuilder.OptimizationStats optimizationStats
        ) {
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.meshData = meshData;
            this.buildTimeNanos = buildTimeNanos;
            this.optimizationStats = optimizationStats;
        }
    }

    // Chunk info
    private final int chunkX;
    private final int chunkZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final float blockSize;

    // Block data (copy for thread safety)
    private final int[][][] blocks;
    private final int[][][] blockLight;

    // Settings
    private final boolean cullFaces;
    private final boolean flipV;
    private final float ambientFloor;
    private final int tilesPerRow;
    private final Color biomeTint;
    // Global sky light multiplier (0-1) applied from day/night cycle
    private final float globalSkyLight;

    // Neighbor data for cross-chunk culling
    private final int[] neighborXPos; // Block types at x=sizeX (from +X neighbor)
    private final int[] neighborXNeg; // Block types at x=-1 (from -X neighbor)
    private final int[] neighborZPos; // Block types at z=sizeZ (from +Z neighbor)
    private final int[] neighborZNeg; // Block types at z=-1 (from -Z neighbor)

    public ChunkBuildTask(
        int chunkX,
        int chunkZ,
        int sizeX,
        int sizeY,
        int sizeZ,
        float blockSize,
        int[][][] blocks,
        int[][][] blockLight,
        boolean cullFaces,
        boolean flipV,
        float ambientFloor,
        int tilesPerRow,
        Color biomeTint,
        int[] neighborXPos,
        int[] neighborXNeg,
        int[] neighborZPos,
        int[] neighborZNeg,
        float globalSkyLight
    ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.blockSize = blockSize;
        this.blocks = blocks;
        this.blockLight = blockLight;
        this.cullFaces = cullFaces;
        this.flipV = flipV;
        this.ambientFloor = ambientFloor;
        this.tilesPerRow = tilesPerRow;
        this.biomeTint = new Color(biomeTint);
        this.neighborXPos = neighborXPos;
        this.neighborXNeg = neighborXNeg;
        this.neighborZPos = neighborZPos;
        this.neighborZNeg = neighborZNeg;
        this.globalSkyLight = globalSkyLight;
    }

    @Override
    public Result call() {
        long startTime = System.nanoTime();

        // Use original mesh building (greedy meshing disabled for debugging)
        ChunkMeshData meshData = new ChunkMeshData(chunkX, chunkZ);
        int[][][] skyLight = computeSkyLight();

        // Fix: Compute block light if global light data is not available
        int[][][] actualBlockLight = blockLight;
        if (actualBlockLight == null) {
            actualBlockLight = computeBlockLight();
        }

        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    int blockType = blocks[x][y][z];
                    if (blockType == BlockWorld.BLOCK_AIR) continue;

                    float[] uv = getUVForBlock(blockType);
                    float minX = x * blockSize;
                    float minY = y * blockSize;
                    float minZ = z * blockSize;
                    float maxX = minX + blockSize;
                    float maxY = minY + blockSize;
                    float maxZ = minZ + blockSize;

                    // Handle vegetation (X-shape)
                    if (BlockWorld.isVegetation(blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y,
                            z,
                            blockType
                        );
                        addVegetationX(meshData, x, y, z, blockType, lightInfo);
                        continue; // Skip normal cube faces
                    }

                    // Handle water blocks (add to transparent mesh)
                    if (BlockWorld.isWater(blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y,
                            z,
                            blockType
                        );

                        // +X face (only render if not adjacent to water)
                        if (!cullFaces || !shouldCullWaterFace(x + 1, y, z)) {
                            float[] ao = computeAO(x, y, z, 1, 0, 0);
                            addWaterFace(
                                meshData,
                                uv,
                                maxX,
                                minY,
                                minZ,
                                maxX,
                                maxY,
                                minZ,
                                maxX,
                                maxY,
                                maxZ,
                                maxX,
                                minY,
                                maxZ,
                                1f,
                                0f,
                                0f,
                                lightInfo,
                                ao
                            );
                        }

                        // -X face
                        if (!cullFaces || !shouldCullWaterFace(x - 1, y, z)) {
                            float[] ao = computeAO(x, y, z, -1, 0, 0);
                            addWaterFace(
                                meshData,
                                uv,
                                minX,
                                minY,
                                maxZ,
                                minX,
                                maxY,
                                maxZ,
                                minX,
                                maxY,
                                minZ,
                                minX,
                                minY,
                                minZ,
                                -1f,
                                0f,
                                0f,
                                lightInfo,
                                ao
                            );
                        }

                        // +Y face (top of water)
                        if (!cullFaces || !shouldCullWaterFace(x, y + 1, z)) {
                            float[] ao = computeAO(x, y, z, 0, 1, 0);
                            addWaterFace(
                                meshData,
                                uv,
                                minX,
                                maxY,
                                maxZ,
                                maxX,
                                maxY,
                                maxZ,
                                maxX,
                                maxY,
                                minZ,
                                minX,
                                maxY,
                                minZ,
                                0f,
                                1f,
                                0f,
                                lightInfo,
                                ao
                            );
                        }

                        // -Y face (bottom of water)
                        if (!cullFaces || !shouldCullWaterFace(x, y - 1, z)) {
                            float[] ao = computeAO(x, y, z, 0, -1, 0);
                            addWaterFace(
                                meshData,
                                uv,
                                minX,
                                minY,
                                minZ,
                                maxX,
                                minY,
                                minZ,
                                maxX,
                                minY,
                                maxZ,
                                minX,
                                minY,
                                maxZ,
                                0f,
                                -1f,
                                0f,
                                lightInfo,
                                ao
                            );
                        }

                        // +Z face
                        if (!cullFaces || !shouldCullWaterFace(x, y, z + 1)) {
                            float[] ao = computeAO(x, y, z, 0, 0, 1);
                            addWaterFace(
                                meshData,
                                uv,
                                maxX,
                                minY,
                                maxZ,
                                maxX,
                                maxY,
                                maxZ,
                                minX,
                                maxY,
                                maxZ,
                                minX,
                                minY,
                                maxZ,
                                0f,
                                0f,
                                1f,
                                lightInfo,
                                ao
                            );
                        }

                        // -Z face
                        if (!cullFaces || !shouldCullWaterFace(x, y, z - 1)) {
                            float[] ao = computeAO(x, y, z, 0, 0, -1);
                            addWaterFace(
                                meshData,
                                uv,
                                minX,
                                minY,
                                minZ,
                                minX,
                                maxY,
                                minZ,
                                maxX,
                                maxY,
                                minZ,
                                maxX,
                                minY,
                                minZ,
                                0f,
                                0f,
                                -1f,
                                lightInfo,
                                ao
                            );
                        }

                        continue; // Skip normal opaque face building
                    }

                    // Handle leaves (add to transparent mesh with custom culling)
                    if (blockType == BlockWorld.BLOCK_LEAVES) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y,
                            z,
                            blockType
                        );

                        // +X
                        if (
                            !cullFaces ||
                            !shouldCullFace(x + 1, y, z, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, 1, 0, 0);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                maxX,
                                minY,
                                minZ,
                                maxX,
                                maxY,
                                minZ,
                                maxX,
                                maxY,
                                maxZ,
                                maxX,
                                minY,
                                maxZ,
                                1,
                                0,
                                0,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        // -X
                        if (
                            !cullFaces ||
                            !shouldCullFace(x - 1, y, z, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, -1, 0, 0);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                minX,
                                minY,
                                maxZ,
                                minX,
                                maxY,
                                maxZ,
                                minX,
                                maxY,
                                minZ,
                                minX,
                                minY,
                                minZ,
                                -1,
                                0,
                                0,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        // +Y
                        if (
                            !cullFaces ||
                            !shouldCullFace(x, y + 1, z, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, 0, 1, 0);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                minX,
                                maxY,
                                maxZ,
                                maxX,
                                maxY,
                                maxZ,
                                maxX,
                                maxY,
                                minZ,
                                minX,
                                maxY,
                                minZ,
                                0,
                                1,
                                0,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        // -Y
                        if (
                            !cullFaces ||
                            !shouldCullFace(x, y - 1, z, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, 0, -1, 0);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                minX,
                                minY,
                                minZ,
                                maxX,
                                minY,
                                minZ,
                                maxX,
                                minY,
                                maxZ,
                                minX,
                                minY,
                                maxZ,
                                0,
                                -1,
                                0,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        // +Z
                        if (
                            !cullFaces ||
                            !shouldCullFace(x, y, z + 1, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, 0, 0, 1);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                maxX,
                                minY,
                                maxZ,
                                maxX,
                                maxY,
                                maxZ,
                                minX,
                                maxY,
                                maxZ,
                                minX,
                                minY,
                                maxZ,
                                0,
                                0,
                                1,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        // -Z
                        if (
                            !cullFaces ||
                            !shouldCullFace(x, y, z - 1, blockType)
                        ) {
                            float[] ao = computeAO(x, y, z, 0, 0, -1);
                            addFaceWithMaterial(
                                meshData,
                                uv,
                                minX,
                                minY,
                                minZ,
                                minX,
                                maxY,
                                minZ,
                                maxX,
                                maxY,
                                minZ,
                                maxX,
                                minY,
                                minZ,
                                0,
                                0,
                                -1,
                                lightInfo,
                                ao,
                                blockType,
                                ChunkMeshData.MAT_LEAVES
                            );
                        }
                        continue;
                    }

                    // Use original face building (not greedy meshing)
                    // Note: We calculate light info PER FACE based on the neighbor position
                    // This ensures opaque blocks are lit by the air next to them

                    // +X face
                    if (!cullFaces || !shouldCullFace(x + 1, y, z, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x + 1,
                            y,
                            z,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, 1, 0, 0);
                        addFace(
                            meshData,
                            uv,
                            maxX,
                            minY,
                            minZ,
                            maxX,
                            maxY,
                            minZ,
                            maxX,
                            maxY,
                            maxZ,
                            maxX,
                            minY,
                            maxZ,
                            1f,
                            0f,
                            0f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }

                    // -X face
                    if (!cullFaces || !shouldCullFace(x - 1, y, z, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x - 1,
                            y,
                            z,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, -1, 0, 0);
                        addFace(
                            meshData,
                            uv,
                            minX,
                            minY,
                            maxZ,
                            minX,
                            maxY,
                            maxZ,
                            minX,
                            maxY,
                            minZ,
                            minX,
                            minY,
                            minZ,
                            -1f,
                            0f,
                            0f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }

                    // +Y face
                    if (!cullFaces || !shouldCullFace(x, y + 1, z, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y + 1,
                            z,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, 0, 1, 0);
                        addFace(
                            meshData,
                            uv,
                            minX,
                            maxY,
                            maxZ,
                            maxX,
                            maxY,
                            maxZ,
                            maxX,
                            maxY,
                            minZ,
                            minX,
                            maxY,
                            minZ,
                            0f,
                            1f,
                            0f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }

                    // -Y face
                    if (!cullFaces || !shouldCullFace(x, y - 1, z, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y - 1,
                            z,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, 0, -1, 0);
                        addFace(
                            meshData,
                            uv,
                            minX,
                            minY,
                            minZ,
                            maxX,
                            minY,
                            minZ,
                            maxX,
                            minY,
                            maxZ,
                            minX,
                            minY,
                            maxZ,
                            0f,
                            -1f,
                            0f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }

                    // +Z face
                    if (!cullFaces || !shouldCullFace(x, y, z + 1, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y,
                            z + 1,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, 0, 0, 1);
                        addFace(
                            meshData,
                            uv,
                            maxX,
                            minY,
                            maxZ,
                            maxX,
                            maxY,
                            maxZ,
                            minX,
                            maxY,
                            maxZ,
                            minX,
                            minY,
                            maxZ,
                            0f,
                            0f,
                            1f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }

                    // -Z face
                    if (!cullFaces || !shouldCullFace(x, y, z - 1, blockType)) {
                        LightInfo lightInfo = getLightInfo(
                            skyLight,
                            actualBlockLight,
                            x,
                            y,
                            z - 1,
                            blockType
                        );
                        float[] ao = computeAO(x, y, z, 0, 0, -1);
                        addFace(
                            meshData,
                            uv,
                            minX,
                            minY,
                            minZ,
                            minX,
                            maxY,
                            minZ,
                            maxX,
                            maxY,
                            minZ,
                            maxX,
                            minY,
                            minZ,
                            0f,
                            0f,
                            -1f,
                            lightInfo,
                            ao,
                            blockType
                        );
                    }
                }
            }
        }

        long buildTimeNanos = System.nanoTime() - startTime;
        return new Result(chunkX, chunkZ, meshData, buildTimeNanos, null); // No optimization stats
    }

    /**
     * Add a face to the optimized mesh builder.
     */
    private void addOptimizedFace(
        OptimizedMeshBuilder builder,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        float x3,
        float y3,
        float z3,
        float x4,
        float y4,
        float z4,
        float nx,
        float ny,
        float nz,
        LightInfo lightInfo,
        float[] ao,
        int blockType
    ) {
        float[] uv = getUVForBlock(blockType);

        // Calculate colors with ambient occlusion
        float l1 = Math.max(0f, Math.min(1f, lightInfo.light * ao[0]));
        float l2 = Math.max(0f, Math.min(1f, lightInfo.light * ao[1]));
        float l3 = Math.max(0f, Math.min(1f, lightInfo.light * ao[2]));
        float l4 = Math.max(0f, Math.min(1f, lightInfo.light * ao[3]));

        float tintR = 1f,
            tintG = 1f,
            tintB = 1f;
        // Apply biome tint only to natural leaves (BLOCK_LEAVES), not short grass (vegetation)
        if (
            blockType == BlockWorld.BLOCK_GRASS_TERRAIN ||
            blockType == BlockWorld.BLOCK_LEAVES
        ) {
            tintR = biomeTint.r;
            tintG = biomeTint.g;
            tintB = biomeTint.b;

            // Boost leaf brightness specifically since their texture is grayscale
            if (blockType == BlockWorld.BLOCK_LEAVES) {
                float boost = 2.0f; // Much brighter for Minecraft Alpha style
                tintR = Math.min(1f, tintR * boost);
                tintG = Math.min(1f, tintG * boost);
                tintB = Math.min(1f, tintB * boost);
            }
        }

        Color c1 = new Color(
            l1 * tintR,
            l1 * tintG,
            l1 * tintB,
            lightInfo.mask
        );
        Color c2 = new Color(
            l2 * tintR,
            l2 * tintG,
            l2 * tintB,
            lightInfo.mask
        );
        Color c3 = new Color(
            l3 * tintR,
            l3 * tintG,
            l3 * tintB,
            lightInfo.mask
        );
        Color c4 = new Color(
            l4 * tintR,
            l4 * tintG,
            l4 * tintB,
            lightInfo.mask
        );

        builder.addFace(
            x1,
            y1,
            z1,
            x2,
            y2,
            z2,
            x3,
            y3,
            z3,
            x4,
            y4,
            z4,
            nx,
            ny,
            nz,
            c1,
            c2,
            c3,
            c4,
            uv[0],
            uv[1],
            uv[2],
            uv[3],
            blockType,
            lightInfo.mask
        );
    }

    /**
     * Check if a block is solid (including cross-chunk neighbors).
     */
    private boolean isSolid(int x, int y, int z) {
        if (y < 0) return true;
        if (y >= sizeY) return false;

        // Within chunk bounds
        if (x >= 0 && x < sizeX && z >= 0 && z < sizeZ) {
            int type = blocks[x][y][z];
            return (
                type != BlockWorld.BLOCK_AIR && !BlockWorld.isVegetation(type)
            );
        }

        // Check neighbor chunks
        if (x >= sizeX && neighborXPos != null) {
            int idx = y * sizeZ + z;
            if (idx >= 0 && idx < neighborXPos.length) {
                int type = neighborXPos[idx];
                return (
                    type != BlockWorld.BLOCK_AIR &&
                    !BlockWorld.isVegetation(type)
                );
            }
        }
        if (x < 0 && neighborXNeg != null) {
            int idx = y * sizeZ + z;
            if (idx >= 0 && idx < neighborXNeg.length) {
                int type = neighborXNeg[idx];
                return (
                    type != BlockWorld.BLOCK_AIR &&
                    !BlockWorld.isVegetation(type)
                );
            }
        }
        if (z >= sizeZ && neighborZPos != null) {
            int idx = y * sizeX + x;
            if (idx >= 0 && idx < neighborZPos.length) {
                int type = neighborZPos[idx];
                return (
                    type != BlockWorld.BLOCK_AIR &&
                    !BlockWorld.isVegetation(type)
                );
            }
        }
        if (z < 0 && neighborZNeg != null) {
            int idx = y * sizeX + x;
            if (idx >= 0 && idx < neighborZNeg.length) {
                int type = neighborZNeg[idx];
                return (
                    type != BlockWorld.BLOCK_AIR &&
                    !BlockWorld.isVegetation(type)
                );
            }
        }

        return false;
    }

    /**
     * Smart culling for faces: implements Minecraft-style glass rendering.
     *
     * Glass blocks: Render only to air (backface culling handles camera angle)
     *   - Glass to air → visible (rendered, backface culling hides back faces)
     *   - Glass to glass → culled (optimization - interior face not needed)
     *   - Glass to solid blocks → culled (no x-ray vision through solid)
     *
     * Solid blocks: Normal culling, but always render to glass
     *   - Solid to air → visible
     *   - Solid to glass → visible (you see solid through glass)
     *   - Solid to solid → culled (optimization)
     *
     * Backface culling in the renderer handles visibility based on camera angle.
     */
    private boolean shouldCullFace(int x, int y, int z, int blockType) {
        int adjacentBlockType = getBlockTypeAt(x, y, z);

        // For glass blocks: only render to air (cull glass-to-glass and glass-to-solid)
        // Backface culling handles camera angle visibility
        if (blockType == BlockWorld.BLOCK_GLASS) {
            return adjacentBlockType != BlockWorld.BLOCK_AIR; // Only render to air, cull everything else
        }

        // For solid blocks: don't cull if adjacent to glass or leaves (render the solid face)
        if (
            adjacentBlockType == BlockWorld.BLOCK_GLASS ||
            adjacentBlockType == BlockWorld.BLOCK_LEAVES
        ) {
            return false; // Always render to glass/leaves
        }

        // For leaves: only cull against other leaves
        if (blockType == BlockWorld.BLOCK_LEAVES) {
            return adjacentBlockType == BlockWorld.BLOCK_LEAVES;
        }

        // Normal culling: cull if adjacent block is solid (not air)
        // CRITICAL FIX: Vegetation and Water are "non-solid" for culling purposes.
        // We MUST NOT cull opaque faces against these.
        if (
            BlockWorld.isVegetation(adjacentBlockType) ||
            adjacentBlockType == BlockWorld.BLOCK_WATER
        ) {
            return false; // Never cull against vegetation or water (opaque blocks should show through)
        }

        return adjacentBlockType != BlockWorld.BLOCK_AIR;
    }

    /**
     * Culling for water faces:
     *   - Water to water → culled (hide internal faces)
     *   - Water to solid → culled (solid occludes water)
     *   - Water to air → visible (surface of water)
     *   - Water to glass → visible (see water through glass)
     */
    private boolean shouldCullWaterFace(int x, int y, int z) {
        int adjacentBlockType = getBlockTypeAt(x, y, z);

        // Water-to-water: cull internal faces
        if (adjacentBlockType == BlockWorld.BLOCK_WATER) {
            return true;
        }

        // Water-to-air: always render (water surface)
        if (
            adjacentBlockType == BlockWorld.BLOCK_AIR ||
            BlockWorld.isVegetation(adjacentBlockType)
        ) {
            return false;
        }

        // Water-to-glass: always render (see water through glass)
        if (adjacentBlockType == BlockWorld.BLOCK_GLASS) {
            return false;
        }

        // Water-to-solid: cull (solid blocks occlude water from that side)
        return true;
    }

    /**
     * Get the block type at the given coordinates (including cross-chunk neighbors).
     */
    private int getBlockTypeAt(int x, int y, int z) {
        if (y < 0) return BlockWorld.BLOCK_DIRT; // Cull bottom faces
        if (y >= sizeY) return BlockWorld.BLOCK_AIR;

        // Within chunk bounds
        if (x >= 0 && x < sizeX && z >= 0 && z < sizeZ) {
            return blocks[x][y][z];
        }

        // Check neighbor chunks
        if (x >= sizeX && neighborXPos != null) {
            int idx = y * sizeZ + z;
            if (idx >= 0 && idx < neighborXPos.length) {
                return neighborXPos[idx];
            }
        }
        if (x < 0 && neighborXNeg != null) {
            int idx = y * sizeZ + z;
            if (idx >= 0 && idx < neighborXNeg.length) {
                return neighborXNeg[idx];
            }
        }
        if (z >= sizeZ && neighborZPos != null) {
            int idx = y * sizeX + x;
            if (idx >= 0 && idx < neighborZPos.length) {
                return neighborZPos[idx];
            }
        }
        if (z < 0 && neighborZNeg != null) {
            int idx = y * sizeX + x;
            if (idx >= 0 && idx < neighborZNeg.length) {
                return neighborZNeg[idx];
            }
        }

        return BlockWorld.BLOCK_AIR;
    }

    private boolean isOpaqueForLight(int x, int y, int z) {
        if (
            x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ
        ) return false;
        int block = blocks[x][y][z];
        // Glass, water, and light sources are transparent for light
        return (
            block != BlockWorld.BLOCK_AIR &&
            block != BlockWorld.BLOCK_LIGHT_SOURCE &&
            block != BlockWorld.BLOCK_GLASS &&
            block != BlockWorld.BLOCK_WATER &&
            !BlockWorld.isVegetation(block)
        );
    }

    private int[][][] computeSkyLight() {
        int[][][] light = new int[sizeX][sizeY][sizeZ];
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                int level = 15;
                for (int y = sizeY - 1; y >= 0; y--) {
                    if (isOpaqueForLight(x, y, z)) {
                        level = 0;
                        light[x][y][z] = 0;
                    } else {
                        light[x][y][z] = level;
                    }
                }
            }
        }
        return light;
    }

    private float[] getUVForBlock(int blockType) {
        int tileX = 0,
            tileY = 0;
        if (blockType == BlockWorld.BLOCK_WOOD) {
            tileX = 1;
        } else if (blockType == BlockWorld.BLOCK_LEAVES) {
            tileX = 11;
        }
        // Grayscale transparent leaves
        else if (blockType == BlockWorld.BLOCK_GRASS_TERRAIN) {
            tileX = 3;
        } else if (blockType == BlockWorld.BLOCK_GLASS) {
            tileX = 4;
        } else if (blockType == BlockWorld.BLOCK_SAND) {
            tileX = 5;
        } else if (blockType == BlockWorld.BLOCK_SNOW) {
            tileX = 10;
        } else if (blockType == BlockWorld.BLOCK_WATER) {
            // Animated water - cycle through 4 frames
            tileX = 6; // Base water tile (will be handled by time in BlockWorld)
        }

        float tileSize = 1f / tilesPerRow;
        float u0 = tileX * tileSize;
        float u1 = u0 + tileSize;
        float v0, v1;
        if (flipV) {
            v0 = 1f - (tileY + 1) * tileSize;
            v1 = v0 + tileSize;
        } else {
            v0 = tileY * tileSize;
            v1 = v0 + tileSize;
        }
        return new float[] { u0, v0, u1, v1 };
    }

    /**
     * Advanced ambient occlusion calculation with:
     * - Multiple distance samples for better gradients
     * - Smooth falloff curve
     * - Edge detection for enhanced contrast
     * - Physically-based darkening
     * - Configurable quality presets
     */
    private float[] computeAO(int bx, int by, int bz, int nx, int ny, int nz) {
        int t1x, t1y, t1z, t2x, t2y, t2z;
        if (nx != 0) {
            t1x = 0;
            t1y = 1;
            t1z = 0;
            t2x = 0;
            t2y = 0;
            t2z = 1;
        } else if (ny != 0) {
            t1x = 1;
            t1y = 0;
            t1z = 0;
            t2x = 0;
            t2y = 0;
            t2z = 1;
        } else {
            t1x = 1;
            t1y = 0;
            t1z = 0;
            t2x = 0;
            t2y = 1;
            t2z = 0;
        }

        int fx = bx + nx,
            fy = by + ny,
            fz = bz + nz;
        float[] ao = new float[4];
        int[][] corners = { { -1, -1 }, { -1, 1 }, { 1, 1 }, { 1, -1 } };

        // Get effective far sample weight from config
        float farSampleWeight =
            AmbientOcclusionConfig.getEffectiveFarSampleWeight();

        // Advanced AO calculation with multiple samples
        for (int i = 0; i < 4; i++) {
            int c1 = corners[i][0],
                c2 = corners[i][1];

            // ========== IMMEDIATE NEIGHBOR SAMPLES (Distance 1) ==========
            boolean s1 = isSolid(fx + t1x * c1, fy + t1y * c1, fz + t1z * c1);
            boolean s2 = isSolid(fx + t2x * c2, fy + t2y * c2, fz + t2z * c2);
            boolean corner = isSolid(
                fx + t1x * c1 + t2x * c2,
                fy + t1y * c1 + t2y * c2,
                fz + t1z * c1 + t2z * c2
            );

            // ========== EXTENDED SAMPLES (Distance 2) ==========
            // These create softer shadow falloff
            boolean s1_far = isSolid(
                fx + t1x * c1 * 2,
                fy + t1y * c1 * 2,
                fz + t1z * c1 * 2
            );
            boolean s2_far = isSolid(
                fx + t2x * c2 * 2,
                fy + t2y * c2 * 2,
                fz + t2z * c2 * 2
            );

            // ========== TRIPLE SAMPLE (Distance 3) ==========
            // For very deep shadows (optional, higher quality)
            boolean s1_veryFar = isSolid(
                fx + t1x * c1 * 3,
                fy + t1y * c1 * 3,
                fz + t1z * c1 * 3
            );
            boolean s2_veryFar = isSolid(
                fx + t2x * c2 * 3,
                fy + t2y * c2 * 3,
                fz + t2z * c2 * 3
            );

            // ========== OCCLUSION CALCULATION ==========
            float occlusion = 0f;

            // Close neighbors (full weight = 1.0)
            int closeSolidCount =
                (s1 ? 1 : 0) + (s2 ? 1 : 0) + (corner ? 1 : 0);
            occlusion += closeSolidCount;

            // Far neighbors (partial weight) - smoother gradients
            int farSolidCount = 0;
            if (s1_far && !s1) farSolidCount++; // Only count if near is empty (cascade)
            if (s2_far && !s2) farSolidCount++;
            occlusion += farSolidCount * farSampleWeight;

            // Very far samples (for highest quality) - minimal weight
            int veryFarSolidCount = 0;
            if (s1_veryFar && !s1_far && !s1) veryFarSolidCount++;
            if (s2_veryFar && !s2_far && !s2) veryFarSolidCount++;
            occlusion += veryFarSolidCount * (farSampleWeight * 0.5f);

            // Special case: both immediate neighbors solid = maximum darkness
            if (s1 && s2) {
                occlusion = 3.0f + AmbientOcclusionConfig.CORNER_BONUS;
                if (corner) occlusion +=
                    AmbientOcclusionConfig.CORNER_BLOCK_BONUS;
            }

            // ========== SMOOTH FALLOFF CURVE ==========
            // Normalize occlusion to 0-1 range
            float aoFactor = Math.min(
                1.0f,
                occlusion / AmbientOcclusionConfig.OCCLUSION_THRESHOLD
            );

            // Apply smooth step for better transition (cubic Hermite interpolation)
            // This creates a smooth curve instead of linear falloff
            aoFactor = aoFactor * aoFactor * (3f - 2f * aoFactor);

            // ========== EDGE ENHANCEMENT ==========
            if (AmbientOcclusionConfig.shouldUseEdgeEnhancement()) {
                // Enhance edges where there's a clear boundary
                float edgeSharpness = 0f;
                if ((s1 && !s2) || (s2 && !s1)) {
                    // One neighbor solid, one empty = edge
                    edgeSharpness =
                        AmbientOcclusionConfig.EDGE_ENHANCEMENT_STRENGTH;
                    aoFactor = Math.min(1.0f, aoFactor + edgeSharpness);
                }
            }

            // ========== FINAL BRIGHTNESS CALCULATION ==========
            // Map to brightness: 1.0 = no shadow, MIN_BRIGHTNESS = max shadow
            float darkness = AmbientOcclusionConfig.getTunedDarkness();
            float minBrightness =
                AmbientOcclusionConfig.getTunedMinBrightness();
            ao[i] = 1.0f - (aoFactor * darkness);

            // Ensure minimum brightness to avoid pure black
            ao[i] = Math.max(minBrightness, ao[i]);
        }

        return ao;
    }

    private static class LightInfo {

        final float light;
        final float mask;

        LightInfo(float light, float mask) {
            this.light = light;
            this.mask = mask;
        }
    }

    private LightInfo getLightInfo(
        int[][][] skyLight,
        int[][][] blockLight,
        int x,
        int y,
        int z,
        int sourceBlockType
    ) {
        if (sourceBlockType == BlockWorld.BLOCK_LIGHT_SOURCE) {
            return new LightInfo(1f, 0f);
        }
        // Glass blocks receive full brightness from the sky (no shadows)
        if (sourceBlockType == BlockWorld.BLOCK_GLASS) {
            return new LightInfo(1f, 1f);
        }
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
            return new LightInfo(1f, 1f);
        }

        // If the adjacent block is glass, render with full brightness (no shadows)
        // This prevents solid blocks from casting shadows onto glass
        int adjacentBlockType = blocks[x][y][z];
        if (adjacentBlockType == BlockWorld.BLOCK_GLASS) {
            return new LightInfo(1f, 1f);
        }

        int blockLevel = blockLight != null ? blockLight[x][y][z] : 0;
        int skyLevel = skyLight[x][y][z];

        if (blockLevel > 0) {
            // Smooth light falloff using quadratic curve for point lights
            // Creates more natural-looking light decay
            float normalizedBlock = blockLevel / 15f;
            float light = ambientFloor + (1f - ambientFloor) * normalizedBlock;
            return new LightInfo(light, 0f);
        }

        // Store normalized sky level WITHOUT globalSkyLight - let shader apply it dynamically
        float normalizedSky = skyLevel / 15f;
        float light = ambientFloor + (1f - ambientFloor) * normalizedSky;
        return new LightInfo(light, 1f);
    }

    /**
     * Compute block light for this chunk (fallback when global light is not available).
     * This ensures light sources always work, regardless of timing.
     */
    private int[][][] computeBlockLight() {
        int[][][] light = new int[sizeX][sizeY][sizeZ];

        // Neighbor offsets for 6 directions
        int[][] neighbors = {
            { 1, 0, 0 },
            { -1, 0, 0 },
            { 0, 1, 0 },
            { 0, -1, 0 },
            { 0, 0, 1 },
            { 0, 0, -1 },
        };

        int max = sizeX * sizeY * sizeZ * 6;
        int[] qx = new int[max];
        int[] qy = new int[max];
        int[] qz = new int[max];
        int[] ql = new int[max];
        int head = 0;
        int tail = 0;

        // Find all light sources and seed them
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    if (blocks[x][y][z] == BlockWorld.BLOCK_LIGHT_SOURCE) {
                        light[x][y][z] = 14;
                        // Enqueue all 6 neighbors with level 13
                        for (int[] n : neighbors) {
                            int nx = x + n[0];
                            int ny = y + n[1];
                            int nz = z + n[2];
                            if (
                                nx >= 0 &&
                                nx < sizeX &&
                                ny >= 0 &&
                                ny < sizeY &&
                                nz >= 0 &&
                                nz < sizeZ
                            ) {
                                if (!isSolid(nx, ny, nz)) {
                                    if (light[nx][ny][nz] < 13) {
                                        light[nx][ny][nz] = 13;
                                        qx[tail] = nx;
                                        qy[tail] = ny;
                                        qz[tail] = nz;
                                        ql[tail] = 13;
                                        tail++;
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Flood-fill BFS
        while (head < tail) {
            int x = qx[head];
            int y = qy[head];
            int z = qz[head];
            int level = ql[head];
            head++;

            if (level <= 1) continue;
            int nextLevel = level - 1;

            for (int[] n : neighbors) {
                int nx = x + n[0];
                int ny = y + n[1];
                int nz = z + n[2];
                if (
                    nx >= 0 &&
                    nx < sizeX &&
                    ny >= 0 &&
                    ny < sizeY &&
                    nz >= 0 &&
                    nz < sizeZ
                ) {
                    if (!isSolid(nx, ny, nz)) {
                        if (light[nx][ny][nz] < nextLevel) {
                            light[nx][ny][nz] = nextLevel;
                            qx[tail] = nx;
                            qy[tail] = ny;
                            qz[tail] = nz;
                            ql[tail] = nextLevel;
                            tail++;
                        }
                    }
                }
            }
        }

        return light;
    }

    private void addFace(
        ChunkMeshData meshData,
        float[] uv,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        float x3,
        float y3,
        float z3,
        float x4,
        float y4,
        float z4,
        float nx,
        float ny,
        float nz,
        LightInfo lightInfo,
        float[] ao,
        int blockType
    ) {
        addFaceWithMaterial(
            meshData,
            uv,
            x1,
            y1,
            z1,
            x2,
            y2,
            z2,
            x3,
            y3,
            z3,
            x4,
            y4,
            z4,
            nx,
            ny,
            nz,
            lightInfo,
            ao,
            blockType,
            ChunkMeshData.MAT_ATLAS
        );
    }

    private void addFaceWithMaterial(
        ChunkMeshData meshData,
        float[] uv,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        float x3,
        float y3,
        float z3,
        float x4,
        float y4,
        float z4,
        float nx,
        float ny,
        float nz,
        LightInfo lightInfo,
        float[] ao,
        int blockType,
        int materialId
    ) {
        Vector3 normal = new Vector3(nx, ny, nz);

        // When lightInfo.mask = 0, this is a light source or bright block light - bypass AO shadows
        float effectiveAO0 = (lightInfo.mask == 0f) ? 1.0f : ao[0];
        float effectiveAO1 = (lightInfo.mask == 0f) ? 1.0f : ao[1];
        float effectiveAO2 = (lightInfo.mask == 0f) ? 1.0f : ao[2];
        float effectiveAO3 = (lightInfo.mask == 0f) ? 1.0f : ao[3];

        float l1 = Math.max(0f, Math.min(1f, lightInfo.light * effectiveAO0));
        float l2 = Math.max(0f, Math.min(1f, lightInfo.light * effectiveAO1));
        float l3 = Math.max(0f, Math.min(1f, lightInfo.light * effectiveAO2));
        float l4 = Math.max(0f, Math.min(1f, lightInfo.light * effectiveAO3));

        float tintR = 1f,
            tintG = 1f,
            tintB = 1f;
        // Apply biome tint only to natural leaves (BLOCK_LEAVES), not short grass (vegetation)
        if (
            blockType == BlockWorld.BLOCK_GRASS_TERRAIN ||
            blockType == BlockWorld.BLOCK_LEAVES
        ) {
            tintR = biomeTint.r;
            tintG = biomeTint.g;
            tintB = biomeTint.b;

            // Boost leaf brightness specifically since their texture is grayscale
            if (blockType == BlockWorld.BLOCK_LEAVES) {
                float boost = 2.0f; // Much brighter for Minecraft Alpha style
                tintR = Math.min(1f, tintR * boost);
                tintG = Math.min(1f, tintG * boost);
                tintB = Math.min(1f, tintB * boost);
            }
        }

        Color c1 = new Color(
            l1 * tintR,
            l1 * tintG,
            l1 * tintB,
            lightInfo.mask
        );
        Color c2 = new Color(
            l2 * tintR,
            l2 * tintG,
            l2 * tintB,
            lightInfo.mask
        );
        Color c3 = new Color(
            l3 * tintR,
            l3 * tintG,
            l3 * tintB,
            lightInfo.mask
        );
        Color c4 = new Color(
            l4 * tintR,
            l4 * tintG,
            l4 * tintB,
            lightInfo.mask
        );

        meshData.addFace(
            new Vector3(x1, y1, z1),
            new Vector3(x2, y2, z2),
            new Vector3(x3, y3, z3),
            new Vector3(x4, y4, z4),
            normal,
            c1,
            c2,
            c3,
            c4,
            uv[0],
            uv[1],
            uv[2],
            uv[3],
            materialId
        );
    }

    /**
     * Add a water face to the transparent mesh.
     * Water has a blue tint and semi-transparency.
     */
    private void addWaterFace(
        ChunkMeshData meshData,
        float[] uv,
        float x1,
        float y1,
        float z1,
        float x2,
        float y2,
        float z2,
        float x3,
        float y3,
        float z3,
        float x4,
        float y4,
        float z4,
        float nx,
        float ny,
        float nz,
        LightInfo lightInfo,
        float[] ao
    ) {
        Vector3 normal = new Vector3(nx, ny, nz);

        // Water tint (blueish) - increased visibility
        float tintR = 0.4f;
        float tintG = 0.6f;
        float tintB = 1.0f;
        float waterAlpha = 0.8f; // More opaque for visibility

        // Apply lighting with AO - but ensure minimum brightness for water
        // Water should never be pitch black, it needs to capture ambient light well
        float minWaterLight = 0.7f;

        float l1 = Math.max(
            minWaterLight,
            Math.min(1f, lightInfo.light * ao[0])
        );
        float l2 = Math.max(
            minWaterLight,
            Math.min(1f, lightInfo.light * ao[1])
        );
        float l3 = Math.max(
            minWaterLight,
            Math.min(1f, lightInfo.light * ao[2])
        );
        float l4 = Math.max(
            minWaterLight,
            Math.min(1f, lightInfo.light * ao[3])
        );

        Color c1 = new Color(l1 * tintR, l1 * tintG, l1 * tintB, waterAlpha);
        Color c2 = new Color(l2 * tintR, l2 * tintG, l2 * tintB, waterAlpha);
        Color c3 = new Color(l3 * tintR, l3 * tintG, l3 * tintB, waterAlpha);
        Color c4 = new Color(l4 * tintR, l4 * tintG, l4 * tintB, waterAlpha);

        // Add to transparent mesh (not opaque)
        meshData.addTransparentFace(
            new Vector3(x1, y1, z1),
            new Vector3(x2, y2, z2),
            new Vector3(x3, y3, z3),
            new Vector3(x4, y4, z4),
            normal,
            c1,
            c2,
            c3,
            c4,
            uv[0],
            uv[1],
            uv[2],
            uv[3],
            ChunkMeshData.MAT_WATER
        );
    }

    /**
     * Add X-shaped vegetation quads.
     */
    private void addVegetationX(
        ChunkMeshData meshData,
        int x,
        int y,
        int z,
        int blockType,
        LightInfo lightInfo
    ) {
        float minX = x * blockSize;
        float minY = y * blockSize;
        float minZ = z * blockSize;
        float maxX = minX + blockSize;
        float maxY = minY + blockSize;
        float maxZ = minZ + blockSize;

        int materialId;
        switch (blockType) {
            case BlockWorld.BLOCK_DEAD_BUSH:
                materialId = ChunkMeshData.MAT_DEAD_BUSH;
                break;
            case BlockWorld.BLOCK_FERN:
                materialId = ChunkMeshData.MAT_FERN;
                break;
            case BlockWorld.BLOCK_FLOWER:
                materialId = ChunkMeshData.MAT_FLOWER;
                break;
            case BlockWorld.BLOCK_SHORT_GRASS:
                materialId = ChunkMeshData.MAT_GRASS;
                break;
            default:
                return;
        }

        // Full UV for these as they are independent textures
        // Adjusted to prevent flipping: v0=1, v1=0 (flipped back to correct orientation)
        float[] uv = { 0, 1, 1, 0 };

        // No AO for vegetation, just basic lighting from current block position
        float[] noAO = { 1f, 1f, 1f, 1f };

        // Quad 1: Top-Left to Bottom-Right diagonal (Front)
        addFaceWithMaterial(
            meshData,
            uv,
            minX,
            minY,
            minZ,
            minX,
            maxY,
            minZ,
            maxX,
            maxY,
            maxZ,
            maxX,
            minY,
            maxZ,
            0,
            1,
            0,
            lightInfo,
            noAO,
            blockType,
            materialId
        );

        // Quad 1: (Back)
        addFaceWithMaterial(
            meshData,
            uv,
            maxX,
            minY,
            maxZ,
            maxX,
            maxY,
            maxZ,
            minX,
            maxY,
            minZ,
            minX,
            minY,
            minZ,
            0,
            1,
            0,
            lightInfo,
            noAO,
            blockType,
            materialId
        );

        // Quad 2: Top-Right to Bottom-Left diagonal (Front)
        addFaceWithMaterial(
            meshData,
            uv,
            maxX,
            minY,
            minZ,
            maxX,
            maxY,
            minZ,
            minX,
            maxY,
            maxZ,
            minX,
            minY,
            maxZ,
            0,
            1,
            0,
            lightInfo,
            noAO,
            blockType,
            materialId
        );

        // Quad 2: (Back)
        addFaceWithMaterial(
            meshData,
            uv,
            minX,
            minY,
            maxZ,
            minX,
            maxY,
            maxZ,
            maxX,
            minY,
            minZ,
            maxX,
            minY,
            minZ,
            0,
            1,
            0,
            lightInfo,
            noAO,
            blockType,
            materialId
        );
    }
}
