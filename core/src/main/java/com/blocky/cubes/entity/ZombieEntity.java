package com.blocky.cubes.entity;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g3d.utils.AnimationController;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.ChunkManager;

import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.scene3d.scene.SceneAsset;

import java.util.ArrayList;
import java.util.List;

/**
 * A zombie entity loaded from a GLTF model (BlockBench export).
 * Has wandering AI and physics like the pig, but will be hostile in the future.
 */
public class ZombieEntity extends Entity {
    
    // Model dimensions (adjust based on your actual model)
    private static final float MODEL_WIDTH = 0.6f;
    private static final float MODEL_HEIGHT = 1.8f;
    private static final float MODEL_DEPTH = 0.6f;
    
    // Model scale (adjust if your model is too big or small)
    private static final float MODEL_SCALE = 1.0f;
    
    // The loaded GLTF scene asset (for proper disposal)
    private SceneAsset sceneAsset;
    
    // AI state
    private float moveTimer = 0f;
    private float moveDirection = 0f;
    private boolean isWalking = false;
    private float idleTimer = 0f;
    private boolean isChasing = false;
    
    // Chase settings
    private static final float CHASE_RANGE = 30f; // blocks
    private static final float CHASE_SPEED = 10f; // faster than wandering
    private static final float WANDER_SPEED = 4f;
    
    // Attack settings
    private static final float ATTACK_RANGE = 1.0f; // blocks (reduced from 1.5f)
    private static final float ATTACK_COOLDOWN = 1.0f; // seconds between attacks
    private static final int ATTACK_DAMAGE = 3; // hearts per attack (increased from 1)
    private float attackTimer = 0f;
    private PlayerDamageCallback damageCallback;
    
    // Callback interface for dealing damage to player
    public interface PlayerDamageCallback {
        void onPlayerDamaged(int damage);
    }
    
    // Movement
    private float moveSpeed = WANDER_SPEED;
    
    // Animation
    private AnimationController animationController;
    private String currentAnimationId = null;
    private boolean walkAnimationIdSet = false;
    private boolean isWalkAnimationActive = false; // Track if walk animation is currently active
    
    // Pathfinding
    private Pathfinder pathfinder;
    private List<Vector3> currentPath = new ArrayList<>();
    private int currentPathIndex = 0;
    private float pathRecalculateTimer = 0f;
    private static final float PATH_RECALCULATE_INTERVAL = 1.0f; // Recalculate path every second
    private static final float WAYPOINT_REACH_DISTANCE = 1.5f; // Distance to consider waypoint reached
    
    public ZombieEntity(ChunkManager world, float blockSize) {
        super(world, blockSize);

        // Set collision box dimensions
        this.width = MODEL_WIDTH;
        this.height = MODEL_HEIGHT;
        this.depth = MODEL_DEPTH;

        // Set hitbox dimensions (Full model)
        this.hitboxRadius = MODEL_WIDTH / 2f; // 0.3f
        this.hitboxHeight = MODEL_HEIGHT; // 1.8f

        // Set zombie health to 15
        setHealth(15);
        
        // Initialize pathfinder
        pathfinder = new Pathfinder(world, blockSize);

        loadModel();
        startIdle();
    }
    
    /**
     * Set the callback for when this zombie damages the player.
     */
    public void setDamageCallback(PlayerDamageCallback callback) {
        this.damageCallback = callback;
    }
    
    /**
     * Load the GLTF model from file.
     */
    private void loadModel() {
        try {
            // Load the GLTF file using gdx-gltf
            GLTFLoader loader = new GLTFLoader();
            sceneAsset = loader.load(Gdx.files.internal("Zombo.gltf"));
            
            // Create a ModelInstance from the loaded scene
            model = new com.badlogic.gdx.graphics.g3d.ModelInstance(sceneAsset.scene.model);
            
            // Scale the model if needed
            model.transform.scale(MODEL_SCALE * blockSize, MODEL_SCALE * blockSize, MODEL_SCALE * blockSize);
            
            // Setup animation controller
            animationController = new AnimationController(model);
            
            // Log available animations for debugging and find walk animation
            if (sceneAsset.scene.model.animations.size > 0) {
                Gdx.app.log("ZombieEntity", "Available animations:");
                for (com.badlogic.gdx.graphics.g3d.model.Animation anim : sceneAsset.scene.model.animations) {
                    Gdx.app.log("ZombieEntity", "  - " + anim.id);
                    // Store the walk animation ID (case-insensitive match)
                    if (anim.id.toLowerCase().contains("walk")) {
                        currentAnimationId = anim.id;
                        walkAnimationIdSet = true;
                        Gdx.app.log("ZombieEntity", "Found walk animation: " + currentAnimationId);
                    }
                }
                if (!walkAnimationIdSet) {
                    Gdx.app.log("ZombieEntity", "No walk animation found, using first animation");
                    currentAnimationId = sceneAsset.scene.model.animations.first().id;
                }
            } else {
                Gdx.app.log("ZombieEntity", "No animations found in model");
            }
            
            Gdx.app.log("ZombieEntity", "Successfully loaded Zombo.gltf model");
        } catch (Exception e) {
            Gdx.app.error("ZombieEntity", "Failed to load Zombo.gltf: " + e.getMessage());
            // Create a fallback placeholder if model fails to load
            createFallbackModel();
        }
    }
    
