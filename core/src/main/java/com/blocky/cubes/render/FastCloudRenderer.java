package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector3;

public class FastCloudRenderer {
    private final Model cloudModel;
    private final ModelInstance cloudInstance;
    private final FastCloudShader cloudShader;
    private final ModelBatch cloudBatch;
    
    private final float cloudHeight = 841f;
    private final float cloudSize = 4096f; // Large quad
    private float totalTime = 0;

    public FastCloudRenderer() {
        this.cloudShader = new FastCloudShader();
        this.cloudShader.init();
        this.cloudBatch = new ModelBatch(new com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider() {
            @Override
            protected com.badlogic.gdx.graphics.g3d.Shader createShader(com.badlogic.gdx.graphics.g3d.Renderable renderable) {
                return cloudShader;
            }
        });

        ModelBuilder modelBuilder = new ModelBuilder();
        Material material = new Material(
            ColorAttribute.createDiffuse(Color.WHITE),
            new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.8f)
        );

        // Create a single large horizontal quad
        cloudModel = modelBuilder.createRect(
            -cloudSize/2f, 0, -cloudSize/2f,
             cloudSize/2f, 0, -cloudSize/2f,
             cloudSize/2f, 0,  cloudSize/2f,
            -cloudSize/2f, 0,  cloudSize/2f,
            0, 1, 0, // Normal
            material,
            Usage.Position | Usage.Normal
        );

        cloudInstance = new ModelInstance(cloudModel);
    }

    public void update(Vector3 playerPosition, float deltaTime) {
        totalTime += deltaTime;
        cloudShader.setTime(totalTime);
        
        // Make the cloud plane follow the player, snapped to a grid to avoid jitter
        // but since it's a procedural shader, we can just keep it centered on the player
        // and the shader will handle the "world space" coordinate sampling.
        cloudInstance.transform.setToTranslation(playerPosition.x, cloudHeight, playerPosition.z);
    }

    public void render(com.badlogic.gdx.graphics.Camera camera) {
        // Disable culling for clouds so we can see them from below and above
        com.badlogic.gdx.Gdx.gl.glDisable(GL20.GL_CULL_FACE);
        
        cloudBatch.begin(camera);
        cloudBatch.render(cloudInstance);
        cloudBatch.end();
        
        com.badlogic.gdx.Gdx.gl.glEnable(GL20.GL_CULL_FACE);
    }

    public void setFog(float start, float end, Color color) {
        cloudShader.setFog(start, end, color.r, color.g, color.b);
    }

    /** Set cloud base color for day/night transition (white at day, dark blue at night). */
    public void setCloudColor(float r, float g, float b) {
        cloudShader.setCloudColor(r, g, b);
    }

    public void dispose() {
        if (cloudModel != null) cloudModel.dispose();
        if (cloudBatch != null) cloudBatch.dispose();
        if (cloudShader != null) cloudShader.dispose();
    }
}
