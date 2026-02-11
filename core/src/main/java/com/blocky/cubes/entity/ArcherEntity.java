package com.blocky.cubes.entity;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g3d.utils.AnimationController;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.blocky.cubes.world.ChunkManager;

import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.scene3d.scene.SceneAsset;

/**
 * Hostile Archer entity that shoots arrows at the player.
 * Spawns during day and night, detects player from 20 blocks away,
 * and shoots when in 3-7 block range.
 */
public class ArcherEntity extends Entity {
    // Model constants (same as Zombie)
    private static final String ARCHER_MODEL_FILE = "Archer.gltf";
    
    // Archer constants
    private static final float DETECTION_RANGE_BLOCKS = 20f;
    private static final float CHASE_RANGE_BLOCKS = 30f;
    private static final float SHOOT_MIN_RANGE_BLOCKS = 1f;
    private static final float SHOOT_MAX_RANGE_BLOCKS = 5f;
    private static final float ARROW_DAMAGE = 3f;
    private static final float SHOOT_COOLDOWN = 2.0f; // seconds between shots
    private static final float ARROW_SPEED_BLOCKS = 15f;
    private static final float ARROW_LIFETIME = 3f; // seconds
    
    // Movement constants (same as Zombie)
    private static final float WALK_SPEED_BLOCKS = 4f;
    private static final float JUMP_SPEED_BLOCKS = 4f;
    private static final float WANDER_RADIUS_BLOCKS = 8f;
    private static final float WANDER_CHANGE_TIME = 3f;
    private static final float ROTATION_SPEED = 5f; // degrees/sec (interpolated)
    
    // Archer state
    private float shootCooldown = 0f;
    private float wanderTimer = 0f;
    private final Vector3 wanderTarget = new Vector3();
    private boolean isWalking = false;
    private float animationTime = 0f;
    
    // AI refinement variables
    private float strafeTimer = 0f;
    private boolean isStrafing = false;
    private final Vector3 strafeDirection = new Vector3();
    private static final float STRAFE_INTERVAL = 5.5f; // 5-6 seconds
    private static final float STRAFE_DURATION = 1.0f;
    
    // Calculated ranges based on actual block size
    private final float detectionRange;
    private final float chaseRange;
    private final float shootMinRange;
    private final float shootMaxRange;
    private final float arrowSpeed;
    private final float walkSpeed;
    private final float jumpSpeed;
    private final float wanderRadius;
    
    // Model and animation
    private AnimationController animationController;
    private SceneAsset sceneAsset;
    private boolean modelLoaded = false;
    private boolean useFallbackModel = false;
    
    // Callback for player damage
    public interface PlayerDamageCallback {
        void onPlayerDamaged(float damage);
    }
    private PlayerDamageCallback damageCallback;
    
    // Arrow entities
    private final java.util.List<Arrow> arrows = new java.util.ArrayList<>();
    
    public ArcherEntity(ChunkManager world, float x, float y, float z, float blockSize) {
        super(world, blockSize);
        this.position.set(x, y, z);
        this.wanderTarget.set(x, y, z);
        this.wanderTimer = 0f;
        
        // Initialize calculated ranges
        this.detectionRange = DETECTION_RANGE_BLOCKS * blockSize;
        this.chaseRange = CHASE_RANGE_BLOCKS * blockSize;
        this.shootMinRange = SHOOT_MIN_RANGE_BLOCKS * blockSize;
        this.shootMaxRange = SHOOT_MAX_RANGE_BLOCKS * blockSize;
        this.arrowSpeed = ARROW_SPEED_BLOCKS * blockSize;
        this.walkSpeed = WALK_SPEED_BLOCKS * blockSize;
        this.jumpSpeed = JUMP_SPEED_BLOCKS * blockSize;
        this.wanderRadius = WANDER_RADIUS_BLOCKS * blockSize;
        
        // Set collision box dimensions (same as Zombie)
        this.width = 0.9f; // MODEL_WIDTH - increased for wider appearance
        this.height = 1.8f; // MODEL_HEIGHT from Zombie
        this.depth = 0.6f; // MODEL_DEPTH from Zombie

        // Set hitbox dimensions (Full model)
        this.hitboxRadius = 0.6f / 2f; // 0.3f
        this.hitboxHeight = 1.8f; // 1.8f

        // Set Archer health
        setHealth(10);
        
        // Load the GLTF model (same as Zombie pattern)
        loadModel();
    }
    
