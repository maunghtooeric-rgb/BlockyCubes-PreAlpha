package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

/**
 * Greedy meshing algorithm for optimizing terrain mesh generation.
 * Merges adjacent faces of the same block type to reduce polygon count
 * while preserving proper texture coordinates to prevent stretching.
 */
public class GreedyMesher {
    
    /**
     * Represents a potential merged face with texture coordinate information.
     */
    public static class MergedFace {
        public final int x, y, z; // Starting position
        public final int width, height; // Dimensions
        public final Vector3 normal; // Face normal
        public final int blockType; // Block type
        public final float[] baseUV; // Base UV coordinates
        public final Color[] colors; // Vertex colors for lighting/AO
        public final float lightMask; // Light mask
        
        public MergedFace(int x, int y, int z, int width, int height, Vector3 normal, 
                         int blockType, float[] baseUV, Color[] colors, float lightMask) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.normal = new Vector3(normal);
            this.blockType = blockType;
            this.baseUV = baseUV.clone();
            this.colors = new Color[4];
            for (int i = 0; i < 4; i++) {
                this.colors[i] = new Color(colors[i]);
            }
            this.lightMask = lightMask;
        }
    }
    
    /**
     * Face data for greedy meshing.
     */
    public static class FaceData {
        final int blockType;
        final Vector3 normal;
        final float[] uv;
        final Color[] colors;
        final float lightMask;
        boolean merged;
        
        FaceData(int blockType, Vector3 normal, float[] uv, Color[] colors, float lightMask) {
            this.blockType = blockType;
            this.normal = new Vector3(normal);
            this.uv = uv.clone();
            this.colors = new Color[4];
            for (int i = 0; i < 4; i++) {
                this.colors[i] = new Color(colors[i]);
            }
            this.lightMask = lightMask;
            this.merged = false;
        }
    }
    
    /**
     * Apply greedy meshing to a chunk's face data.
     * @param faceData Array of face data organized by position
     * @param chunkSize Size of the chunk
     * @return Array of optimized merged faces
     */
    public static Array<MergedFace> applyGreedyMeshing(FaceData[][][] faceData, int chunkSize) {
        Array<MergedFace> mergedFaces = new Array<>();
        
        // Process each face direction separately
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(0, 1, 0));  // Top faces
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(0, -1, 0)); // Bottom faces
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(1, 0, 0));  // Right faces
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(-1, 0, 0)); // Left faces
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(0, 0, 1));  // Front faces
        processFaceDirection(faceData, chunkSize, mergedFaces, new Vector3(0, 0, -1)); // Back faces
        
        return mergedFaces;
    }
    
    /**
     * Process faces of a specific direction for greedy meshing.
     */
    private static void processFaceDirection(FaceData[][][] faceData, int chunkSize, 
                                            Array<MergedFace> mergedFaces, Vector3 normal) {
        // Determine which axes to process based on normal
        int axis1, axis2;
        if (normal.y != 0) { // Top/Bottom faces - process XZ plane
            axis1 = 0; // X
            axis2 = 2; // Z
        } else if (normal.x != 0) { // Left/Right faces - process YZ plane
            axis1 = 1; // Y
            axis2 = 2; // Z
        } else { // Front/Back faces - process XY plane
            axis1 = 0; // X
            axis2 = 1; // Y
        }
        
        // Process each layer perpendicular to the normal
        for (int layer = 0; layer < chunkSize; layer++) {
            processLayer(faceData, chunkSize, mergedFaces, normal, axis1, axis2, layer);
        }
    }
    
    /**
     * Process a single layer for greedy meshing.
     */
    private static void processLayer(FaceData[][][] faceData, int chunkSize, 
                                   Array<MergedFace> mergedFaces, Vector3 normal, 
                                   int axis1, int axis2, int layer) {
        boolean[][] processed = new boolean[chunkSize][chunkSize];
        
        for (int i = 0; i < chunkSize; i++) {
            for (int j = 0; j < chunkSize; j++) {
                // Convert 2D coordinates to 3D based on axes
                int x, y, z;
                if (normal.y != 0) { // Top/Bottom
                    x = i; y = layer; z = j;
                } else if (normal.x != 0) { // Left/Right
                    x = layer; y = i; z = j;
                } else { // Front/Back
                    x = i; y = j; z = layer;
                }
                
                if (!processed[i][j] && faceData[x][y][z] != null && !faceData[x][y][z].merged) {
                    FaceData face = faceData[x][y][z];
                    
                    // Find largest rectangle starting from this position
                    Rectangle rect = findLargestRectangle(faceData, processed, chunkSize, 
                                                        x, y, z, axis1, axis2, face);
                    
                    if (rect != null) {
                        // Mark cells as processed
                        markRectangleProcessed(processed, chunkSize, rect, axis1, axis2);
                        
                        // Create merged face
                        createMergedFace(mergedFaces, rect, normal, face);
                    }
                }
            }
        }
    }
    
    /**
     * Find the largest rectangle of matching faces.
     */
    private static Rectangle findLargestRectangle(FaceData[][][] faceData, boolean[][] processed, 
                                                int chunkSize, int startX, int startY, int startZ,
                                                int axis1, int axis2, FaceData referenceFace) {
        int maxWidth = 1;
        int maxHeight = 1;
        
        // Find maximum width
        for (int w = 1; w < chunkSize; w++) {
            int nextX = startX + (axis1 == 0 ? w : 0) + (axis2 == 0 ? w : 0);
            int nextY = startY + (axis1 == 1 ? w : 0) + (axis2 == 1 ? w : 0);
            int nextZ = startZ + (axis1 == 2 ? w : 0) + (axis2 == 2 ? w : 0);
            
            if (nextX >= chunkSize || nextY >= chunkSize || nextZ >= chunkSize ||
                faceData[nextX][nextY][nextZ] == null || 
                faceData[nextX][nextY][nextZ].merged ||
                !canMergeFaces(faceData[nextX][nextY][nextZ], referenceFace)) {
                break;
            }
            maxWidth++;
        }
        
        // Find maximum height for each width
        for (int h = 1; h < chunkSize; h++) {
            boolean validRow = true;
            
            for (int w = 0; w < maxWidth; w++) {
                int nextX = startX + (axis1 == 0 ? w : 0) + (axis2 == 0 ? h : 0);
                int nextY = startY + (axis1 == 1 ? w : 0) + (axis2 == 1 ? h : 0);
                int nextZ = startZ + (axis1 == 2 ? w : 0) + (axis2 == 2 ? h : 0);
                
                if (nextX >= chunkSize || nextY >= chunkSize || nextZ >= chunkSize ||
                    faceData[nextX][nextY][nextZ] == null || 
                    faceData[nextX][nextY][nextZ].merged ||
                    !canMergeFaces(faceData[nextX][nextY][nextZ], referenceFace)) {
                    validRow = false;
                    break;
                }
            }
            
            if (!validRow) break;
            maxHeight++;
        }
        
        return new Rectangle(startX, startY, startZ, maxWidth, maxHeight, axis1, axis2);
    }
    
    /**
     * Check if two faces can be merged.
     */
    private static boolean canMergeFaces(FaceData face1, FaceData face2) {
        return face1.blockType == face2.blockType &&
               face1.normal.equals(face2.normal) &&
               face1.uv[0] == face2.uv[0] && face1.uv[1] == face2.uv[1] &&
               face1.uv[2] == face2.uv[2] && face1.uv[3] == face2.uv[3] &&
               face1.lightMask == face2.lightMask;
    }
    
    /**
     * Mark rectangle cells as processed.
     */
    private static void markRectangleProcessed(boolean[][] processed, int chunkSize, 
                                             Rectangle rect, int axis1, int axis2) {
        for (int w = 0; w < rect.width; w++) {
            for (int h = 0; h < rect.height; h++) {
                int i = w;
                int j = h;
                processed[i][j] = true;
            }
        }
    }
    
    /**
     * Create a merged face from rectangle data.
     */
    private static void createMergedFace(Array<MergedFace> mergedFaces, Rectangle rect, 
                                        Vector3 normal, FaceData referenceFace) {
        mergedFaces.add(new MergedFace(
            rect.x, rect.y, rect.z,
            rect.width, rect.height,
            normal,
            referenceFace.blockType,
            referenceFace.uv,
            referenceFace.colors,
            referenceFace.lightMask
        ));
    }
    
    /**
     * Rectangle representation for greedy meshing.
     */
    private static class Rectangle {
        final int x, y, z;
        final int width, height;
        final int axis1, axis2;
        
        Rectangle(int x, int y, int z, int width, int height, int axis1, int axis2) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.width = width;
            this.height = height;
            this.axis1 = axis1;
            this.axis2 = axis2;
        }
    }
}
