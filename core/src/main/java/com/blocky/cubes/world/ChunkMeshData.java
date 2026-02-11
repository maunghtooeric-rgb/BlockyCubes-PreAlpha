package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Holds raw mesh data that can be built on a background thread.
 * This data is then used on the main thread to create the actual OpenGL mesh.
 * 
 * Thread-safe: Built entirely on background thread, consumed on main thread.
 */
public class ChunkMeshData {
    
    // Material IDs
    public static final int MAT_ATLAS = 0;
    public static final int MAT_DEAD_BUSH = 1;
    public static final int MAT_FERN = 2;
    public static final int MAT_FLOWER = 3;
    public static final int MAT_GRASS = 4;
    public static final int MAT_WATER = 5;  // Water material (transparent)
    public static final int MAT_LEAVES = 6; // Leaves material (transparent)
    
    /**
     * A single vertex with all its attributes.
     */
    public static class Vertex {
        public final Vector3 position;
        public final Vector3 normal;
        public final Color color;
        public final Vector2 uv;
        
        public Vertex(Vector3 position, Vector3 normal, Color color, Vector2 uv) {
            this.position = new Vector3(position);
            this.normal = new Vector3(normal);
            this.color = new Color(color);
            this.uv = new Vector2(uv);
        }
    }
    
    /**
     * A quad face (4 vertices forming 2 triangles).
     */
    public static class Face {
        public final Vertex v1, v2, v3, v4;
        public final int materialId;
        
        public Face(Vertex v1, Vertex v2, Vertex v3, Vertex v4, int materialId) {
            this.v1 = v1;
            this.v2 = v2;
            this.v3 = v3;
            this.v4 = v4;
            this.materialId = materialId;
        }
    }
    
    private final List<Face> faces = new ArrayList<>();
    private final List<Face> transparentFaces = new ArrayList<>();  // Separate list for water/glass
    private final int chunkX;
    private final int chunkZ;
    
    public ChunkMeshData(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }
    
    /**
     * Add a quad face to the mesh data.
     */
    public void addFace(Vector3 p1, Vector3 p2, Vector3 p3, Vector3 p4,
                        Vector3 normal, Color c1, Color c2, Color c3, Color c4,
                        float uvU0, float uvV0, float uvU1, float uvV1) {
        addFace(p1, p2, p3, p4, normal, c1, c2, c3, c4, uvU0, uvV0, uvU1, uvV1, MAT_ATLAS);
    }
    
    /**
     * Add a quad face to the mesh data with a specific material.
     */
    public void addFace(Vector3 p1, Vector3 p2, Vector3 p3, Vector3 p4,
                        Vector3 normal, Color c1, Color c2, Color c3, Color c4,
                        float uvU0, float uvV0, float uvU1, float uvV1, int materialId) {
        Vertex vert1 = new Vertex(p1, normal, c1, new Vector2(uvU0, uvV0));
        Vertex vert2 = new Vertex(p2, normal, c2, new Vector2(uvU0, uvV1));
        Vertex vert3 = new Vertex(p3, normal, c3, new Vector2(uvU1, uvV1));
        Vertex vert4 = new Vertex(p4, normal, c4, new Vector2(uvU1, uvV0));
        faces.add(new Face(vert1, vert2, vert3, vert4, materialId));
    }
    
    /**
     * Get all faces in this mesh data.
     */
    public List<Face> getFaces() {
        return faces;
    }
    
    /**
     * Check if this mesh has any faces.
     */
    public boolean hasFaces() {
        return !faces.isEmpty();
    }
    
    /**
     * Get the total number of vertices (faces * 4).
     */
    public int getVertexCount() {
        return faces.size() * 4;
    }
    
    /**
     * Get the total number of indices (faces * 6, two triangles per face).
     */
    public int getIndexCount() {
        return faces.size() * 6;
    }
    
    public int getChunkX() { return chunkX; }
    public int getChunkZ() { return chunkZ; }
    
    /**
     * Clear all data to free memory.
     */
    public void clear() {
        faces.clear();
        transparentFaces.clear();
    }
    
    /**
     * Add a transparent face (water, glass) to the mesh data.
     */
    public void addTransparentFace(Vector3 p1, Vector3 p2, Vector3 p3, Vector3 p4,
                                   Vector3 normal, Color c1, Color c2, Color c3, Color c4,
                                   float uvU0, float uvV0, float uvU1, float uvV1, int materialId) {
        Vertex vert1 = new Vertex(p1, normal, c1, new Vector2(uvU0, uvV0));
        Vertex vert2 = new Vertex(p2, normal, c2, new Vector2(uvU0, uvV1));
        Vertex vert3 = new Vertex(p3, normal, c3, new Vector2(uvU1, uvV1));
        Vertex vert4 = new Vertex(p4, normal, c4, new Vector2(uvU1, uvV0));
        transparentFaces.add(new Face(vert1, vert2, vert3, vert4, materialId));
    }
    