    /**
     * Load the GLTF model from file using gdx-gltf.
     * BlockBench models need special handling of the scene hierarchy.
     */
    private void loadModel() {
        try {
            // Load the GLTF file using gdx-gltf
            GLTFLoader loader = new GLTFLoader();
            sceneAsset = loader.load(Gdx.files.internal(ARCHER_MODEL_FILE));
            
            if (sceneAsset == null || sceneAsset.scene == null) {
                throw new RuntimeException("SceneAsset or scene is null");
            }
            
            // For gdx-gltf, we need to use the scene's model directly
            // BlockBench models preserve node hierarchy in the model
            model = new com.badlogic.gdx.graphics.g3d.ModelInstance(sceneAsset.scene.model);
            
            // Position at origin (0, 0, 0) - transform will be applied in updateModelTransform
            model.transform.idt(); // Identity matrix
            
            // Setup animation controller for the model
            animationController = new AnimationController(model);
            
            // Log available animations for debugging
            if (sceneAsset.scene.model.animations.size > 0) {
                Gdx.app.log("ArcherEntity", "Available animations:");
                for (com.badlogic.gdx.graphics.g3d.model.Animation anim : sceneAsset.scene.model.animations) {
                    Gdx.app.log("ArcherEntity", "  - " + anim.id);
                }
                // Try to play walk animation if available
                if (sceneAsset.scene.model.getAnimation("walk") != null) {
                    animationController.setAnimation("walk", -1, 1f, null);
                }
            } else {
                Gdx.app.log("ArcherEntity", "No animations found in model");
            }
            
            Gdx.app.log("ArcherEntity", "Successfully loaded " + ARCHER_MODEL_FILE + " model");
            Gdx.app.log("ArcherEntity", "Model has " + sceneAsset.scene.model.meshes.size + " meshes");
            modelLoaded = true;
        } catch (Exception e) {
            Gdx.app.error("ArcherEntity", "Failed to load " + ARCHER_MODEL_FILE + ": " + e.getMessage());
            // Create a fallback placeholder if model fails to load
            createFallbackModel();
        }
    }
    
    /**
     * Creates a simple fallback model if GLTF loading fails (same as Zombie pattern).
     */
    private void createFallbackModel() {
        com.badlogic.gdx.graphics.g3d.utils.ModelBuilder mb = new com.badlogic.gdx.graphics.g3d.utils.ModelBuilder();
        com.badlogic.gdx.graphics.g3d.Material mat = new com.badlogic.gdx.graphics.g3d.Material(
            com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute.createDiffuse(
                new com.badlogic.gdx.graphics.Color(0.8f, 0.4f, 0.2f, 1f) // Archer orange/brown
            )
        );
        
        float s = blockSize;
        com.badlogic.gdx.graphics.g3d.Model fallback = mb.createBox(
            0.9f * s, 1.8f * s, 0.6f * s, // Wider fallback model
            mat,
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Position | 
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Normal
        );
        
        model = new com.badlogic.gdx.graphics.g3d.ModelInstance(fallback);
        useFallbackModel = true;
        Gdx.app.log("ArcherEntity", "Created fallback model");
    }
    
    public void setPlayerDamageCallback(PlayerDamageCallback callback) {
        this.damageCallback = callback;
    }
    
