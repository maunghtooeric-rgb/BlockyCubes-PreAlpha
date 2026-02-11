package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

/**
 * Optimized mesh builder that uses greedy meshing for terrain.
 * Replaces the traditional face-by-face approach with merged faces for better performance.
 */
public class OptimizedMeshBuilder {
    
    private final GreedyMesher.FaceData[][][] faceData;
    private final int chunkSize;
    private final float blockSize;
    private final int tilesPerRow;
    
    /**
     * Initialize the optimized mesh builder.
     */
    public OptimizedMeshBuilder(int chunkSize, float blockSize, int tilesPerRow) {
        this.chunkSize = chunkSize;
        this.blockSize = blockSize;
        this.tilesPerRow = tilesPerRow;
        this.faceData = new GreedyMesher.FaceData[chunkSize][chunkSize][chunkSize];
    }
    
    /**
     * Add a face to the mesh builder for greedy meshing optimization.
     * This replaces the direct ChunkMeshData.addFace calls.
     */
    public void addFace(float x1, float y1, float z1, float x2, float y2, float z2,
                       float x3, float y3, float z3, float x4, float y4, float z4,
                       float nx, float ny, float nz, Color c1, Color c2, Color c3, Color c4,
                       float uvU0, float uvV0, float uvU1, float uvV1, int blockType, float lightMask) {
        
        // Convert world coordinates to block coordinates
        int blockX = (int)(x1 / blockSize);
        int blockY = (int)(y1 / blockSize);
        int blockZ = (int)(z1 / blockSize);
        
        // Validate coordinates
        if (blockX < 0 || blockX >= chunkSize || 
            blockY < 0 || blockY >= chunkSize || 
            blockZ < 0 || blockZ >= chunkSize) {
            return;
        }
        
        // Create face data
        Vector3 normal = new Vector3(nx, ny, nz);
        float[] uv = {uvU0, uvV0, uvU1, uvV1};
        Color[] colors = {c1, c2, c3, c4};
        
        faceData[blockX][blockY][blockZ] = new GreedyMesher.FaceData(blockType, normal, uv, colors, lightMask);
    }
    
    /**
     * Build the optimized mesh using greedy meshing.
     * This is where the magic happens - faces are merged to reduce polygon count.
     */
    public void buildOptimizedMesh(ChunkMeshData meshData) {
        // Apply greedy meshing to get merged faces
        Array<GreedyMesher.MergedFace> mergedFaces = GreedyMesher.applyGreedyMeshing(faceData, chunkSize);
        
        // Convert merged faces to actual mesh data
        for (GreedyMesher.MergedFace mergedFace : mergedFaces) {
            TextureCoordinateHandler.addMergedFaceToMesh(meshData, mergedFace, blockSize, tilesPerRow);
        }
    }
    
    /**
     * Get statistics about the optimization.
     */
    public OptimizationStats getOptimizationStats() {
        int originalFaces = 0;
        int mergedFaces = 0;
        
        // Count original faces
        for (int x = 0; x < chunkSize; x++) {
            for (int y = 0; y < chunkSize; y++) {
                for (int z = 0; z < chunkSize; z++) {
                    if (faceData[x][y][z] != null) {
                        originalFaces++;
                    }
                }
            }
        }
        
        // Count merged faces after optimization
        Array<GreedyMesher.MergedFace> merged = GreedyMesher.applyGreedyMeshing(faceData, chunkSize);
        mergedFaces = merged.size;
        
        return new OptimizationStats(originalFaces, mergedFaces);
    }
    
    /**
     * Clear all face data.
     */
    public void clear() {
        for (int x = 0; x < chunkSize; x++) {
            for (int y = 0; y < chunkSize; y++) {
                for (int z = 0; z < chunkSize; z++) {
                    faceData[x][y][z] = null;
                }
            }
        }
    }
    
    /**
     * Statistics about the greedy meshing optimization.
     */
    public static class OptimizationStats {
        public final int originalFaces;
        public final int mergedFaces;
        public final float reductionPercentage;
        
        public OptimizationStats(int originalFaces, int mergedFaces) {
            this.originalFaces = originalFaces;
            this.mergedFaces = mergedFaces;
            this.reductionPercentage = originalFaces > 0 ? 
                ((float)(originalFaces - mergedFaces) / originalFaces) * 100f : 0f;
        }
        
        @Override
        public String toString() {
            return String.format("Greedy Meshing: %d -> %d faces (%.1f%% reduction)", 
                               originalFaces, mergedFaces, reductionPercentage);
        }
    }
}
