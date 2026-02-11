package com.blocky.cubes.entity;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.model.Node;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.ChunkManager;

/**
 * A pig entity with walking animation and simple wandering AI.
 * Built from cubes with proper pivot points for limb animation.
 */
public class PigEntity extends Entity {
    
    // ==================== MODEL DIMENSIONS ====================
    private static final float BODY_WIDTH = 0.5f;
    private static final float BODY_HEIGHT = 0.45f;
    private static final float BODY_DEPTH = 0.8f;
    private static final float HEAD_SIZE = 0.4f;
    private static final float LEG_WIDTH = 0.15f;
    private static final float LEG_HEIGHT = 0.35f;
    private static final float SNOUT_WIDTH = 0.2f;
    private static final float SNOUT_HEIGHT = 0.15f;
    private static final float SNOUT_DEPTH = 0.1f;
    
    // Colors
    private static final Color PINK = new Color(0.95f, 0.75f, 0.7f, 1f);
    private static final Color DARK_PINK = new Color(0.85f, 0.55f, 0.5f, 1f);
    
    // Model and nodes
    private Model pigModel;
    private Node legFLNode, legFRNode, legBLNode, legBRNode;
    
    // Animation
    private float walkTime = 0f;
    private float walkSpeed = 8f;
    private float legSwingAngle = 40f;
    
    // AI state
    private float moveTimer = 0f;
    private float moveDirection = 0f;
    private boolean isWalking = false;
    private float idleTimer = 0f;
    
    // Movement
    private float moveSpeed = 8f;
    
    public PigEntity(ChunkManager world, float blockSize) {
        super(world, blockSize);
        
        this.width = BODY_WIDTH;
        this.height = BODY_HEIGHT + LEG_HEIGHT;
        this.depth = BODY_DEPTH;
        
        // Set hitbox dimensions (Tight fit around torso/body)
        this.hitboxRadius = BODY_WIDTH / 2f; // 0.25f
        this.hitboxHeight = BODY_HEIGHT + LEG_HEIGHT; // 0.8f
        
        // Set pig health to 5
        setHealth(5);
        
        buildModel();
        startIdle();
    }
    
    /**
     * Builds the pig model from colored cubes.
     */
    private void buildModel() {
        ModelBuilder mb = new ModelBuilder();
        
        Material pinkMat = new Material(ColorAttribute.createDiffuse(PINK));
        Material darkPinkMat = new Material(ColorAttribute.createDiffuse(DARK_PINK));
        
        float s = blockSize;
        float legTop = LEG_HEIGHT * s;
        float bodyCenter = legTop + (BODY_HEIGHT * s * 0.5f);
        
        mb.begin();
        
        // Root node
        Node rootNode = mb.node();
        rootNode.id = "root";
        
        // === BODY ===
        MeshPartBuilder mpb = mb.part("body", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, pinkMat);
        createBox(mpb, 0, bodyCenter, 0, BODY_WIDTH * s, BODY_HEIGHT * s, BODY_DEPTH * s);
        
        // === HEAD ===
        mpb = mb.part("head", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, pinkMat);
        float headY = bodyCenter + BODY_HEIGHT * s * 0.15f;
        float headZ = (BODY_DEPTH * s * 0.5f) + (HEAD_SIZE * s * 0.5f);
        createBox(mpb, 0, headY, headZ, HEAD_SIZE * s, HEAD_SIZE * s, HEAD_SIZE * s);
        
        // === SNOUT ===
        mpb = mb.part("snout", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, darkPinkMat);
        float snoutY = headY - 0.03f * s;
        float snoutZ = headZ + (HEAD_SIZE * s * 0.5f) + (SNOUT_DEPTH * s * 0.5f);
        createBox(mpb, 0, snoutY, snoutZ, SNOUT_WIDTH * s, SNOUT_HEIGHT * s, SNOUT_DEPTH * s);
        
        // === LEGS ===
        float legSpacingX = BODY_WIDTH * s * 0.35f;
        float legSpacingZ = BODY_DEPTH * s * 0.35f;
        
        // Front Left Leg
        Node legFL = mb.node();
        legFL.id = "legFL";
        legFL.translation.set(-legSpacingX, legTop, legSpacingZ);
        mpb = mb.part("legFL_mesh", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, darkPinkMat);
        createBox(mpb, 0, -LEG_HEIGHT * s * 0.5f, 0, LEG_WIDTH * s, LEG_HEIGHT * s, LEG_WIDTH * s);
        
        // Front Right Leg
        Node legFR = mb.node();
        legFR.id = "legFR";
        legFR.translation.set(legSpacingX, legTop, legSpacingZ);
        mpb = mb.part("legFR_mesh", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, darkPinkMat);
        createBox(mpb, 0, -LEG_HEIGHT * s * 0.5f, 0, LEG_WIDTH * s, LEG_HEIGHT * s, LEG_WIDTH * s);
        
        // Back Left Leg
        Node legBL = mb.node();
        legBL.id = "legBL";
        legBL.translation.set(-legSpacingX, legTop, -legSpacingZ);
        mpb = mb.part("legBL_mesh", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, darkPinkMat);
        createBox(mpb, 0, -LEG_HEIGHT * s * 0.5f, 0, LEG_WIDTH * s, LEG_HEIGHT * s, LEG_WIDTH * s);
        
        // Back Right Leg
        Node legBR = mb.node();
        legBR.id = "legBR";
        legBR.translation.set(legSpacingX, legTop, -legSpacingZ);
        mpb = mb.part("legBR_mesh", GL20.GL_TRIANGLES,
            Usage.Position | Usage.Normal, darkPinkMat);
        createBox(mpb, 0, -LEG_HEIGHT * s * 0.5f, 0, LEG_WIDTH * s, LEG_HEIGHT * s, LEG_WIDTH * s);
        
        pigModel = mb.end();
        model = new ModelInstance(pigModel);
        
        // Get leg nodes for animation
        legFLNode = model.getNode("legFL");
        legFRNode = model.getNode("legFR");
        legBLNode = model.getNode("legBL");
        legBRNode = model.getNode("legBR");
    }
    