    @Override
    public void updateLogic(float delta) {
        animationTime += delta;
        
        // Update shoot cooldown
        if (shootCooldown > 0) {
            shootCooldown -= delta;
        }
        
        // Update arrows
        updateArrows(delta);
        
        // Update animations
        if (animationController != null && modelLoaded && !useFallbackModel) {
            updateAnimations(delta);
        }
        
        // AI behavior
        float desiredYaw = yaw;
        if (targetPos != null) {
            float distance = position.dst(targetPos);
            
            // Calculate rotation towards player or movement
            if (isWalking && (Math.abs(velocity.x) > 0.1f || Math.abs(velocity.y) > 0.1f)) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)) + 180f;
            } else {
                desiredYaw = getAngleToTarget() + 180f;
            }

            if (distance <= detectionRange) {
                // Player detected - chase and shoot
                chasePlayer(distance);
            } else if (distance <= chaseRange) {
                // Player in range but not detected - wander
                wander(delta);
            } else {
                // Player too far - wander
                wander(delta);
            }
        } else {
            // No player target - wander
            wander(delta);
            if (isWalking && (Math.abs(velocity.x) > 0.1f || Math.abs(velocity.z) > 0.1f)) {
                desiredYaw = (float) Math.toDegrees(Math.atan2(velocity.x, velocity.z)) + 180f;
            }
        }

        // Smoothly rotate towards desired yaw
        yaw = com.badlogic.gdx.math.MathUtils.lerpAngleDeg(yaw, desiredYaw, delta * ROTATION_SPEED);
    }
    
    @Override
    protected void updateModelTransform() {
        if (model == null) return;

        // Reset transform and rebuild it properly
        model.transform.idt();
        
        // Translate to entity position
        model.transform.setToTranslation(position);

        // Scale the model - BlockBench exports are typically 1 unit tall
        // Scale to match blockSize
        model.transform.scale(blockSize * 1.6f, blockSize * 1.6f, blockSize * 1.6f);

        // Rotate to face movement direction (using smoothly interpolated yaw)
        model.transform.rotate(com.badlogic.gdx.math.Vector3.Y, yaw);
    }
    
    /**
     * Update animations based on entity state.
     */
    private void updateAnimations(float delta) {
        if (animationController == null) return;
        
        // Just update the animation controller for now
        // The GLTF model should handle its own animations
        animationController.update(delta);
    }
    
    private void chasePlayer(float distance) {
        // Update strafe timer
        strafeTimer += Gdx.graphics.getDeltaTime();
        
        if (isStrafing) {
            if (strafeTimer >= STRAFE_DURATION) {
                isStrafing = false;
                strafeTimer = 0f;
            } else {
                // Continue strafing
                velocity.x = strafeDirection.x * walkSpeed;
                velocity.z = strafeDirection.z * walkSpeed;
                isWalking = true;
                
                if (shouldJump()) {
                    velocity.y = jumpSpeed;
                }
            }
        } else if (strafeTimer >= STRAFE_INTERVAL) {
            // Start strafing/retreating
            isStrafing = true;
            strafeTimer = 0f;
            
            // Choose a direction: either back or side
            strafeDirection.set(position).sub(targetPos);
            strafeDirection.y = 0;
            strafeDirection.nor();
            
            // Randomly add some side movement
            if (Math.random() > 0.5) {
                float temp = strafeDirection.x;
                strafeDirection.x = -strafeDirection.z;
                strafeDirection.z = temp;
            } else {
                float temp = strafeDirection.x;
                strafeDirection.x = strafeDirection.z;
                strafeDirection.z = -temp;
            }
        } else {
            // Regular behavior: lock in place if in range, chase if too far, back up if too close
            if (distance > shootMaxRange) {
                // Move towards player
                Vector3 direction = new Vector3();
                direction.set(targetPos).sub(position);
                direction.y = 0;
                direction.nor();
                
                velocity.x = direction.x * walkSpeed;
                velocity.z = direction.z * walkSpeed;
                isWalking = true;
                
                if (shouldJump()) {
                    velocity.y = jumpSpeed;
                }
            } else if (distance < shootMinRange) {
                // Too close - back up
                Vector3 direction = new Vector3();
                direction.set(position).sub(targetPos);
                direction.y = 0;
                direction.nor();
                
                velocity.x = direction.x * walkSpeed * 0.5f;
                velocity.z = direction.z * walkSpeed * 0.5f;
                isWalking = true;
            } else {
                // Locked in place!
                velocity.x = 0;
                velocity.z = 0;
                isWalking = false;
            }
        }
        
        // Shoot if in range and cooldown is ready
        if (distance >= shootMinRange && distance <= shootMaxRange && shootCooldown <= 0) {
            shootAtPlayer();
        }
    }
    
    private void wander(float delta) {
        wanderTimer -= delta;
        
        if (wanderTimer <= 0) {
            // Choose new wander target
            float angle = (float) (Math.random() * Math.PI * 2);
            float distance = (float) (Math.random() * wanderRadius);
            
            wanderTarget.set(
                position.x + (float) Math.cos(angle) * distance,
                position.y,
                position.z + (float) Math.sin(angle) * distance
            );
            
            wanderTimer = WANDER_CHANGE_TIME + (float) (Math.random() * 2f);
        }
        
        // Move towards wander target
        Vector3 direction = new Vector3();
        direction.set(wanderTarget).sub(position);
        direction.y = 0;
        
        if (direction.len() > 0.5f * blockSize) {
            direction.nor();
            velocity.x = direction.x * walkSpeed * 0.5f; // Slower when wandering
            velocity.z = direction.z * walkSpeed * 0.5f;
            isWalking = true;
            
            // Jump if needed
            if (shouldJump()) {
                velocity.y = jumpSpeed;
            }
        } else {
            // Reached wander target
            velocity.x *= 0.8f;
            velocity.z *= 0.8f;
            isWalking = false;
        }
    }
    
    private boolean shouldJump() {
        // Check if there's an obstacle ahead
        Vector3 nextPos = new Vector3(position);
        nextPos.x += velocity.x * 0.1f;
        nextPos.z += velocity.z * 0.1f;
        
        // Check if next position would be inside a block
        int blockX = (int) Math.floor(nextPos.x / blockSize);
        int blockY = (int) Math.floor((nextPos.y + blockSize * 0.5f) / blockSize);
        int blockZ = (int) Math.floor(nextPos.z / blockSize);
        
        return world.isSolid(blockX, blockY, blockZ) && onGround;
    }
    
    private void shootAtPlayer() {
        if (targetPos == null) return;
        
        // Create arrow aimed at player
        Vector3 arrowStart = new Vector3(position);
        arrowStart.y += blockSize * 0.8f; // Shoot from head height
        
        Vector3 arrowDirection = new Vector3();
        arrowDirection.set(targetPos).sub(arrowStart);
        arrowDirection.nor();
        
        Arrow arrow = new Arrow(arrowStart, arrowDirection);
        arrows.add(arrow);
        
        shootCooldown = SHOOT_COOLDOWN;
    }
    
    private void updateArrows(float delta) {
        java.util.List<Arrow> toRemove = new java.util.ArrayList<>();
        
        for (Arrow arrow : arrows) {
            arrow.update(delta);
            
            // Check collision with player
            if (targetPos != null) {
                float distance = arrow.position.dst(targetPos);
                if (distance < blockSize) {
                    // Hit player
                    if (damageCallback != null) {
                        damageCallback.onPlayerDamaged(ARROW_DAMAGE);
                    }
                    toRemove.add(arrow);
                    continue;
                }
            }
            
            // Check collision with blocks
            int blockX = (int) Math.floor(arrow.position.x / blockSize);
            int blockY = (int) Math.floor(arrow.position.y / blockSize);
            int blockZ = (int) Math.floor(arrow.position.z / blockSize);
            
            if (world.isSolid(blockX, blockY, blockZ)) {
                toRemove.add(arrow);
                continue;
            }
            
            // Remove if expired
            if (arrow.lifetime > ARROW_LIFETIME) {
                toRemove.add(arrow);
            }
        }
        
        arrows.removeAll(toRemove);
    }
    
    public BoundingBox getBoundingBox() {
        float halfWidth = blockSize * 0.4f;
        return new BoundingBox(
            new Vector3(position.x - halfWidth, position.y, position.z - halfWidth),
            new Vector3(position.x + halfWidth, position.y + blockSize * 1.6f, position.z + halfWidth)
        );
    }
    
    /**
     * Get all arrow positions for rendering.
     */
    public java.util.List<Vector3> getArrowPositions() {
        java.util.List<Vector3> positions = new java.util.ArrayList<>();
        for (Arrow arrow : arrows) {
            positions.add(arrow.position);
        }
        return positions;
    }
    
    /**
     * Inner class representing an arrow projectile.
     */
    private class Arrow {
        Vector3 position;
        Vector3 velocity;
        float lifetime;
        
        Arrow(Vector3 start, Vector3 direction) {
            this.position = new Vector3(start);
            this.velocity = new Vector3(direction).scl(arrowSpeed);
            this.lifetime = 0f;
        }
        
        void update(float delta) {
            position.add(velocity.x * delta, velocity.y * delta, velocity.z * delta);
            velocity.y -= 40f * delta; // Gravity
            lifetime += delta;
        }
    }
    
    public boolean isWalking() {
        return isWalking;
    }
    
    public float getAnimationTime() {
        return animationTime;
    }
    
    /**
     * Dispose of model resources.
     */
    @Override
    public void dispose() {
        if (model != null) {
            model.model.dispose();
            model = null;
        }
        animationController = null;
        modelLoaded = false;
    }
    
    /**
     * Check if the GLTF model was successfully loaded.
     */
    public boolean isModelLoaded() {
        return modelLoaded && !useFallbackModel;
    }
}
