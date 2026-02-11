package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

public class BlockWorld {
    public static final int BLOCK_AIR = 0;
    public static final int BLOCK_DIRT = 1;
    public static final int BLOCK_TERRAIN_DIRT = 2;  // Terrain dirt with custom textures
    public static final int BLOCK_WOOD = 3;
    public static final int BLOCK_LEAVES = 4;         // Leaves/foliage (formerly BLOCK_GRASS)
    public static final int BLOCK_LIGHT_SOURCE = 5;
    public static final int BLOCK_GRASS_TERRAIN = 6;  // Grassy ground surface (3,0)
    public static final int BLOCK_GLASS = 7;
    public static final int BLOCK_SAND = 8;           // Sand blocks (5,0)
    public static final int BLOCK_WATER = 9;          // Water blocks (6-9,0) - animated
    public static final int BLOCK_SNOW = 10;          // Snow blocks (10,0)
    
    // Bed blocks (two-part structure)
    public static final int BLOCK_BED_HEAD = 11;      // Bed head block
    public static final int BLOCK_BED_FOOT = 12;      // Bed foot block
    
    // Vegetation blocks (using independent textures, not atlas)
    public static final int BLOCK_DEAD_BUSH = 101;
    public static final int BLOCK_FERN = 102;
    public static final int BLOCK_FLOWER = 103;
    public static final int BLOCK_SHORT_GRASS = 104;

    /**
     * Check if a block type is vegetation (X-shaped quad rendering).
     */
    public static boolean isVegetation(int type) {
        return type == BLOCK_DEAD_BUSH || type == BLOCK_FERN || 
               type == BLOCK_FLOWER || type == BLOCK_SHORT_GRASS;
    }

    /**
     * Check if a block type is water.
     */
    public static boolean isWater(int type) {
        return type == BLOCK_WATER;
    }

    /**
     * Check if a block type is a bed (head or foot).
     */
    public static boolean isBed(int type) {
        return type == BLOCK_BED_HEAD || type == BLOCK_BED_FOOT;
    }

    /**
     * Check if a block type is transparent (renders in transparent pass).
     * Includes glass and water.
     */
    public static boolean isTransparent(int type) {
        return type == BLOCK_GLASS || type == BLOCK_WATER || type == BLOCK_LEAVES;
    }

    /**
     * Interface for querying blocks in neighboring chunks.
     * Used during mesh building for cross-chunk face culling.
     */
    public interface NeighborBlockProvider {
        /**
         * Check if a block at the given LOCAL coordinates (relative to this chunk) is solid.
         * Coordinates may be outside the chunk bounds (negative or >= size).
         * @return true if solid, false if air or out of world bounds
         */
        boolean isSolidAt(int localX, int localY, int localZ);
    }

    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final float blockSize;
    private final int[][][] blocks;
    private final Texture atlas;
    private final int tilesPerRow;
    private boolean cullFaces = true;
    private boolean forceEmissive = false;
    private boolean flipV = true;
    private float ambientFloor = 0.5f;
    
    // Biome tinting
    private Color biomeTint = new Color(1f, 1f, 1f, 1f); // Default: no tint
    
    // Water animation
    private float waterAnimationTime = 0f;
    private static final float WATER_ANIMATION_SPEED = 0.5f;  // Animation cycles per second
    
    // Neighbor block provider for cross-chunk culling
    private NeighborBlockProvider neighborProvider = null;

    public BlockWorld(int sizeX, int sizeY, int sizeZ, float blockSize, Texture atlas, int tilesPerRow) {
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.blockSize = blockSize;
        this.atlas = atlas;
        this.tilesPerRow = tilesPerRow;
        this.blocks = new int[sizeX][sizeY][sizeZ];
    }

    public int getSizeX() {
        return sizeX;
    }

    public int getSizeY() {
        return sizeY;
    }

    public int getSizeZ() {
        return sizeZ;
    }

