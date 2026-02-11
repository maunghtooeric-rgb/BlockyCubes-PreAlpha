package com.blocky.cubes.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.utils.RenderContext;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.GdxRuntimeException;

public class FastCloudShader implements Shader {
    private ShaderProgram program;
    private int uProjViewTrans;
    private int uWorldTrans;
    private int uTime;
    private int uFogStart;
    private int uFogEnd;
    private int uFogColor;
    private int uCameraPos;
    private int uCloudThreshold;
    private int uCloudScale;
    private int uCloudColor;

    private float time = 0;
    private float fogStart = 200f;
    private float fogEnd = 1000f;
    private float[] fogColor = {0.7f, 0.7f, 0.75f};
    private float[] cloudColor = {1f, 1f, 1f};
    private float[] cameraPos = {0f, 0f, 0f};
    private float cloudThreshold = 0.5f;
    private float cloudScale = 0.005f;

    private static final String VERTEX_SHADER =
            "attribute vec3 a_position;\n" +
            "uniform mat4 u_projViewTrans;\n" +
            "uniform mat4 u_worldTrans;\n" +
            "varying vec3 v_worldPos;\n" +
            "varying float v_depth;\n" +
            "uniform vec3 u_cameraPos;\n" +
            "void main() {\n" +
            "    vec4 worldPos = u_worldTrans * vec4(a_position, 1.0);\n" +
            "    v_worldPos = worldPos.xyz;\n" +
            "    v_depth = length(worldPos.xyz - u_cameraPos);\n" +
            "    gl_Position = u_projViewTrans * worldPos;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#ifdef GL_ES\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec3 v_worldPos;\n" +
            "varying float v_depth;\n" +
            "uniform float u_time;\n" +
            "uniform float u_fogStart;\n" +
            "uniform float u_fogEnd;\n" +
            "uniform vec3 u_fogColor;\n" +
            "uniform float u_cloudThreshold;\n" +
            "uniform float u_cloudScale;\n" +
            "uniform vec3 u_cloudColor;\n" +
            "\n" +
            "// Simple hash function for noise\n" +
            "float hash(vec2 p) {\n" +
            "    p = 50.0 * fract(p * 0.3183099 + vec2(0.71, 0.113));\n" +
            "    return -1.0 + 2.0 * fract(p.x * p.y * (p.x + p.y));\n" +
            "}\n" +
            "\n" +
            "// Value noise\n" +
            "float noise(vec2 p) {\n" +
            "    vec2 i = floor(p);\n" +
            "    vec2 f = fract(p);\n" +
            "    vec2 u = f * f * (3.0 - 2.0 * f);\n" +
            "    return mix(mix(hash(i + vec2(0.0, 0.0)), \n" +
            "                   hash(i + vec2(1.0, 0.0)), u.x), \n" +
            "               mix(hash(i + vec2(0.0, 1.0)), \n" +
            "                   hash(i + vec2(1.0, 1.0)), u.x), u.y);\n" +
            "}\n" +
            "\n" +
            "void main() {\n" +
            "    // Minecraft clouds are blocky. We floor the coordinates to create a grid effect.\n" +
            "    // A tile size of 60.0 units (12 blocks * 5 units/block) feels right.\n" +
            "    float tileSize = 60.0;\n" +
            "    \n" +
            "    // Offset X by time for eastward movement\n" +
            "    vec2 worldXZ = v_worldPos.xz;\n" +
            "    worldXZ.x += u_time * 5.0; // Movement speed\n" +
            "    \n" +
            "    vec2 flooredPos = floor(worldXZ / tileSize) * tileSize;\n" +
            "    vec2 samplePos = flooredPos * u_cloudScale;\n" +
            "    \n" +
            "    float n = (noise(samplePos) + 1.0) * 0.5;\n" +
            "    \n" +
            "    if (n < u_cloudThreshold) {\n" +
            "        discard;\n" +
            "    }\n" +
            "    \n" +
            "    // Cloud color: day = white, night = dark blue (smooth transition set by u_cloudColor)\n" +
            "    vec3 baseColor = u_cloudColor;\n" +
            "    \n" +
            "    // Apply fog (distant clouds fade into sky)\n" +
            "    float fogFactor = clamp((v_depth - u_fogStart) / (u_fogEnd - u_fogStart), 0.0, 1.0);\n" +
            "    vec3 finalColor = mix(baseColor, u_fogColor, fogFactor);\n" +
            "    \n" +
            "    gl_FragColor = vec4(finalColor, 0.8);\n" +
            "}\n";

    @Override
    public void init() {
        program = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!program.isCompiled()) {
            throw new GdxRuntimeException(program.getLog());
        }
        uProjViewTrans = program.getUniformLocation("u_projViewTrans");
        uWorldTrans = program.getUniformLocation("u_worldTrans");
        uTime = program.getUniformLocation("u_time");
        uFogStart = program.getUniformLocation("u_fogStart");
        uFogEnd = program.getUniformLocation("u_fogEnd");
        uFogColor = program.getUniformLocation("u_fogColor");
        uCameraPos = program.getUniformLocation("u_cameraPos");
        uCloudThreshold = program.getUniformLocation("u_cloudThreshold");
        uCloudScale = program.getUniformLocation("u_cloudScale");
        uCloudColor = program.getUniformLocation("u_cloudColor");
    }

    @Override
    public void begin(com.badlogic.gdx.graphics.Camera camera, RenderContext context) {
        program.bind();
        program.setUniformMatrix(uProjViewTrans, camera.combined);
        program.setUniformf(uTime, time);
        program.setUniformf(uFogStart, fogStart);
        program.setUniformf(uFogEnd, fogEnd);
        program.setUniformf(uFogColor, fogColor[0], fogColor[1], fogColor[2]);
        program.setUniformf(uCameraPos, camera.position.x, camera.position.y, camera.position.z);
        program.setUniformf(uCloudThreshold, cloudThreshold);
        program.setUniformf(uCloudScale, cloudScale);
        program.setUniformf(uCloudColor, cloudColor[0], cloudColor[1], cloudColor[2]);
        
        context.setDepthTest(GL20.GL_LEQUAL);
        context.setBlending(true, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    @Override
    public void render(Renderable renderable) {
        program.setUniformMatrix(uWorldTrans, renderable.worldTransform);
        renderable.meshPart.render(program);
    }

    @Override
    public void end() {
    }

    @Override
    public void dispose() {
        if (program != null) program.dispose();
    }

    @Override
    public int compareTo(Shader other) {
        return 0;
    }

    @Override
    public boolean canRender(Renderable instance) {
        return true;
    }

    public void setTime(float time) {
        this.time = time;
    }

    public void setFog(float start, float end, float r, float g, float b) {
        this.fogStart = start;
        this.fogEnd = end;
        this.fogColor[0] = r;
        this.fogColor[1] = g;
        this.fogColor[2] = b;
    }

    /** Set cloud base color (day = white, night = dark blue; smooth transition from Main). */
    public void setCloudColor(float r, float g, float b) {
        this.cloudColor[0] = r;
        this.cloudColor[1] = g;
        this.cloudColor[2] = b;
    }
}