    /**
     * Creates a simple fallback model if GLTF loading fails.
     */
    private void createFallbackModel() {
        com.badlogic.gdx.graphics.g3d.utils.ModelBuilder mb = new com.badlogic.gdx.graphics.g3d.utils.ModelBuilder();
        com.badlogic.gdx.graphics.g3d.Material mat = new com.badlogic.gdx.graphics.g3d.Material(
            com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute.createDiffuse(
                new com.badlogic.gdx.graphics.Color(0.2f, 0.6f, 0.2f, 1f) // Zombie green
            )
        );
        
        float s = blockSize;
        com.badlogic.gdx.graphics.g3d.Model fallback = mb.createBox(
            MODEL_WIDTH * s, MODEL_HEIGHT * s, MODEL_DEPTH * s,
            mat,
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Position | 
            com.badlogic.gdx.graphics.VertexAttributes.Usage.Normal
        );
        
        model = new com.badlogic.gdx.graphics.g3d.ModelInstance(fallback);
    }
    
    @Override
    public void updateLogic(float delta) {
        // Update attack cooldown
        if (attackTimer > 0) {
            attackTimer -= delta;
        }

        // Auto-jump if hit obstacle while moving
        if (hasHitObstacle() && onGround && (isWalking || isChasing)) {
            jump();
        }

        // Check if player is within chase range (3D distance)
        float distToPlayer = getDistanceToTarget3D();
        
        // Attack if within attack range and cooldown is ready (3D distance check)
        if (distToPlayer <= ATTACK_RANGE && attackTimer <= 0 && !dead) {
            attackTimer = ATTACK_COOLDOWN;
            if (damageCallback != null) {
                damageCallback.onPlayerDamaged(ATTACK_DAMAGE);
            }
        }
        
        if (distToPlayer <= CHASE_RANGE) {
            // Chase the player using pathfinding!
            if (!isChasing) {
                startChasing();
                recalculatePath();
            }
            
            // Recalculate path periodically
            pathRecalculateTimer -= delta;
            if (pathRecalculateTimer <= 0) {
                recalculatePath();
                pathRecalculateTimer = PATH_RECALCULATE_INTERVAL;
            }
            
            // Follow the path
            if (currentPath != null && currentPathIndex < currentPath.size()) {
                Vector3 waypoint = currentPath.get(currentPathIndex);
                
                // Check if we reached the current waypoint
                float dx = waypoint.x - position.x;
                float dz = waypoint.z - position.z;
                float distToWaypoint = (float) Math.sqrt(dx * dx + dz * dz);
                
                if (distToWaypoint < WAYPOINT_REACH_DISTANCE * blockSize) {
                    // Move to next waypoint
                    currentPathIndex++;
                } else {
                    // Move towards current waypoint
                    moveDirection = (float) Math.toDegrees(Math.atan2(dx, dz));
                    moveSpeed = CHASE_SPEED;
                    float radians = moveDirection * MathUtils.degreesToRadians;
                    float targetVelX = (float) Math.sin(radians) * moveSpeed;
                    float targetVelZ = (float) Math.cos(radians) * moveSpeed;
                    velocity.x = targetVelX;
                    velocity.z = targetVelZ;
                }
            } else {
                // No path or reached end - move directly towards player as fallback
                moveDirection = getAngleToTarget();
                moveSpeed = CHASE_SPEED;
                float radians = moveDirection * MathUtils.degreesToRadians;
                velocity.x = (float) Math.sin(radians) * moveSpeed;
                velocity.z = (float) Math.cos(radians) * moveSpeed;
            }
        } else {
            // Player out of range - wander aimlessly
            if (isChasing) {
                // Lost the player, go back to wandering
                isChasing = false;
                currentPath.clear();
                currentPathIndex = 0;
                startIdle();
            }
            // Normal wandering AI
            if (isWalking) {
                moveTimer -= delta;
                if (moveTimer <= 0) {
                    startIdle();
                } else {
                    float radians = moveDirection * MathUtils.degreesToRadians;
                    float targetVelX = (float) Math.sin(radians) * moveSpeed;
                    float targetVelZ = (float) Math.cos(radians) * moveSpeed;
                    velocity.x = targetVelX;
                    velocity.z = targetVelZ;
                }
            } else {
                idleTimer -= delta;
                if (idleTimer <= 0) {
                    startWalking();
                }
            }
        }
    }
    