    public float getBlockSize() {
        return blockSize;
    }

    public int[][][] getBlocksRaw() {
        return blocks;
    }

    public void fill(boolean solid) {
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    blocks[x][y][z] = solid ? BLOCK_TERRAIN_DIRT : BLOCK_AIR;
                }
            }
        }
    }

    public void fillUpTo(int maxYExclusive) {
        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    blocks[x][y][z] = y < maxYExclusive ? BLOCK_TERRAIN_DIRT : BLOCK_AIR;
                }
            }
        }
    }
    
    /**
     * Set all blocks from a pre-generated 3D array.
     */
    public void setBlocks(int[][][] terrain) {
        for (int x = 0; x < sizeX && x < terrain.length; x++) {
            for (int y = 0; y < sizeY && y < terrain[x].length; y++) {
                for (int z = 0; z < sizeZ && z < terrain[x][y].length; z++) {
                    blocks[x][y][z] = terrain[x][y][z];
                }
            }
        }
    }

    public boolean isInBounds(int x, int y, int z) {
        return x >= 0 && x < sizeX && y >= 0 && y < sizeY && z >= 0 && z < sizeZ;
    }

    public boolean isSolid(int x, int y, int z) {
        if (!isInBounds(x, y, z)) return false;
        int type = blocks[x][y][z];
        // Water is not solid (player can swim through)
        return type != BLOCK_AIR && !isVegetation(type) && !isWater(type);
    }

    public boolean isOpaqueForLight(int x, int y, int z) {
        if (!isInBounds(x, y, z)) return false;
        int block = blocks[x][y][z];
        // Light sources, vegetation, glass, and water don't block light propagation
        return block != BLOCK_AIR && block != BLOCK_LIGHT_SOURCE && 
               !isVegetation(block) && !isTransparent(block);
    }

    public int getBlock(int x, int y, int z) {
        if (!isInBounds(x, y, z)) return BLOCK_AIR;
        return blocks[x][y][z];
    }

    public void setCullFaces(boolean enabled) {
        this.cullFaces = enabled;
    }

    public void setForceEmissive(boolean enabled) {
        this.forceEmissive = enabled;
    }

    public void setFlipV(boolean enabled) {
        this.flipV = enabled;
    }

    public void setAmbientFloor(float value) {
        this.ambientFloor = Math.max(0f, Math.min(1f, value));
    }
    
    public void setBiomeTint(Color tint) {
        this.biomeTint.set(tint);
    }
    
    public Color getBiomeTint() {
        return biomeTint;
    }
    
    /**
     * Set the neighbor block provider for cross-chunk face culling.
     */
    public void setNeighborProvider(NeighborBlockProvider provider) {
        this.neighborProvider = provider;
    }
    
    /**
     * Check if a block is solid, including neighbors from other chunks.
     * Used during mesh building for cross-chunk culling.
     */
    private boolean isSolidForCulling(int x, int y, int z) {
        // Within bounds - use local check
        if (isInBounds(x, y, z)) {
            return blocks[x][y][z] != BLOCK_AIR;
        }
        // Out of bounds - use neighbor provider if available
        if (neighborProvider != null) {
            return neighborProvider.isSolidAt(x, y, z);
        }
        // No neighbor provider - assume not solid (render the face)
        return false;
    }

    public boolean setBlock(int x, int y, int z, int type) {
        if (x < 0 || x >= sizeX || y < 0 || y >= sizeY || z < 0 || z >= sizeZ) {
            return false;
        }
        // Prevent placing water blocks (water is auto-generated in rivers)
        if (type == BLOCK_WATER) {
            return false;
        }
        if (blocks[x][y][z] == type) return false;
        blocks[x][y][z] = type;
        return true;
    }

    /**
     * Update water animation time.
     */
    public void updateWaterAnimation(float deltaTime) {
        waterAnimationTime += deltaTime;
        if (waterAnimationTime > 10f) {
            waterAnimationTime -= 10f;  // Keep it bounded
        }
    }

    /**
     * Builds a SINGLE Model for the entire chunk containing only exposed faces.
     * Uses externally computed block light (from ChunkManager) for cross-chunk light propagation.
     * 
     * OPTIMIZATION: Previously created 16 models (one per X-slice), now creates just 1.
     * This reduces draw calls from 16 to 1 per chunk.
     *
     * @param externalBlockLight Block light array computed by ChunkManager, or null to use internal computation
     */
    public Array<Model> buildCulledModels(int[][][] externalBlockLight) {
        Array<Model> models = new Array<>();
        Material mat = new Material(
                TextureAttribute.createDiffuse(atlas),
                ColorAttribute.createDiffuse(Color.WHITE)
        );
        if (forceEmissive) {
            mat.set(ColorAttribute.createEmissive(Color.WHITE));
        }

        int[][][] skyLight = computeSkyLight();
        int[][][] blockLight = externalBlockLight != null ? externalBlockLight : computeBlockLightInternal();

        // Single model for entire chunk
        ModelBuilder builder = new ModelBuilder();
        builder.begin();
        MeshPartBuilder mpb = builder.part(
                "chunk",
                GL20.GL_TRIANGLES,
                Usage.Position | Usage.Normal | Usage.TextureCoordinates | Usage.ColorUnpacked,
                mat
        );
        boolean hasFaces = false;

        for (int x = 0; x < sizeX; x++) {
            for (int y = 0; y < sizeY; y++) {
                for (int z = 0; z < sizeZ; z++) {
                    int blockType = blocks[x][y][z];
                    if (blockType == BLOCK_AIR) continue;
                    float[] uv = getUVForBlock(blockType);
                    float minX = x * blockSize;
                    float minY = y * blockSize;
                    float minZ = z * blockSize;
                    float maxX = minX + blockSize;
                    float maxY = minY + blockSize;
                    float maxZ = minZ + blockSize;

                    // +X face (use isSolidForCulling for cross-chunk culling)
                    if (!cullFaces || !isSolidForCulling(x + 1, y, z)) {
                        float[] ao = computeAO(x, y, z, 1, 0, 0);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x + 1, y, z, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(0) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                maxX, minY, minZ,
                                maxX, maxY, minZ,
                                maxX, maxY, maxZ,
                                maxX, minY, maxZ,
                                1f, 0f, 0f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                    // -X face
                    if (!cullFaces || !isSolidForCulling(x - 1, y, z)) {
                        float[] ao = computeAO(x, y, z, -1, 0, 0);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x - 1, y, z, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(1) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                minX, minY, maxZ,
                                minX, maxY, maxZ,
                                minX, maxY, minZ,
                                minX, minY, minZ,
                                -1f, 0f, 0f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                    // +Y face
                    if (!cullFaces || !isSolidForCulling(x, y + 1, z)) {
                        float[] ao = computeAO(x, y, z, 0, 1, 0);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x, y + 1, z, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(2) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                minX, maxY, maxZ,
                                maxX, maxY, maxZ,
                                maxX, maxY, minZ,
                                minX, maxY, minZ,
                                0f, 1f, 0f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                    // -Y face
                    if (!cullFaces || !isSolidForCulling(x, y - 1, z)) {
                        float[] ao = computeAO(x, y, z, 0, -1, 0);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x, y - 1, z, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(3) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                minX, minY, minZ,
                                maxX, minY, minZ,
                                maxX, minY, maxZ,
                                minX, minY, maxZ,
                                0f, -1f, 0f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                    // +Z face
                    if (!cullFaces || !isSolidForCulling(x, y, z + 1)) {
                        float[] ao = computeAO(x, y, z, 0, 0, 1);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x, y, z + 1, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(4) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                maxX, minY, maxZ,
                                maxX, maxY, maxZ,
                                minX, maxY, maxZ,
                                minX, minY, maxZ,
                                0f, 0f, 1f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                    // -Z face
                    if (!cullFaces || !isSolidForCulling(x, y, z - 1)) {
                        float[] ao = computeAO(x, y, z, 0, 0, -1);
                        LightInfo lightInfo = getLightInfo(skyLight, blockLight, x, y, z - 1, blockType);
                        // Use face-specific UV for terrain dirt
                        float[] faceUV = (blockType == BLOCK_TERRAIN_DIRT) ? 
                            getUVForTerrainDirtFace(5) : uv;
                        addFaceWithAOAndTint(mpb, faceUV,
                                minX, minY, minZ,
                                minX, maxY, minZ,
                                maxX, maxY, minZ,
                                maxX, minY, minZ,
                                0f, 0f, -1f, lightInfo, ao, blockType);
                        hasFaces = true;
                    }
                }
            }
        }

        if (hasFaces) {
            models.add(builder.end());
        } else {
            builder.end().dispose();
        }

        return models;
    }

    /**
     * Compute ambient occlusion for each vertex of a face.
     * Returns [v1_ao, v2_ao, v3_ao, v4_ao] where each is 0.0-1.0.
     * This version softens the AO effect for less aggressive shading.
     */
    private float[] computeAO(int bx, int by, int bz, int nx, int ny, int nz) {
        // The face is at block (bx,by,bz) with normal (nx,ny,nz)
        // We need to find the two tangent directions
        int t1x, t1y, t1z, t2x, t2y, t2z;
        if (nx != 0) {
            t1x = 0; t1y = 1; t1z = 0;
            t2x = 0; t2y = 0; t2z = 1;
        } else if (ny != 0) {
            t1x = 1; t1y = 0; t1z = 0;
            t2x = 0; t2y = 0; t2z = 1;
        } else {
            t1x = 1; t1y = 0; t1z = 0;
            t2x = 0; t2y = 1; t2z = 0;
        }

        // Check the neighboring block in the normal direction
        int fx = bx + nx;
        int fy = by + ny;
        int fz = bz + nz;

        // For each corner, check side1, side2, and corner neighbors
        float[] ao = new float[4];
        int[][] corners = {
            {-1, -1}, {-1, 1}, {1, 1}, {1, -1}
        };

        for (int i = 0; i < 4; i++) {
            int c1 = corners[i][0];
            int c2 = corners[i][1];

            int side1x = fx + t1x * c1;
            int side1y = fy + t1y * c1;
            int side1z = fz + t1z * c1;

            int side2x = fx + t2x * c2;
            int side2y = fy + t2y * c2;
            int side2z = fz + t2z * c2;

            int cornerx = fx + t1x * c1 + t2x * c2;
            int cornery = fy + t1y * c1 + t2y * c2;
            int cornerz = fz + t1z * c1 + t2z * c2;

            boolean s1 = isSolid(side1x, side1y, side1z);
            boolean s2 = isSolid(side2x, side2y, side2z);
            boolean corner = isSolid(cornerx, cornery, cornerz);

            // AO calculation: 0 = darkest, 3 = brightest
            int aoLevel;
            if (s1 && s2) {
                aoLevel = 0;
            } else {
                aoLevel = 3 - ((s1 ? 1 : 0) + (s2 ? 1 : 0) + (corner ? 1 : 0));
            }
            // Soften AO: range 0.7 to 1.0 instead of 0.5 to 1.0
            ao[i] = 0.7f + 0.3f * (aoLevel / 3f);
        }

        return ao;
    }

    private float[] getUVForBlock(int blockType) {
        int tileX = 0;
        int tileY = 0;
        if (blockType == BLOCK_WOOD) {
            tileX = 1;
        } else if (blockType == BLOCK_LEAVES) {
            tileX = 11; // Grayscale transparent leaves
        } else if (blockType == BLOCK_GRASS_TERRAIN) {
            tileX = 3;
        } else if (blockType == BLOCK_GLASS) {
            tileX = 4;
        } else if (blockType == BLOCK_SAND) {
            tileX = 5;
        } else if (blockType == BLOCK_WATER) {
            // Animated water texture - cycle through tiles 6, 7, 8, 9
            int animFrame = (int)(waterAnimationTime * WATER_ANIMATION_SPEED * 4) % 4;
            tileX = 6 + animFrame;
        } else if (blockType == BLOCK_SNOW) {
            tileX = 10;
        } else if (blockType == BLOCK_TERRAIN_DIRT) {
            tileX = 13; // Default to sides texture (will be overridden per face)
        }

        float tileSize = 1f / tilesPerRow;
        float u0 = tileX * tileSize;
        float u1 = u0 + tileSize;
        float v0;
        float v1;
        if (flipV) {
            v0 = 1f - (tileY + 1) * tileSize;
            v1 = v0 + tileSize;
        } else {
            v0 = tileY * tileSize;
            v1 = v0 + tileSize;
        }

        return new float[] {u0, v0, u1, v1};
    }

    /**
     * Get UV coordinates for a specific face of terrain dirt block.
     * This allows different textures for top, bottom, and sides.
     */
    private float[] getUVForTerrainDirtFace(int faceDirection) {
        int tileX = 0;
        int tileY = 0;
        
        // Determine texture based on face direction
        switch (faceDirection) {
            case 0: // +X face (side)
            case 1: // -X face (side)
            case 4: // +Z face (side)
            case 5: // -Z face (side)
                tileX = 13; // Sides texture
                break;
            case 2: // +Y face (top)
                tileX = 14; // Top texture
                break;
            case 3: // -Y face (bottom)
                tileX = 0;  // Bottom texture
                break;
        }

        float tileSize = 1f / tilesPerRow;
        float u0 = tileX * tileSize;
        float u1 = u0 + tileSize;
        float v0;
        float v1;
        if (flipV) {
            v0 = 1f - (tileY + 1) * tileSize;
            v1 = v0 + tileSize;
        } else {
            v0 = tileY * tileSize;
            v1 = v0 + tileSize;
        }

        return new float[] {u0, v0, u1, v1};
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

    /**
     * Internal block light computation (used when no external light data is provided).
     * This only works within a single chunk and doesn't cross chunk boundaries.
     */
    private int[][][] computeBlockLightInternal() {
        int[][][] light = new int[sizeX][sizeY][sizeZ];

        // Neighbor offsets for 6 directions
        int[][] neighbors = {
            {1, 0, 0}, {-1, 0, 0},
            {0, 1, 0}, {0, -1, 0},
            {0, 0, 1}, {0, 0, -1}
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
                    if (blocks[x][y][z] == BLOCK_LIGHT_SOURCE) {
                        light[x][y][z] = 14;
                        // Enqueue all 6 neighbors with level 13
                        for (int[] n : neighbors) {
                            int nx = x + n[0];
                            int ny = y + n[1];
                            int nz = z + n[2];
                            if (isInBounds(nx, ny, nz) && !isOpaqueForLight(nx, ny, nz)) {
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
                if (isInBounds(nx, ny, nz) && !isOpaqueForLight(nx, ny, nz)) {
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

        return light;
    }

    private static class LightInfo {
        final float light;
        final float mask;

        LightInfo(float light, float mask) {
            this.light = light;
            this.mask = mask;
        }
    }

    private LightInfo getLightInfo(int[][][] skyLight, int[][][] blockLight, int x, int y, int z, int sourceBlockType) {
        // If the block we're rendering IS a light source, make it fully bright
        if (sourceBlockType == BLOCK_LIGHT_SOURCE) {
            return new LightInfo(1f, 0f); // Full brightness, not affected by day/night
        }

        if (!isInBounds(x, y, z)) {
            // Outside bounds = full sky light
            return new LightInfo(1f, 1f);
        }

        int blockLevel = blockLight[x][y][z];
        int skyLevel = skyLight[x][y][z];

        // KEY FIX: Calculate sky light and block light contributions separately
        // Sky light is affected by day/night cycle (mask = 1)
        // Block light is NOT affected by day/night cycle (mask = 0)
        
        // If block has block light, use block light directly (shows gradient from light sources)
        // This makes block light visible on ALL blocks, not just where sky light is low
        if (blockLevel > 0) {
            // Block light: normalize 0-14 to brightness range
            // Use the full range from ambientFloor to 1.0 based on block light level
            float normalizedBlock = blockLevel / 14f; // 14 is max block light
            float light = ambientFloor + (1f - ambientFloor) * normalizedBlock;
            return new LightInfo(light, 0f); // mask=0 means not affected by day/night
        }

        // No block light - use sky light (affected by day/night cycle)
        float normalizedSky = skyLevel / 15f;
        float light = ambientFloor + (1f - ambientFloor) * normalizedSky;
        return new LightInfo(light, 1f); // mask=1 means affected by day/night
    }

    private void addFaceWithAO(MeshPartBuilder mpb, float[] uv,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float nx, float ny, float nz,
                                LightInfo lightInfo, float[] ao) {
        addFaceWithAOAndTint(mpb, uv, x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, nx, ny, nz, lightInfo, ao, BLOCK_AIR);
    }
    
    private void addFaceWithAOAndTint(MeshPartBuilder mpb, float[] uv,
                                float x1, float y1, float z1,
                                float x2, float y2, float z2,
                                float x3, float y3, float z3,
                                float x4, float y4, float z4,
                                float nx, float ny, float nz,
                                LightInfo lightInfo, float[] ao, int blockType) {
        Vector3 normal = new Vector3(nx, ny, nz);

        // Apply AO to each vertex's light
        float l1 = Math.max(0f, Math.min(1f, lightInfo.light * ao[0]));
        float l2 = Math.max(0f, Math.min(1f, lightInfo.light * ao[1]));
        float l3 = Math.max(0f, Math.min(1f, lightInfo.light * ao[2]));
        float l4 = Math.max(0f, Math.min(1f, lightInfo.light * ao[3]));

        // Apply biome tint to grass and leaves blocks
        float tintR = 1f, tintG = 1f, tintB = 1f;
        if (blockType == BLOCK_GRASS_TERRAIN || blockType == BLOCK_LEAVES) {
            tintR = biomeTint.r;
            tintG = biomeTint.g;
            tintB = biomeTint.b;
        }
        
        Color c1 = new Color(l1 * tintR, l1 * tintG, l1 * tintB, lightInfo.mask);
        Color c2 = new Color(l2 * tintR, l2 * tintG, l2 * tintB, lightInfo.mask);
        Color c3 = new Color(l3 * tintR, l3 * tintG, l3 * tintB, lightInfo.mask);
        Color c4 = new Color(l4 * tintR, l4 * tintG, l4 * tintB, lightInfo.mask);

        MeshPartBuilder.VertexInfo v1 = new MeshPartBuilder.VertexInfo()
                .set(new Vector3(x1, y1, z1), normal, c1, new Vector2(uv[0], uv[1]));
        MeshPartBuilder.VertexInfo v2 = new MeshPartBuilder.VertexInfo()
                .set(new Vector3(x2, y2, z2), normal, c2, new Vector2(uv[0], uv[3]));
        MeshPartBuilder.VertexInfo v3 = new MeshPartBuilder.VertexInfo()
                .set(new Vector3(x3, y3, z3), normal, c3, new Vector2(uv[2], uv[3]));
        MeshPartBuilder.VertexInfo v4 = new MeshPartBuilder.VertexInfo()
                .set(new Vector3(x4, y4, z4), normal, c4, new Vector2(uv[2], uv[1]));

        mpb.rect(v1, v2, v3, v4);
    }
}
