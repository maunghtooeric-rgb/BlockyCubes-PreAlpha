package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;

/**
 * Handles texture coordinates for greedy meshing to prevent stretching.
 * Ensures that merged faces maintain proper UV coordinates for each block.
 */
public class TextureCoordinateHandler {
    
    /**
     * Represents texture coordinates for a merged face with proper UV handling.
     */
    public static class MergedFaceUV {
        public final Vector2[] uvs; // UV coordinates for 4 vertices
        public final Color[] colors; // Colors for 4 vertices (with AO/lighting)
        
        public MergedFaceUV(Vector2[] uvs, Color[] colors) {
            this.uvs = uvs.clone();
            this.colors = colors.clone();
        }
    }
    
    /**
     * Generate proper UV coordinates for a merged face.
     * This prevents texture stretching by using single-block UV coordinates.
     */
    public static MergedFaceUV generateMergedFaceUV(GreedyMesher.MergedFace mergedFace, 
                                                   float blockSize, int tilesPerRow) {
        Vector2[] uvs = new Vector2[4];
        Color[] colors = new Color[4];
        
        // Use the original single-block UV coordinates for all merged faces
        // This prevents texture stretching and keeps faces visible
        float u0 = mergedFace.baseUV[0];
        float v0 = mergedFace.baseUV[1];
        float u1 = mergedFace.baseUV[2];
        float v1 = mergedFace.baseUV[3];
        
        // Use original UV coordinates (don't scale them)
        uvs[0] = new Vector2(u0, v0);
        uvs[1] = new Vector2(u0, v1);
        uvs[2] = new Vector2(u1, v1);
        uvs[3] = new Vector2(u1, v0);
        
        // Use original colors
        for (int i = 0; i < 4; i++) {
            colors[i] = new Color(mergedFace.colors[i]);
        }
        
        return new MergedFaceUV(uvs, colors);
    }
    
    /**
     * Convert merged face UV data to actual vertex positions.
     */
    public static void addMergedFaceToMesh(ChunkMeshData meshData, GreedyMesher.MergedFace mergedFace,
                                          float blockSize, int tilesPerRow) {
        MergedFaceUV uvData = generateMergedFaceUV(mergedFace, blockSize, tilesPerRow);
        
        // Calculate the four corners of the merged face
        float x1 = mergedFace.x * blockSize;
        float y1 = mergedFace.y * blockSize;
        float z1 = mergedFace.z * blockSize;
        float x2 = (mergedFace.x + mergedFace.width) * blockSize;
        float y2 = (mergedFace.y + mergedFace.height) * blockSize;
        float z2 = (mergedFace.z + mergedFace.height) * blockSize;
        
        // Determine face orientation based on normal
        Vector3 n = mergedFace.normal;
        
        if (n.y == 1) { // Top face
            meshData.addFace(
                new Vector3(x1, y2, z1), new Vector3(x1, y2, z2),
                new Vector3(x2, y2, z2), new Vector3(x2, y2, z1),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        } else if (n.y == -1) { // Bottom face
            meshData.addFace(
                new Vector3(x1, y1, z1), new Vector3(x2, y1, z1),
                new Vector3(x2, y1, z2), new Vector3(x1, y1, z2),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        } else if (n.x == 1) { // Right face
            meshData.addFace(
                new Vector3(x2, y1, z1), new Vector3(x2, y2, z1),
                new Vector3(x2, y2, z2), new Vector3(x2, y1, z2),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        } else if (n.x == -1) { // Left face
            meshData.addFace(
                new Vector3(x1, y1, z2), new Vector3(x1, y2, z2),
                new Vector3(x1, y2, z1), new Vector3(x1, y1, z1),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        } else if (n.z == 1) { // Front face
            meshData.addFace(
                new Vector3(x1, y1, z2), new Vector3(x2, y1, z2),
                new Vector3(x2, y2, z2), new Vector3(x1, y2, z2),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        } else if (n.z == -1) { // Back face
            meshData.addFace(
                new Vector3(x1, y1, z1), new Vector3(x1, y2, z1),
                new Vector3(x2, y2, z1), new Vector3(x2, y1, z1),
                n, uvData.colors[0], uvData.colors[1], uvData.colors[2], uvData.colors[3],
                uvData.uvs[0].x, uvData.uvs[0].y, uvData.uvs[2].x, uvData.uvs[2].y
            );
        }
    }
}
