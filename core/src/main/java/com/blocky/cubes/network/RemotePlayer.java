package com.blocky.cubes.network;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;

/**
 * Represents a remote player in the multiplayer game.
 * Renders as a simple humanoid figure made of boxes.
 */
public class RemotePlayer {
    private final int playerId;
    private final String playerName;
    
    // Position and rotation
    private final Vector3 position = new Vector3();
    private float yaw = 0f;
    private float pitch = 0f;
    
    // Model parts
    private Model playerModel;
    private ModelInstance modelInstance;
    
    // Player dimensions (in world units)
    private final float blockSize;
    private final float playerHeight;
    private final float playerWidth;
    
    // Colors for different body parts
    private static final Color SKIN_COLOR = new Color(0.85f, 0.70f, 0.55f, 1f);
    private static final Color SHIRT_COLOR = new Color(0.2f, 0.5f, 0.8f, 1f);
    private static final Color PANTS_COLOR = new Color(0.3f, 0.3f, 0.5f, 1f);
    private static final Color HAIR_COLOR = new Color(0.3f, 0.2f, 0.1f, 1f);

    // Name tag
    private boolean showNameTag = true;

    public RemotePlayer(int playerId, String playerName, float blockSize) {
        this.playerId = playerId;
        this.playerName = playerName;
        this.blockSize = blockSize;
        this.playerHeight = 1.8f * blockSize;
        this.playerWidth = 0.6f * blockSize;
        
        createPlayerModel();
    }

    /**
     * Create a simple blocky humanoid model.
     */
    private void createPlayerModel() {
        ModelBuilder modelBuilder = new ModelBuilder();
        modelBuilder.begin();
        
        long attributes = VertexAttributes.Usage.Position 
                        | VertexAttributes.Usage.Normal 
                        | VertexAttributes.Usage.ColorUnpacked;
        
        // Scale factors
        float headSize = blockSize * 0.4f;
        float bodyWidth = blockSize * 0.4f;
        float bodyHeight = blockSize * 0.6f;
        float bodyDepth = blockSize * 0.2f;
        float armWidth = blockSize * 0.15f;
        float armHeight = blockSize * 0.5f;
        float legWidth = blockSize * 0.15f;
        float legHeight = blockSize * 0.6f;
        
        // Calculate positions (relative to center-bottom of player)
        float bodyY = legHeight;
        float headY = bodyY + bodyHeight;
        float armY = bodyY + bodyHeight - armHeight * 0.2f;
        
        // Head - on top
        Material headMat = new Material(ColorAttribute.createDiffuse(SKIN_COLOR));
        MeshPartBuilder headBuilder = modelBuilder.part("head", GL20.GL_TRIANGLES, attributes, headMat);
        headBuilder.box(0, headY + headSize/2, 0, headSize, headSize, headSize);
        
        // Hair - on top of head
        Material hairMat = new Material(ColorAttribute.createDiffuse(HAIR_COLOR));
        MeshPartBuilder hairBuilder = modelBuilder.part("hair", GL20.GL_TRIANGLES, attributes, hairMat);
        hairBuilder.box(0, headY + headSize * 0.95f, 0, headSize * 1.05f, headSize * 0.15f, headSize * 1.05f);
        
        // Body/Torso
        Material bodyMat = new Material(ColorAttribute.createDiffuse(SHIRT_COLOR));
        MeshPartBuilder bodyBuilder = modelBuilder.part("body", GL20.GL_TRIANGLES, attributes, bodyMat);
        bodyBuilder.box(0, bodyY + bodyHeight/2, 0, bodyWidth, bodyHeight, bodyDepth);
        
        // Left Arm
        Material armMat = new Material(ColorAttribute.createDiffuse(SKIN_COLOR));
        MeshPartBuilder leftArmBuilder = modelBuilder.part("leftArm", GL20.GL_TRIANGLES, attributes, armMat);
        leftArmBuilder.box(-(bodyWidth/2 + armWidth/2), armY - armHeight/2, 0, armWidth, armHeight, armWidth);
        
        // Right Arm
        MeshPartBuilder rightArmBuilder = modelBuilder.part("rightArm", GL20.GL_TRIANGLES, attributes, armMat);
        rightArmBuilder.box((bodyWidth/2 + armWidth/2), armY - armHeight/2, 0, armWidth, armHeight, armWidth);
        
        // Left Leg
        Material legMat = new Material(ColorAttribute.createDiffuse(PANTS_COLOR));
        MeshPartBuilder leftLegBuilder = modelBuilder.part("leftLeg", GL20.GL_TRIANGLES, attributes, legMat);
        leftLegBuilder.box(-legWidth/2 - 0.02f * blockSize, legHeight/2, 0, legWidth, legHeight, legWidth);
        
        // Right Leg
        MeshPartBuilder rightLegBuilder = modelBuilder.part("rightLeg", GL20.GL_TRIANGLES, attributes, legMat);
        rightLegBuilder.box(legWidth/2 + 0.02f * blockSize, legHeight/2, 0, legWidth, legHeight, legWidth);
        
        playerModel = modelBuilder.end();
        modelInstance = new ModelInstance(playerModel);
    }

    /**
     * Update position and rotation from network data.
     */
    public void updateFromNetworkData(NetworkManager.RemotePlayerData data) {
        position.set(data.x, data.y, data.z);
        yaw = data.yaw;
        pitch = data.pitch;
        updateTransform();
    }

    /**
     * Update the model transform based on position and rotation.
     */
    private void updateTransform() {
        modelInstance.transform.idt();
        modelInstance.transform.translate(position);
        modelInstance.transform.rotate(Vector3.Y, -yaw); // Rotate around Y axis
    }

    /**
     * Render the player model.
     */
    public void render(ModelBatch batch, Environment environment) {
        batch.render(modelInstance, environment);
    }

    /**
     * Render the player's name tag (call this after 3D rendering, in 2D overlay).
     * Returns screen position for the name tag.
     */
    public Vector3 getNameTagPosition() {
        return new Vector3(position.x, position.y + playerHeight + blockSize * 0.3f, position.z);
    }

    /**
     * Clean up resources.
     */
    public void dispose() {
        if (playerModel != null) {
            playerModel.dispose();
            playerModel = null;
        }
    }

    // Getters
    public int getPlayerId() { return playerId; }
    public String getPlayerName() { return playerName; }
    public Vector3 getPosition() { return position; }
    public float getYaw() { return yaw; }
    public boolean isShowNameTag() { return showNameTag; }
    public void setShowNameTag(boolean show) { this.showNameTag = show; }
}
