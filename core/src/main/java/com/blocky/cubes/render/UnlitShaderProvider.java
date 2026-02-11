package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.utils.ShaderProvider;

public class UnlitShaderProvider implements ShaderProvider {
    private final UnlitShader shader = new UnlitShader();
    private boolean initialized = false;
    private float globalLight = 1f;
    private float[] skyColor = {0.55f, 0.7f, 0.9f};
    private float ambientLight = 0.3f;
    private float fogStart = 100f;
    private float fogEnd = 500f;
    private float[] fogColor = {0.7f, 0.7f, 0.75f};
    private float[] cameraPos = {0f, 0f, 0f};

    @Override
    public Shader getShader(Renderable renderable) {
        if (!initialized) {
            shader.init();
            initialized = true;
        }
        shader.setGlobalLight(globalLight);
        shader.setSkyColor(skyColor[0], skyColor[1], skyColor[2]);
        shader.setAmbientLight(ambientLight);
        shader.setFogDistance(fogStart, fogEnd);
        shader.setFogColor(fogColor[0], fogColor[1], fogColor[2]);
        shader.setCameraPos(cameraPos[0], cameraPos[1], cameraPos[2]);
        return shader;
    }

    @Override
    public void dispose() {
        shader.dispose();
    }

    public void setGlobalLight(float value) {
        this.globalLight = Math.max(0f, Math.min(1f, value));
    }

    public void setSkyColor(float r, float g, float b) {
        this.skyColor[0] = Math.max(0f, Math.min(1f, r));
        this.skyColor[1] = Math.max(0f, Math.min(1f, g));
        this.skyColor[2] = Math.max(0f, Math.min(1f, b));
    }

    public void setAmbientLight(float value) {
        this.ambientLight = Math.max(0.2f, Math.min(1f, value));
    }

    public void setFogDistance(float start, float end) {
        this.fogStart = Math.max(1f, start);
        this.fogEnd = Math.max(this.fogStart + 1f, end);
    }

    public void setFogColor(float r, float g, float b) {
        this.fogColor[0] = Math.max(0f, Math.min(1f, r));
        this.fogColor[1] = Math.max(0f, Math.min(1f, g));
        this.fogColor[2] = Math.max(0f, Math.min(1f, b));
    }

    public void setCameraPos(float x, float y, float z) {
        this.cameraPos[0] = x;
        this.cameraPos[1] = y;
        this.cameraPos[2] = z;
    }
}