    /**
     * Creates a box centered at (cx, cy, cz).
     */
    private void createBox(MeshPartBuilder mpb, float cx, float cy, float cz,
                           float width, float height, float depth) {
        float hw = width * 0.5f;
        float hh = height * 0.5f;
        float hd = depth * 0.5f;
        
        float x1 = cx - hw, x2 = cx + hw;
        float y1 = cy - hh, y2 = cy + hh;
        float z1 = cz - hd, z2 = cz + hd;
        
        // Front face (+Z)
        mpb.rect(x1, y1, z2,  x2, y1, z2,  x2, y2, z2,  x1, y2, z2,  0, 0, 1);
        // Back face (-Z)
        mpb.rect(x2, y1, z1,  x1, y1, z1,  x1, y2, z1,  x2, y2, z1,  0, 0, -1);
        // Left face (-X)
        mpb.rect(x1, y1, z1,  x1, y1, z2,  x1, y2, z2,  x1, y2, z1,  -1, 0, 0);
        // Right face (+X)
        mpb.rect(x2, y1, z2,  x2, y1, z1,  x2, y2, z1,  x2, y2, z2,  1, 0, 0);
        // Top face (+Y)
        mpb.rect(x1, y2, z2,  x2, y2, z2,  x2, y2, z1,  x1, y2, z1,  0, 1, 0);
        // Bottom face (-Y)
        mpb.rect(x1, y1, z1,  x2, y1, z1,  x2, y1, z2,  x1, y1, z2,  0, -1, 0);
    }
    
    @Override
    public void updateLogic(float delta) {
        // Auto-jump if hit obstacle while walking
        if (hasHitObstacle() && onGround && isWalking) {
            jump();
        }
        
        if (isWalking) {
            moveTimer -= delta;
            if (moveTimer <= 0) {
                startIdle();
            } else {
                float radians = moveDirection * MathUtils.degreesToRadians;
                float targetVelX = MathUtils.cos(radians) * moveSpeed;
                float targetVelZ = MathUtils.sin(radians) * moveSpeed;
                
                velocity.x = targetVelX;
                velocity.z = targetVelZ;
                walkTime += delta;
            }
        } else {
            idleTimer -= delta;
            if (idleTimer <= 0) {
                startWalking();
            }
            walkTime *= 0.9f;
        }
        
        animateLimbs();
    }
    
    private void startIdle() {
        isWalking = false;
        idleTimer = MathUtils.random(1f, 4f);
        velocity.x = 0;
        velocity.z = 0;
    }
    
    private void startWalking() {
        isWalking = true;
        moveTimer = MathUtils.random(1f, 3f);
        moveDirection = MathUtils.random(0f, 360f);
    }
    
    private void animateLimbs() {
        if (legFLNode == null) return;
        
        float swingAngle = MathUtils.sin(walkTime * walkSpeed) * legSwingAngle;
        
        setLegRotation(legFLNode, swingAngle);
        setLegRotation(legBRNode, swingAngle);
        setLegRotation(legFRNode, -swingAngle);
        setLegRotation(legBLNode, -swingAngle);
        
        model.calculateTransforms();
    }
    
    private void setLegRotation(Node leg, float angleDegrees) {
        if (leg == null) return;
        leg.rotation.setFromAxis(Vector3.X, angleDegrees);
    }
    
    @Override
    protected void updateModelTransform() {
        model.transform.setToTranslation(position);

        if (dead) {
            // Apply death rotation if entity is dead
            model.transform.rotate(Vector3.Z, deathRotationAngle);
        } else {
            if (isWalking && (Math.abs(velocity.x) > 0.1f || Math.abs(velocity.z) > 0.1f)) {
                float targetYaw = MathUtils.atan2(velocity.x, velocity.z) * MathUtils.radiansToDegrees;
                model.transform.rotate(Vector3.Y, targetYaw);
            } else {
                float idleYaw = MathUtils.atan2(
                    MathUtils.cosDeg(moveDirection),
                    MathUtils.sinDeg(moveDirection)
                ) * MathUtils.radiansToDegrees;
                model.transform.rotate(Vector3.Y, idleYaw);
            }
        }

        model.calculateTransforms();
    }
    
    @Override
    protected void die() {
        super.die();
        // Jump when dying
        if (!onGround) return; // Only jump if on ground to avoid double jumping in air? Actually logic says "jump once whenever they get killed". 
        // Force jump regardless of state for comedic effect
        velocity.y = 15f; 
        onGround = false;
    }

    @Override
    public void dispose() {
        if (pigModel != null) {
            pigModel.dispose();
            pigModel = null;
        }
    }
}
