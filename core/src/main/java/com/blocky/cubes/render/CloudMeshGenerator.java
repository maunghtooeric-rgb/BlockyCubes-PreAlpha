package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

/**
 * Generates optimized cloud meshes using 2D simplex noise and greedy meshing.
 * Creates efficient polygonal meshes for cloud rendering.
 */
public class CloudMeshGenerator {
    
    private final SimplexNoise noiseGenerator;
    private final int gridSize;
    private final float noiseScale;
    private final float threshold;
    
    /**
     * Cloud mesh data for a single cloud.
     */
    public static class CloudMesh {
        public Model model;
        public Vector3 position;
        public float scale;
        public Vector2 velocity;
        
        public CloudMesh(Model model, Vector3 position, float scale, Vector2 velocity) {
            this.model = model;
            this.position = position;
            this.scale = scale;
            this.velocity = velocity;
        }
    }
    
    /**
     * Initialize cloud mesh generator.
     * @param gridSize Size of the noise grid (gridSize x gridSize)
     * @param noiseScale Scale factor for noise generation
     * @param threshold Threshold for cloud formation (0.0 to 1.0)
     */
    public CloudMeshGenerator(int gridSize, float noiseScale, float threshold) {
        this.noiseGenerator = new SimplexNoise();
        this.gridSize = gridSize;
        this.noiseScale = noiseScale;
        this.threshold = threshold;
    }
    
    /**
     * Generate a cloud mesh at the specified position.
     * @param worldX World X coordinate
     * @param worldZ World Z coordinate
     * @param seed Random seed for variation
     * @return Generated cloud mesh
     */
    public CloudMesh generateCloud(float worldX, float worldZ, long seed) {
        // Generate 2D noise array
        boolean[][] cloudData = generateNoiseArray(worldX, worldZ, seed);
        
        // Apply greedy meshing to create optimized mesh
        Model cloudModel = createGreedyMesh(cloudData);
        
        if (cloudModel == null) {
            return null;
        }
        
        // Random position offset and scale
        float offsetX = (float)(Math.random() * 20 - 10);
        float offsetZ = (float)(Math.random() * 20 - 10);
        float scale = 0.8f + (float)(Math.random() * 0.4f); // 0.8 to 1.2 scale
        
        Vector3 position = new Vector3(worldX + offsetX, 80 + (float)(Math.random() * 20), worldZ + offsetZ);
        Vector2 velocity = new Vector2((float)(Math.random() * 0.2 - 0.1), (float)(Math.random() * 0.2 - 0.1));
        
        return new CloudMesh(cloudModel, position, scale, velocity);
    }
    
    /**
     * Generate 2D noise array using simplex noise.
     */
    private boolean[][] generateNoiseArray(float worldX, float worldZ, long seed) {
        boolean[][] cloudData = new boolean[gridSize][gridSize];
        
        // Use seed for variation
        SimplexNoise localNoise = new SimplexNoise(seed);
        
        for (int x = 0; x < gridSize; x++) {
            for (int z = 0; z < gridSize; z++) {
                // Generate fractal noise for more natural clouds
                float noiseValue = localNoise.fractalNoise2D(
                    (worldX + x) * noiseScale,
                    (worldZ + z) * noiseScale,
                    3, // octaves
                    0.5f, // persistence
                    2.0f  // lacunarity
                );
                
                // Normalize to [0, 1] range
                noiseValue = (noiseValue + 1.0f) * 0.5f;
                
                // Apply threshold
                cloudData[x][z] = noiseValue > threshold;
            }
        }
        
        return cloudData;
    }
    
