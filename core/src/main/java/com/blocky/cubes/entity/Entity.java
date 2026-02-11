package com.blocky.cubes.entity;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.ChunkManager;

/**
 * Base class for all entities in the world.
 * Handles position, velocity, physics, and collision with blocks.
 */
public abstract class Entity {
    // Position and movement
    protected final Vector3 position = new Vector3();
    protected final Vector3 velocity = new Vector3();
    
    // Target tracking (for hostile mobs)
    protected final Vector3 targetPos = new Vector3();
    
    // Physics constants
    protected float gravity = -40f;
    protected float friction = 0.9f;
    protected float maxFallSpeed = -80f;
    protected float jumpStrength = 10f;
    
    // Obstacle detection
    protected boolean hitObstacle = false;
    
    // Collision box dimensions (centered on X/Z, bottom on Y)
    protected float width = 0.9f;
    protected float height = 0.9f;
    protected float depth = 0.9f;
    
    // Hitbox system for player interactions
    protected float hitboxRadius = 0.5f; // Radius for hit detection
    protected float hitboxHeight = 1.0f; // Height for hit detection
    protected boolean isHit = false;
    protected float hitTimer = 0f;
    protected static final float HIT_DURATION = 0.2f; // How long hit effect lasts
    
    // Health system
    protected int maxHealth = 10;
    protected int currentHealth = 10;
    protected boolean isDead = false;
    protected boolean isDeadAnimationPlaying = false;
    protected float deathAnimationTimer = 0f;
    protected static final float DEATH_ANIMATION_DURATION = 1.0f;
    protected float deathRotationAngle = 0f; // Current rotation angle for death animation
    protected static final float DEATH_ROTATION_TARGET = -90f; // Target rotation angle
    protected float deathCleanupTimer = 0f;
    protected static final float DEATH_CLEANUP_DURATION = 5.0f; // 5 seconds before removal
    
    // State
    protected boolean onGround = false;
    protected boolean dead = false;
    protected float yaw = 0f; // Facing direction in degrees
    
    // Lighting
    protected float lightLevel = 1f; // Current light level (0-1)
    protected float globalSkyLight = 1f; // Sky light multiplier from day/night
    protected Color[] originalColors = null; // Store original material colors
    
    // Model
    protected ModelInstance model;
    
    // Reference to world for collision
    protected ChunkManager world;
    protected float blockSize;
    
    // Network syncing
    protected int networkId = 0;
    protected final Vector3 networkTargetPos = new Vector3();
    protected float networkTargetYaw = 0f;
    protected static final float NETWORK_INTERPOLATION_SPEED = 10f;
    
    public Entity(ChunkManager world, float blockSize) {
        this.world = world;
        this.blockSize = blockSize;
    }
    
    /**
     * Update entity logic (AI, animation, etc.)
     * Override in subclasses.
     */
    public abstract void updateLogic(float delta);
    
