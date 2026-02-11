package com.blocky.cubes.entity;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;

import com.blocky.cubes.world.ChunkManager;
import com.blocky.cubes.world.BlockWorld;

import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.scene3d.scene.SceneAsset;

/**
 * Bed entity for rendering bed models with proper rotation and part selection.
 * Handles loading the bed.gltf model and extracting Front/Back nodes.
 */
public class BedEntity {
    
    private static SceneAsset sceneAsset = null;
    private static boolean modelLoaded = false;
    
    // Model parts extracted from the loaded GLTF model
    private static Node frontNode = null;
    private static Node backNode = null;
    
    // Facing directions
    public enum Facing {
        NORTH(0, 0, -1),
        SOUTH(0, 0, 1),
        EAST(1, 0, 0),
        WEST(-1, 0, 0);
        
        public final int offsetX, offsetZ;
        public final Quaternion rotation;
        
        Facing(int offsetX, int offsetZ, int rotationAngle) {
            this.offsetX = offsetX;
            this.offsetZ = offsetZ;
            this.rotation = new Quaternion(Vector3.Y, rotationAngle);
        }
    }
    
    /**
     * Load the bed model if not already loaded.
     */
    public static void loadModel() {
        if (modelLoaded) return;
        
        try {
            // Load the GLTF file using gdx-gltf
            GLTFLoader loader = new GLTFLoader();
            sceneAsset = loader.load(Gdx.files.internal("bed.gltf"));
            
            if (sceneAsset == null || sceneAsset.scene == null) {
                throw new RuntimeException("SceneAsset or scene is null");
            }
            
            // Extract the Front and Back nodes from the model hierarchy
            frontNode = sceneAsset.scene.model.getNode("Front", true);
            backNode = sceneAsset.scene.model.getNode("Back", true);
            
            if (frontNode == null) {
                Gdx.app.error("BedEntity", "Front node not found in bed.gltf model");
            }
            if (backNode == null) {
                Gdx.app.error("BedEntity", "Back node not found in bed.gltf model");
            }
            
            modelLoaded = true;
            Gdx.app.log("BedEntity", "Successfully loaded bed model with Front and Back nodes");
        } catch (Exception e) {
            Gdx.app.error("BedEntity", "Error loading bed model: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Check if the bed model is loaded.
     */
    public static boolean isModelLoaded() {
        return modelLoaded && frontNode != null && backNode != null;
    }
    
    /**
     * Create a model instance for the bed head part.
     */
    public static ModelInstance createHeadInstance(Vector3 position, Facing facing) {
        if (!isModelLoaded()) return null;
        
        ModelInstance instance = new ModelInstance(sceneAsset.scene.model);
        instance.transform.set(position, facing.rotation);
        return instance;
    }
    
    /**
     * Create a model instance for the bed foot part.
     */
    public static ModelInstance createFootInstance(Vector3 position, Facing facing) {
        if (!isModelLoaded()) return null;
        
        ModelInstance instance = new ModelInstance(sceneAsset.scene.model);
        instance.transform.set(position, facing.rotation);
        return instance;
    }
    
    /**
     * Get the facing direction from a block type.
     * For now, we'll store facing in the block type using bit flags.
     */
    public static Facing getFacing(int blockType) {
        // Extract facing from block type (stored in higher bits)
        int facingBits = (blockType >> 8) & 0x3; // 2 bits for 4 directions
        switch (facingBits) {
            case 0: return Facing.NORTH;
            case 1: return Facing.EAST;
            case 2: return Facing.SOUTH;
            case 3: return Facing.WEST;
            default: return Facing.NORTH;
        }
    }
    
    /**
     * Create a block type with facing information.
     */
    public static int createBlockType(boolean isHead, Facing facing) {
        int baseType = isHead ? BlockWorld.BLOCK_BED_HEAD : BlockWorld.BLOCK_BED_FOOT;
        int facingBits = 0;
        
        switch (facing) {
            case NORTH: facingBits = 0; break;
            case EAST:  facingBits = 1; break;
            case SOUTH: facingBits = 2; break;
            case WEST:  facingBits = 3; break;
        }
        
        return baseType | (facingBits << 8);
    }
    
    /**
     * Check if a block type is a bed head.
     */
    public static boolean isHead(int blockType) {
        return (blockType & 0xFF) == BlockWorld.BLOCK_BED_HEAD;
    }
    
    /**
     * Check if a block type is a bed foot.
     */
    public static boolean isFoot(int blockType) {
        return (blockType & 0xFF) == BlockWorld.BLOCK_BED_FOOT;
    }
    
    /**
     * Get the opposite part of the bed.
     */
    public static int getOppositePart(int blockType) {
        if (isHead(blockType)) {
            return BlockWorld.BLOCK_BED_FOOT | (blockType & 0xFF00); // Keep facing bits
        } else {
            return BlockWorld.BLOCK_BED_HEAD | (blockType & 0xFF00); // Keep facing bits
        }
    }
    
    /**
     * Dispose of the bed model.
     */
    public static void dispose() {
        if (sceneAsset != null) {
            sceneAsset.dispose();
            sceneAsset = null;
        }
        frontNode = null;
        backNode = null;
        modelLoaded = false;
    }
}
