package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.blocky.cubes.render.CloudMeshGenerator.CloudMesh;

/**
 * Renders and manages cloud entities with efficient performance.
 * Handles cloud lifecycle, positioning, and rendering.
 */
public class CloudRenderer {
    
    private final CloudMeshGenerator meshGenerator;
    private final Array<CloudInstance> clouds;
    private final ModelBatch modelBatch;
    private final Environment environment;
    private final Pool<CloudInstance> cloudPool;
    
    // Cloud generation parameters
    private final float cloudGenerationRadius;
    private final int maxClouds;
    private final float cloudDensity;
    
    // Performance tracking
    private long lastGenerationTime = 0;
    private final long generationInterval = 2000; // Generate clouds every 2 seconds
    
    /**
     * Cloud instance wrapper for rendering.
     */
    private static class CloudInstance implements Pool.Poolable {
        ModelInstance modelInstance;
        Vector3 position;
        Vector3 velocity;
        float scale;
        float lifeTime;
        boolean active;
        
        public CloudInstance() {
            this.velocity = new Vector3();
            this.position = new Vector3();
        }
        
        @Override
        public void reset() {
            if (modelInstance != null && modelInstance.model != null) {
                modelInstance.model.dispose();
            }
            modelInstance = null;
            position.setZero();
            velocity.setZero();
            scale = 1.0f;
            lifeTime = 0.0f;
            active = false;
        }
    }
    
    /**
     * Initialize cloud renderer.
     * @param modelBatch Model batch for rendering
     * @param environment Rendering environment
     * @param cloudGenerationRadius Radius around player to generate clouds
     * @param maxClouds Maximum number of clouds to maintain
     * @param cloudDensity Cloud density factor (0.0 to 1.0)
     */
    public CloudRenderer(ModelBatch modelBatch, Environment environment, 
                        float cloudGenerationRadius, int maxClouds, float cloudDensity) {
        this.modelBatch = modelBatch;
        this.environment = environment;
        this.cloudGenerationRadius = cloudGenerationRadius;
        this.maxClouds = maxClouds;
        this.cloudDensity = cloudDensity;
        
        this.meshGenerator = new CloudMeshGenerator(16, 0.02f, 0.4f); // 16x16 grid, scale 0.02, threshold 0.4
        this.clouds = new Array<>(maxClouds);
        this.cloudPool = new Pool<CloudInstance>(maxClouds) {
            @Override
            protected CloudInstance newObject() {
                return new CloudInstance();
            }
        };
    }
    
    /**
     * Update cloud positions and generate new clouds as needed.
     * @param playerPosition Current player position
     * @param deltaTime Time since last frame
     */
    public void update(Vector3 playerPosition, float deltaTime) {
        // Update existing clouds
        updateClouds(deltaTime);
        
        // Remove clouds that are too far or expired
        removeDistantClouds(playerPosition);
        
        // Generate new clouds if needed
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastGenerationTime > generationInterval && clouds.size < maxClouds) {
            generateNewClouds(playerPosition);
            lastGenerationTime = currentTime;
        }
    }
    
    /**
     * Render all active clouds.
     */
    public void render(com.badlogic.gdx.graphics.Camera camera) {
        modelBatch.begin(camera);
        
        for (CloudInstance cloud : clouds) {
            if (cloud.active && cloud.modelInstance != null) {
                modelBatch.render(cloud.modelInstance);
            }
        }
        
        modelBatch.end();
    }
    
    /**
     * Update positions and lifetimes of existing clouds.
     */
    private void updateClouds(float deltaTime) {
        for (int i = clouds.size - 1; i >= 0; i--) {
            CloudInstance cloud = clouds.get(i);
            
            if (!cloud.active) {
                clouds.removeIndex(i);
                cloudPool.free(cloud);
                continue;
            }
            
            // Update position
            cloud.position.add(cloud.velocity.x * deltaTime, 0, cloud.velocity.z * deltaTime);
            cloud.modelInstance.transform.setToTranslation(cloud.position);
            cloud.modelInstance.transform.scale(cloud.scale, cloud.scale, cloud.scale);
            
            // Update lifetime
            cloud.lifeTime += deltaTime;
            
            // Remove old clouds (lifetime > 5 minutes)
            if (cloud.lifeTime > 300.0f) {
                cloud.active = false;
            }
        }
    }
    
    /**
     * Remove clouds that are too far from the player.
     */
    private void removeDistantClouds(Vector3 playerPosition) {
        for (int i = clouds.size - 1; i >= 0; i--) {
            CloudInstance cloud = clouds.get(i);
            
            float distance = cloud.position.dst2(playerPosition);
            float maxDistance = cloudGenerationRadius * cloudGenerationRadius;
            
            if (distance > maxDistance) {
                cloud.active = false;
            }
        }
    }
    
    /**
     * Generate new clouds around the player.
     */
    private void generateNewClouds(Vector3 playerPosition) {
        int cloudsToGenerate = Math.min(3, maxClouds - clouds.size); // Generate up to 3 clouds at once
        
        for (int i = 0; i < cloudsToGenerate; i++) {
            // Random position within generation radius
            float angle = (float)(Math.random() * Math.PI * 2);
            float distance = cloudGenerationRadius * 0.7f + (float)(Math.random() * cloudGenerationRadius * 0.3f);
            
            float cloudX = playerPosition.x + (float)(Math.cos(angle) * distance);
            float cloudZ = playerPosition.z + (float)(Math.sin(angle) * distance);
            
            // Generate cloud mesh
            CloudMesh cloudMesh = meshGenerator.generateCloud(cloudX, cloudZ, System.currentTimeMillis() + i);
            
            if (cloudMesh != null) {
                // Create cloud instance
                CloudInstance cloudInstance = cloudPool.obtain();
                cloudInstance.modelInstance = new ModelInstance(cloudMesh.model);
                cloudInstance.position.set(cloudMesh.position);
                cloudInstance.velocity.set(cloudMesh.velocity.x, 0, cloudMesh.velocity.y);
                cloudInstance.scale = cloudMesh.scale;
                cloudInstance.lifeTime = 0.0f;
                cloudInstance.active = true;
                
                // Set initial transform
                cloudInstance.modelInstance.transform.setToTranslation(cloudInstance.position);
                cloudInstance.modelInstance.transform.scale(cloudInstance.scale, cloudInstance.scale, cloudInstance.scale);
                
                clouds.add(cloudInstance);
            }
        }
    }
    
    /**
     * Get current cloud count.
     */
    public int getCloudCount() {
        int count = 0;
        for (CloudInstance cloud : clouds) {
            if (cloud.active) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * Dispose of all cloud resources.
     */
    public void dispose() {
        for (CloudInstance cloud : clouds) {
            cloudPool.free(cloud);
        }
        clouds.clear();
        cloudPool.clear();
    }
}