    /**
     * Update entity physics and movement.
     * @param delta Time since last frame
     * @param playerPos Current player position for AI targeting
     */
    public void update(float delta, Vector3 playerPos) {
        // Store player position for AI
        if (playerPos != null) {
            targetPos.set(playerPos);
        }

        // Update AI only if alive
        if (!dead) {
            updateLogic(delta);
        }

        // Always update lighting
        float eyeY = position.y + (height * blockSize * 0.5f);
        lightLevel = world.getLightLevelAt(position.x, eyeY, position.z, globalSkyLight);

        // Always apply physics (gravity, collision, friction)
        // Apply gravity
        velocity.y += gravity * delta;
        if (velocity.y < maxFallSpeed) {
            velocity.y = maxFallSpeed;
        }

        // Apply friction to horizontal movement (higher friction on ground)
        // If dead, apply more friction to stop them from sliding forever
        float currentFriction = dead ? 0.5f : friction;
        velocity.x *= currentFriction;
        velocity.z *= currentFriction;

        // Reset obstacle flag
        hitObstacle = false;

        // Move and collide per axis
        float oldX = position.x;
        float newX = resolveAxisCollision(position.x, velocity.x * delta, Axis.X);
        if (Math.abs(velocity.x) > 0.1f && Math.abs(newX - (oldX + velocity.x * delta)) > 0.001f) {
            hitObstacle = true; // Hit wall on X axis
        }
        position.x = newX;

        float oldZ = position.z;
        float newZ = resolveAxisCollision(position.z, velocity.z * delta, Axis.Z);
        if (Math.abs(velocity.z) > 0.1f && Math.abs(newZ - (oldZ + velocity.z * delta)) > 0.001f) {
            hitObstacle = true; // Hit wall on Z axis
        }
        position.z = newZ;

        float oldY = position.y;
        float newY = resolveAxisCollision(position.y, velocity.y * delta, Axis.Y);

        // Check if we hit ground
        if (velocity.y < 0 && newY > oldY + velocity.y * delta) {
            onGround = true;
            velocity.y = 0;
            
            // If dead and on ground, stop horizontal movement completely to "settle"
            if (dead) {
                velocity.x = 0;
                velocity.z = 0;
            }
        } else if (velocity.y > 0 && newY < oldY + velocity.y * delta) {
            // Hit ceiling
            velocity.y = 0;
            onGround = false;
        } else {
            onGround = false;
        }
        position.y = newY;

        // Update hit state and visual effects (always update for death animation)
        updateHitState(delta);
        
        // Update model transform
        if (model != null) {
            updateModelTransform();
        }
    }
    
    /**
     * Update the model's transform based on entity position and rotation.
     * Override in subclasses for custom transforms.
     */
    protected void updateModelTransform() {
        model.transform.setToTranslation(position);

        // Apply death rotation if entity is dead (smoothly interpolated)
        if (dead) {
            model.transform.rotate(Vector3.Z, deathRotationAngle);
        }
    }
    
    /**
     * Render the entity with lighting applied.
     */
    public void render(ModelBatch batch, Environment environment) {
        if (model != null) {
            // Apply lighting to all materials
            applyLightingToModel();
            batch.render(model, environment);
        }
    }
    
    /**
     * Apply current light level to the model's materials.
     * Stores original colors on first call and modulates them by light level.
     */
    protected void applyLightingToModel() {
        if (model == null) return;

        // Store original colors if not already stored
        if (originalColors == null) {
            originalColors = new Color[model.materials.size];
            for (int i = 0; i < model.materials.size; i++) {
                Material material = model.materials.get(i);
                ColorAttribute diffuse = (ColorAttribute) material.get(ColorAttribute.Diffuse);
                if (diffuse != null) {
                    originalColors[i] = new Color(diffuse.color);
                } else {
                    originalColors[i] = new Color(1f, 1f, 1f, 1f); // Default white
                }
            }
        }

        // Apply lighting to all materials
        for (int i = 0; i < model.materials.size; i++) {
            Material material = model.materials.get(i);
            ColorAttribute diffuse = (ColorAttribute) material.get(ColorAttribute.Diffuse);

            if (diffuse != null && originalColors[i] != null) {
                if (dead) {
                    // Dead entities should be bright red regardless of lighting
                    diffuse.color.set(Color.RED);
                } else {
                    // Modulate original color by light level with minimum brightness
                    // Prevent entities from becoming too dark/black
                    float effectiveLightLevel = Math.max(0.3f, lightLevel); // Minimum 30% brightness
                    diffuse.color.set(
                        originalColors[i].r * effectiveLightLevel,
                        originalColors[i].g * effectiveLightLevel,
                        originalColors[i].b * effectiveLightLevel,
                        originalColors[i].a
                    );
                }
            }
        }
    }
    
