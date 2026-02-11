package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;

import com.blocky.cubes.entity.BedEntity;

/**
 * Manages bed model instances for rendering.
 * Beds are rendered as 3D models, not as chunk meshes.
 */
public class BedManager {
    
    // Array of bed model instances
    private final Array<ModelInstance> bedInstances;
    
    public BedManager() {
        this.bedInstances = new Array<>();
    }
    
    /**
     * Add a bed instance to be rendered.
     */
    public void addBed(int x, int y, int z, int blockType) {
        if (!BedEntity.isModelLoaded()) {
            return;
        }
        
        // Get facing direction from block type
        BedEntity.Facing facing = BedEntity.getFacing(blockType);
        
        // Create position vector
        Vector3 position = new Vector3(x, y, z);
        
        // Create appropriate model instance
        ModelInstance instance;
        if (BedEntity.isHead(blockType)) {
            instance = BedEntity.createHeadInstance(position, facing);
        } else {
            instance = BedEntity.createFootInstance(position, facing);
        }
        
        if (instance != null) {
            bedInstances.add(instance);
        }
    }
    
    /**
     * Remove bed instances at the given position.
     */
    public void removeBed(int x, int y, int z) {
        // Remove any bed instances at this position
        for (int i = bedInstances.size - 1; i >= 0; i--) {
            ModelInstance instance = bedInstances.get(i);
            Vector3 pos = instance.transform.getTranslation(new Vector3());
            if ((int)pos.x == x && (int)pos.y == y && (int)pos.z == z) {
                bedInstances.removeIndex(i);
            }
        }
    }
    
    /**
     * Clear all bed instances.
     */
    public void clear() {
        bedInstances.clear();
    }
    
    /**
     * Get all bed instances for rendering.
     */
    public Array<ModelInstance> getBedInstances() {
        return bedInstances;
    }
    
    /**
     * Get the number of bed instances.
     */
    public int getBedCount() {
        return bedInstances.size;
    }
}