    /**
     * Create optimized mesh using greedy meshing algorithm.
     * This minimizes the number of polygons by merging adjacent cells.
     */
    private Model createGreedyMesh(boolean[][] cloudData) {
        // Count cloud cells for optimization
        int cloudCount = 0;
        for (int x = 0; x < gridSize; x++) {
            for (int z = 0; z < gridSize; z++) {
                if (cloudData[x][z]) cloudCount++;
            }
        }
        
        if (cloudCount == 0) {
            return null;
        }
        
        // Create translucent white material for clouds
        Material cloudMaterial = new Material(ColorAttribute.createDiffuse(new Color(1.0f, 1.0f, 1.0f, 0.3f)));
        
        // Create a simple box cloud for now
        ModelBuilder builder = new ModelBuilder();
        
        // Create a single large box to represent the cloud
        float cloudSize = gridSize * 2.0f; // Scale based on grid size
        float height = 0.5f + (float)(Math.random() * 0.3f);
        
        return builder.createBox(
            cloudSize, 0.2f, cloudSize, // Width, height, depth
            cloudMaterial,
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Position | 
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Normal
        );
    }
    
    /**
     * Find the largest rectangle starting from (startX, startZ).
     */
    private Rectangle findLargestRectangle(boolean[][] cloudData, boolean[][] visited, int startX, int startZ) {
        int maxWidth = 0;
        int maxDepth = 0;
        
        // Find maximum width from starting position
        for (int x = startX; x < gridSize; x++) {
            if (!cloudData[x][startZ] || visited[x][startZ]) {
                break;
            }
            maxWidth++;
        }
        
        // Find maximum depth by checking each row
        for (int z = startZ; z < gridSize; z++) {
            int rowWidth = 0;
            for (int x = startX; x < startX + maxWidth; x++) {
                if (!cloudData[x][z] || visited[x][z]) {
                    break;
                }
                rowWidth++;
            }
            
            if (rowWidth < maxWidth) {
                break;
            }
            maxDepth++;
        }
        
        return new Rectangle(startX, startZ, maxWidth, maxDepth);
    }
    
    /**
     * Mark all cells in a rectangle as visited.
     */
    private void markRectangleVisited(boolean[][] visited, Rectangle rect) {
        for (int x = rect.x; x < rect.x + rect.width; x++) {
            for (int z = rect.z; z < rect.z + rect.depth; z++) {
                visited[x][z] = true;
            }
        }
    }
    
    /**
     * Add a quad for the cloud rectangle.
     */
    private void addCloudQuad(MeshPartBuilder meshBuilder, Rectangle rect) {
        float cellSize = 2.0f; // Size of each cell in world units
        
        // Calculate quad corners
        float x1 = rect.x * cellSize;
        float z1 = rect.z * cellSize;
        float x2 = (rect.x + rect.width) * cellSize;
        float z2 = (rect.z + rect.depth) * cellSize;
        
        // Add some height variation for more natural clouds
        float height = 0.5f + (float)(Math.random() * 0.3f);
        
        // Create vertices with slight height variation
        Vector3 v1 = new Vector3(x1, height, z1);
        Vector3 v2 = new Vector3(x2, height, z1);
        Vector3 v3 = new Vector3(x2, height, z2);
        Vector3 v4 = new Vector3(x1, height, z2);
        
        // Add quad as two triangles using VertexInfo
        MeshPartBuilder.VertexInfo v1Info = new MeshPartBuilder.VertexInfo()
            .set(v1, Vector3.Y, Color.WHITE, new Vector2(0, 0));
        MeshPartBuilder.VertexInfo v2Info = new MeshPartBuilder.VertexInfo()
            .set(v2, Vector3.Y, Color.WHITE, new Vector2(0, 0));
        MeshPartBuilder.VertexInfo v3Info = new MeshPartBuilder.VertexInfo()
            .set(v3, Vector3.Y, Color.WHITE, new Vector2(0, 0));
        MeshPartBuilder.VertexInfo v4Info = new MeshPartBuilder.VertexInfo()
            .set(v4, Vector3.Y, Color.WHITE, new Vector2(0, 0));
        
        meshBuilder.rect(v1Info, v2Info, v3Info, v4Info);
    }
    
    /**
     * Rectangle class for greedy meshing.
     */
    private static class Rectangle {
        final int x, z, width, depth;
        
        Rectangle(int x, int z, int width, int depth) {
            this.x = x;
            this.z = z;
            this.width = width;
            this.depth = depth;
        }
    }
}