    /**
     * Resolve collision along one axis.
     */
    private float resolveAxisCollision(float pos, float delta, Axis axis) {
        if (delta == 0) return pos;
        
        float halfW = width * blockSize * 0.5f;
        float halfD = depth * blockSize * 0.5f;
        float h = height * blockSize;
        
        float newPos = pos + delta;
        
        float minX, maxX, minY, maxY, minZ, maxZ;
        
        if (axis == Axis.X) {
            minX = newPos - halfW;
            maxX = newPos + halfW;
            minY = position.y;
            maxY = position.y + h;
            minZ = position.z - halfD;
            maxZ = position.z + halfD;
        } else if (axis == Axis.Y) {
            minX = position.x - halfW;
            maxX = position.x + halfW;
            minY = newPos;
            maxY = newPos + h;
            minZ = position.z - halfD;
            maxZ = position.z + halfD;
        } else {
            minX = position.x - halfW;
            maxX = position.x + halfW;
            minY = position.y;
            maxY = position.y + h;
            minZ = newPos - halfD;
            maxZ = newPos + halfD;
        }
        
        int minBX = (int) Math.floor(minX / blockSize);
        int maxBX = (int) Math.floor(maxX / blockSize);
        int minBY = (int) Math.floor(minY / blockSize);
        int maxBY = (int) Math.floor(maxY / blockSize);
        int minBZ = (int) Math.floor(minZ / blockSize);
        int maxBZ = (int) Math.floor(maxZ / blockSize);
        
        float resolved = newPos;
        boolean collided = false;
        
        for (int bx = minBX; bx <= maxBX; bx++) {
            for (int by = minBY; by <= maxBY; by++) {
                for (int bz = minBZ; bz <= maxBZ; bz++) {
                    if (!world.isSolid(bx, by, bz)) continue;
                    
                    float blockMinX = bx * blockSize;
                    float blockMaxX = blockMinX + blockSize;
                    float blockMinY = by * blockSize;
                    float blockMaxY = blockMinY + blockSize;
                    float blockMinZ = bz * blockSize;
                    float blockMaxZ = blockMinZ + blockSize;
                    
                    boolean overlap = maxX > blockMinX && minX < blockMaxX
                            && maxY > blockMinY && minY < blockMaxY
                            && maxZ > blockMinZ && minZ < blockMaxZ;
                    
                    if (!overlap) continue;
                    
                    collided = true;
                    if (axis == Axis.X) {
                        if (delta > 0) resolved = Math.min(resolved, blockMinX - halfW);
                        else resolved = Math.max(resolved, blockMaxX + halfW);
                    } else if (axis == Axis.Y) {
                        if (delta > 0) resolved = Math.min(resolved, blockMinY - h);
                        else resolved = Math.max(resolved, blockMaxY);
                    } else {
                        if (delta > 0) resolved = Math.min(resolved, blockMinZ - halfD);
                        else resolved = Math.max(resolved, blockMaxZ + halfD);
                    }
                }
            }
        }
        
        return collided ? resolved : newPos;
    }
    
    /**
     * Check if there's ground below at the given offset.
     */
    protected boolean hasGroundAt(float offsetX, float offsetZ) {
        float checkX = position.x + offsetX * blockSize;
        float checkZ = position.z + offsetZ * blockSize;
        float checkY = position.y - blockSize * 0.5f;
        
        int bx = (int) Math.floor(checkX / blockSize);
        int by = (int) Math.floor(checkY / blockSize);
        int bz = (int) Math.floor(checkZ / blockSize);
        
        return world.isSolid(bx, by, bz);
    }
    
    /**
     * Make the entity jump if on ground.
     */
    protected void jump() {
        if (onGround) {
            velocity.y = jumpStrength;
            onGround = false;
        }
    }
    
    /**
     * Check if entity hit an obstacle this frame.
     */
    protected boolean hasHitObstacle() {
        return hitObstacle;
    }
    
    /**
     * Get distance to target (player) in blocks.
     */
    protected float getDistanceToTarget() {
        float dx = targetPos.x - position.x;
        float dz = targetPos.z - position.z;
        return (float) Math.sqrt(dx * dx + dz * dz) / blockSize;
    }
    
    /**
     * Get the direction angle towards the target in degrees.
     */
    protected float getAngleToTarget() {
        float dx = targetPos.x - position.x;
        float dz = targetPos.z - position.z;
        return (float) Math.toDegrees(Math.atan2(dx, dz));
    }
    
    private enum Axis { X, Y, Z }
    