    /**
     * Get 3D distance to target (player) in blocks, including Y coordinate.
     */
    private float getDistanceToTarget3D() {
        float dx = targetPos.x - position.x;
        float dy = targetPos.y - position.y;
        float dz = targetPos.z - position.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz) / blockSize;
    }
    
    /**
     * Recalculate the path to the player.
     */
    private void recalculatePath() {
        currentPath = pathfinder.findPath(position, targetPos);
        currentPathIndex = 0;
        // Skip first waypoint if it's very close (our current position)
        if (currentPath.size() > 1) {
            currentPathIndex = 1;
        }
    }
    
    private void startChasing() {
        isChasing = true;
        isWalking = true;
        moveSpeed = CHASE_SPEED;
        
        // Start walk animation
        startWalkAnimation();
    }
    
    private void startIdle() {
        if (isWalking) {
            Gdx.app.log("ZombieEntity", "State change: WALKING -> IDLE");
        }
        isWalking = false;
        isChasing = false;
        idleTimer = MathUtils.random(2f, 5f); // Stand still longer than pigs
        velocity.x = 0;
        velocity.z = 0;
        moveSpeed = WANDER_SPEED;
        
        // Stop animation when idle
        stopWalkAnimation();
    }
    
    private void startWalking() {
        if (!isWalking) {
            Gdx.app.log("ZombieEntity", "State change: IDLE -> WALKING");
        }
        isWalking = true;
        isChasing = false;
        moveTimer = MathUtils.random(2f, 4f);
        moveDirection = MathUtils.random(0f, 360f);
        moveSpeed = WANDER_SPEED;
        
        // Start walk animation
        startWalkAnimation();
    }
    
    /**
     * Start the walk animation if available.
     */
    private void startWalkAnimation() {
        if (animationController != null && currentAnimationId != null && !isWalkAnimationActive) {
            animationController.setAnimation(currentAnimationId, -1); // -1 = loop forever
            isWalkAnimationActive = true;
        }
    }
    
    /**
     * Stop the walk animation.
     */
    private void stopWalkAnimation() {
        if (animationController != null && isWalkAnimationActive) {
            animationController.setAnimation(null); // Stop current animation
            isWalkAnimationActive = false;
            Gdx.app.log("ZombieEntity", "Stopping walk animation");
        }
    }
    
    @Override
    protected void updateModelTransform() {
        if (model == null) return;

        // Set position
        model.transform.setToTranslation(position);

        // Scale the model if needed
        model.transform.scale(MODEL_SCALE * blockSize, MODEL_SCALE * blockSize, MODEL_SCALE * blockSize);

        if (dead) {
            // Apply death rotation if entity is dead
            model.transform.rotate(Vector3.Z, deathRotationAngle);
        } else {
            // Rotate to face movement direction (+ 180 to correct model orientation)
            if (isWalking && (Math.abs(velocity.x) > 0.1f || Math.abs(velocity.z) > 0.1f)) {
                float targetYaw = MathUtils.atan2(velocity.x, velocity.z) * MathUtils.radiansToDegrees;
                model.transform.rotate(Vector3.Y, targetYaw + 180f);
            } else {
                // Keep facing last direction when idle
                float idleYaw = MathUtils.atan2(
                    MathUtils.cosDeg(moveDirection),
                    MathUtils.sinDeg(moveDirection)
                ) * MathUtils.radiansToDegrees;
                model.transform.rotate(Vector3.Y, idleYaw + 180f);
            }
        }

        // Update animation controller BEFORE calculating transforms so animations aren't overwritten
        if (animationController != null) {
            animationController.update(Gdx.graphics.getDeltaTime());
        }
        
        model.calculateTransforms();
    }
    
    @Override
    public void dispose() {
        if (sceneAsset != null) {
            sceneAsset.dispose();
            sceneAsset = null;
        }
    }
}