    /**
     * Get all transparent faces (water, glass).
     */
    public List<Face> getTransparentFaces() {
        return transparentFaces;
    }
    
    /**
     * Check if this mesh has any transparent faces.
     */
    public boolean hasTransparentFaces() {
        return !transparentFaces.isEmpty();
    }
    
    /**
     * Get the total transparent vertex count.
     */
    public int getTransparentVertexCount() {
        return transparentFaces.size() * 4;
    }
    
    /**
     * Get the total transparent index count.
     */
    public int getTransparentIndexCount() {
        return transparentFaces.size() * 6;
    }
    
    /**
     * Build Model instances from this mesh data.
     * This method creates the actual OpenGL models from the cached mesh data.
     */
    public Array<Model> buildModels() {
        Array<Model> models = new Array<>();
        
        if (faces.isEmpty()) {
            return models;
        }
        
        ModelBuilder builder = new ModelBuilder();
        builder.begin();
        
        // Group faces by material ID
        Map<Integer, List<Face>> groupedFaces = new HashMap<>();
        for (Face face : faces) {
            groupedFaces.computeIfAbsent(face.materialId, k -> new ArrayList<>()).add(face);
        }
        
        // Create a mesh part for each material group
        for (Map.Entry<Integer, List<Face>> entry : groupedFaces.entrySet()) {
            int materialId = entry.getKey();
            List<Face> materialFaces = entry.getValue();
            
            if (materialFaces.isEmpty()) continue;
            
            // Create material
            Material material = createMaterial(materialId);
            
            // Create mesh part
            MeshPartBuilder meshBuilder = builder.part("chunk_part_" + materialId, 
                com.badlogic.gdx.graphics.GL20.GL_TRIANGLES, 
                Usage.Position | Usage.Normal | Usage.ColorPacked | Usage.TextureCoordinates, 
                material);
            
            // Add faces to mesh
            for (Face face : materialFaces) {
                // Add two triangles per quad face
                addFaceToMesh(meshBuilder, face);
            }
        }
        
        Model model = builder.end();
        models.add(model);
        
        return models;
    }
    
    /**
     * Create material for the given material ID.
     */
    private Material createMaterial(int materialId) {
        switch (materialId) {
            case MAT_ATLAS:
                // This would need access to the texture atlas - for now, use basic material
                return new Material(ColorAttribute.createDiffuse(Color.WHITE));
            case MAT_DEAD_BUSH:
                return new Material(ColorAttribute.createDiffuse(new Color(0.8f, 0.7f, 0.5f, 1f)));
            case MAT_FERN:
                return new Material(ColorAttribute.createDiffuse(new Color(0.2f, 0.8f, 0.2f, 1f)));
            case MAT_FLOWER:
                return new Material(ColorAttribute.createDiffuse(new Color(1f, 0.8f, 0.2f, 1f)));
            case MAT_GRASS:
                return new Material(ColorAttribute.createDiffuse(new Color(0.2f, 0.9f, 0.1f, 1f)));
            default:
                return new Material(ColorAttribute.createDiffuse(Color.WHITE));
        }
    }
    
    /**
     * Add a quad face to the mesh builder.
     */
    private void addFaceToMesh(MeshPartBuilder meshBuilder, Face face) {
        // Create VertexInfo objects for each vertex
        MeshPartBuilder.VertexInfo v1 = new MeshPartBuilder.VertexInfo()
            .set(face.v1.position, face.v1.normal, face.v1.color, face.v1.uv);
        MeshPartBuilder.VertexInfo v2 = new MeshPartBuilder.VertexInfo()
            .set(face.v2.position, face.v2.normal, face.v2.color, face.v2.uv);
        MeshPartBuilder.VertexInfo v3 = new MeshPartBuilder.VertexInfo()
            .set(face.v3.position, face.v3.normal, face.v3.color, face.v3.uv);
        MeshPartBuilder.VertexInfo v4 = new MeshPartBuilder.VertexInfo()
            .set(face.v4.position, face.v4.normal, face.v4.color, face.v4.uv);
        
        // Add quad as two triangles using VertexInfo
        meshBuilder.rect(v1, v2, v3, v4);
    }
}