    // Getters and setters
    public Vector3 getPosition() { return position; }
    public void setPosition(float x, float y, float z) { position.set(x, y, z); }
    public boolean isDead() { return dead; }
    public void setDead(boolean dead) { this.dead = dead; }
    public float getLightLevel() { return lightLevel; }
    public void setGlobalSkyLight(float skyLight) { this.globalSkyLight = skyLight; }
    public boolean isOnGround() { return onGround; }
    public Vector3 getVelocity() { return velocity; }
    
    // Yaw (facing direction)
    public float getYaw() { return yaw; }
    public void setYaw(float yaw) { this.yaw = yaw; }
    
    // Network ID
    public int getNetworkId() { return networkId; }
    public void setNetworkId(int id) { this.networkId = id; }
    
    /**
     * Set network target position for interpolation (client only).
     */
    public void setNetworkTarget(float x, float y, float z, float yaw) {
        networkTargetPos.set(x, y, z);
        networkTargetYaw = yaw;
    }
    
    /**
     * Interpolate towards network target position (client only).
     * Called instead of update() when receiving entity data from host.
     */
    public void interpolateNetwork(float delta) {
        // Smoothly interpolate position
        float t = Math.min(1f, delta * NETWORK_INTERPOLATION_SPEED);
        position.lerp(networkTargetPos, t);
        
        // Smoothly interpolate yaw (handle wrap-around)
        float yawDiff = networkTargetYaw - yaw;
        if (yawDiff > 180) yawDiff -= 360;
        if (yawDiff < -180) yawDiff += 360;
        yaw += yawDiff * t;
        
        // Update model transform
        if (model != null) {
            model.transform.setToTranslation(position);
            model.transform.rotate(Vector3.Y, yaw);
        }
    }
    
    /**
     * Clean up resources.
     */
    public void dispose() {
        // Model disposal handled by EntityManager
    }
    
    /**
     * Handle entity being hit by player.
     * @param hitDirection Direction vector from player to entity
     * @param knockbackStrength How far to knock the entity back
     * @param damage Amount of damage to deal
     */
    public void onHit(Vector3 hitDirection, float knockbackStrength, int damage) {
        if (dead) return;

        isHit = true;
        hitTimer = HIT_DURATION;

        // Apply damage
        currentHealth -= damage;

        // Jump to indicate being hit (small hop, not full jump)
        if (onGround) {
            velocity.y = jumpStrength * 0.2f; // Small hop for hit reaction
            onGround = false;
        }

        // Apply knockback force (MUCH stronger - increased from 25f to 50f)
        Vector3 knockback = hitDirection.cpy().nor();
        knockback.scl(knockbackStrength);

        // Add upward component for jump effect (also increased)
        knockback.y += knockbackStrength * 1.0f;

        velocity.add(knockback);

        // Check if entity died
        if (currentHealth <= 0) {
            die();
        } else {
            // Visual feedback - flash red
            if (model != null) {
                for (Material material : model.materials) {
                    ColorAttribute diffuse = (ColorAttribute) material.get(ColorAttribute.Diffuse);
                    if (diffuse != null) {
                        diffuse.color.set(Color.RED);
                    }
                }
            }
        }
    }
    
    /**
     * Handle entity death.
     */
    protected void die() {
        if (dead) return;

        dead = true;
        isDeadAnimationPlaying = true;
        deathAnimationTimer = DEATH_ANIMATION_DURATION;

        // Apply death animation (start timer, rotation happens in updateDeathAnimation)

        // Flash red during death
        if (model != null) {
            for (Material material : model.materials) {
                ColorAttribute diffuse = (ColorAttribute) material.get(ColorAttribute.Diffuse);
                if (diffuse != null) {
                    diffuse.color.set(Color.RED);
                }
            }
        }
    }
    
