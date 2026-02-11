package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.utils.ShaderProvider;

public class FoggedEntityShaderProvider implements ShaderProvider {
    private final FoggedEntityShader shader = new FoggedEntityShader();
    private boolean initialized = false;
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
        shader.setFogDistance(fogStart, fogEnd);
        shader.setFogColor(fogColor[0], fogColor[1], fogColor[2]);
        shader.setCameraPos(cameraPos[0], cameraPos[1], cameraPos[2]);
        return shader;
    }

    @Override
    public void dispose() {
        shader.dispose();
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