    /**
     * Update death animation and cleanup timer.
     */
    protected void updateDeathAnimation(float delta) {
        if (isDeadAnimationPlaying) {
            deathAnimationTimer -= delta;

            // Smoothly interpolate the death rotation angle
            float progress = 1.0f - (deathAnimationTimer / DEATH_ANIMATION_DURATION);
            progress = Math.max(0f, Math.min(1f, progress)); // Clamp to 0-1
            deathRotationAngle = DEATH_ROTATION_TARGET * progress;

            if (deathAnimationTimer <= 0) {
                isDeadAnimationPlaying = false;
                deathRotationAngle = DEATH_ROTATION_TARGET; // Ensure final angle is exact
                // Keep the red color for dead entities
            }
        }

        // Update death cleanup timer
        if (dead) {
            deathCleanupTimer += delta;
            // Entity will be removed after DEATH_CLEANUP_DURATION seconds
        }
    }

    /**
     * Check if this dead entity should be removed (cleanup after 5 seconds).
     */
    public boolean shouldRemoveDeadEntity() {
        return dead && deathCleanupTimer >= DEATH_CLEANUP_DURATION;
    }
    
    /**
     * Set the entity's health.
     */
    public void setHealth(int health) {
        this.maxHealth = health;
        this.currentHealth = health;
    }
    
    /**
     * Get the entity's current health.
     */
    public int getCurrentHealth() {
        return currentHealth;
    }
    
    /**
     * Get the entity's maximum health.
     */
    public int getMaxHealth() {
        return maxHealth;
    }
    
    /**
     * Check if the entity is dead.
     */
    public boolean isEntityDead() {
        return dead;
    }
    
    /**
     * Update hit state and visual effects.
     */
    protected void updateHitState(float delta) {
        if (isHit) {
            hitTimer -= delta;
            if (hitTimer <= 0) {
                isHit = false;
                // Restore original colors
                applyLightingToModel();
            }
        }
        
        // Update death animation
        updateDeathAnimation(delta);
    }
    
    /**
     * Check if this entity can be hit by a ray.
     * @param rayOrigin Origin of the ray
     * @param rayDir Direction of the ray
     * @param maxDistance Maximum distance to check
     * @return True if entity is hit, false otherwise
     */
    public boolean checkHit(Vector3 rayOrigin, Vector3 rayDir, float maxDistance) {
        if (dead) return false;

        // Cylinder collision check (Radius + Height)
        // 1. Check infinite cylinder overlap on XZ plane
        Vector3 d = rayDir;
        Vector3 f = rayOrigin.cpy().sub(position);
        float r = hitboxRadius * blockSize; // Scale radius
        float h = hitboxHeight * blockSize; // Scale height

        float a = d.x * d.x + d.z * d.z;
        float b = 2 * (f.x * d.x + f.z * d.z);
        float c = (f.x * f.x + f.z * f.z) - (r * r);

        float discriminant = b * b - 4 * a * c;
        if (discriminant < 0) return false; // No intersection with infinite cylinder

        // 2. Find valid intersection points
        discriminant = (float) Math.sqrt(discriminant);
        float t1 = (-b - discriminant) / (2 * a);
        float t2 = (-b + discriminant) / (2 * a);

        // We want the closest valid hit
        float t = -1;
        if (t1 >= 0 && t1 <= maxDistance) {
            // Check height at t1
            float y = rayOrigin.y + t1 * d.y;
            if (y >= position.y && y <= position.y + h) {
                t = t1;
            }
        }
        
        // If t1 failed or negative, check t2 (maybe we are inside?)
        if (t == -1 && t2 >= 0 && t2 <= maxDistance) {
            float y = rayOrigin.y + t2 * d.y;
            if (y >= position.y && y <= position.y + h) {
                t = t2;
            }
        }

        return t != -1;
    }
    
    /**
     * Get the center position of the entity's hitbox.
     */
    public Vector3 getHitboxCenter() {
        return new Vector3(position.x, position.y + (hitboxHeight * blockSize * 0.5f), position.z);
    }
    
    /**
     * Get the hitbox radius in world units.
     */
    public float getHitboxRadius() {
        return hitboxRadius * blockSize;
    }
    
    /**
     * Get the hitbox height in world units.
     */
    public float getHitboxHeight() {
        return hitboxHeight * blockSize;
    }
}
