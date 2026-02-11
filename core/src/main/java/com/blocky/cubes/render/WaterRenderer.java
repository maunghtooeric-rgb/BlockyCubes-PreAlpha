package com.blocky.cubes.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.ChunkManager;

/**
 * Polished WaterRenderer with fog support and jitter-free animation.
 * Renders a single massive quad at Y=405.5.
 */
public class WaterRenderer {

    private ShaderProgram shader;
    private Mesh waterMesh;
    private float blockSize;
    private Texture atlas;
    private float timeModifier = 0;

    // Water plane configuration
    private static final float WATER_LEVEL = 357.0f;
    private static final float WATER_ALPHA = 0.5f;
    private static final float TILE_SCALE = 0.05f;

    // Fog settings (default, will be updated from Main)
    private float fogStart = 100f;
    private float fogEnd = 500f;
    private float[] fogColor = { 0.7f, 0.7f, 0.75f };

    public WaterRenderer(ChunkManager world, float blockSize, Texture atlas) {
        this.blockSize = blockSize;
        this.atlas = atlas;

        initShader();
        createMesh();
    }

    private void initShader() {
        String vertexShader =
            "#version 100\n" +
            "#ifdef GL_ES\n" +
            "precision highp float;\n" +
            "#endif\n" +
            "attribute vec3 a_position;\n" +
            "\n" +
            "uniform mat4 u_projViewTrans;\n" +
            "uniform vec3 u_cameraPos;\n" +
            "\n" +
            "varying vec2 v_uvPos;\n" +
            "varying float v_depth;\n" +
            "\n" +
            "void main() {\n" +
            "    v_uvPos = a_position.xz - u_cameraPos.xz;\n" +
            "    v_depth = distance(a_position.xyz, u_cameraPos.xyz);\n" +
            "    gl_Position = u_projViewTrans * vec4(a_position, 1.0);\n" +
            "}\n";

        String fragmentShader =
            "#version 100\n" +
            "#ifdef GL_ES\n" +
            "precision highp float;\n" +
            "#endif\n" +
            "\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform float u_time;\n" +
            "uniform float u_alpha;\n" +
            "uniform float u_tileScale;\n" +
            "uniform float u_fogStart;\n" +
            "uniform float u_fogEnd;\n" +
            "uniform vec3 u_fogColor;\n" +
            "uniform vec3 u_cameraPos;\n" +
            "\n" +
            "varying vec2 v_uvPos;\n" +
            "varying float v_depth;\n" +
            "\n" +
            "void main() {\n" +
            "    float tilesPerRow = 16.0;\n" +
            "    float tileSize = 1.0 / tilesPerRow;\n" +
            "    \n" +
            "    int frame = int(mod(u_time * 2.0, 4.0));\n" +
            "    float uStart = (6.0 + float(frame)) * tileSize;\n" +
            "    \n" +
            "    vec2 phase = fract(u_cameraPos.xz * u_tileScale);\n" +
            "    vec2 localUV = fract(v_uvPos * u_tileScale + phase);\n" +
            "    vec2 finalUV = vec2(uStart + localUV.x * tileSize, localUV.y * tileSize);\n" +
            "    \n" +
            "    vec4 texColor = texture2D(u_texture, finalUV);\n" +
            "    \n" +
            "    // Calculate fog factor - only apply fog at very far distances\n" +
            "    // This keeps the water texture visible at close/medium range\n" +
            "    float fogFactor = clamp((v_depth - u_fogStart) / (u_fogEnd - u_fogStart), 0.0, 1.0);\n" +
            "    fogFactor = pow(fogFactor, 2.5); // Stronger bias towards distant-only fog\n" +
            "    \n" +
            "    // Apply underwater blue tint effect\n" +
            "    vec3 underwaterTint = vec3(0.2, 0.5, 0.9); // Bluish water color\n" +
            "    vec3 finalRGB = mix(texColor.rgb, underwaterTint, 0.6); // 60% blue tint\n" +
            "    finalRGB = mix(finalRGB, u_fogColor, fogFactor * 0.6); // Apply fog on top\n" +
            "    \n" +
            "    // Final alpha - 50% transparent, increase opacity in fog\n" +
            "    float finalAlpha = mix(u_alpha, 0.8, fogFactor);\n" +
            "    \n" +
            "    gl_FragColor = vec4(finalRGB, finalAlpha);\n" +
            "}\n";

        shader = new ShaderProgram(vertexShader, fragmentShader);
        if (!shader.isCompiled()) {
            throw new RuntimeException(
                "Water shader compilation failed:\n" + shader.getLog()
            );
        }
    }

    private void createMesh() {
        waterMesh = new Mesh(
            true,
            4,
            6,
            new VertexAttribute(
                VertexAttributes.Usage.Position,
                3,
                "a_position"
            )
        );

        short[] indices = { 0, 1, 2, 0, 2, 3 };
        waterMesh.setIndices(indices);
    }

    public void setFogParams(
        float start,
        float end,
        float r,
        float g,
        float b
    ) {
        this.fogStart = start;
        this.fogEnd = end;
        this.fogColor[0] = r;
        this.fogColor[1] = g;
        this.fogColor[2] = b;
    }

    public void render(Matrix4 projViewTrans, Vector3 cameraPos) {
        timeModifier += Gdx.graphics.getDeltaTime();

        // Prepare GL state
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDepthMask(false);
        //Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        //Gdx.gl.glCullFace(GL20.GL_BACK);

        shader.begin();
        shader.setUniformMatrix("u_projViewTrans", projViewTrans);
        shader.setUniformf("u_time", timeModifier);
        shader.setUniformf("u_alpha", WATER_ALPHA);
        shader.setUniformf("u_tileScale", TILE_SCALE);
        shader.setUniformf(
            "u_cameraPos",
            cameraPos.x,
            cameraPos.y,
            cameraPos.z
        );
        shader.setUniformf("u_fogStart", fogStart);
        shader.setUniformf("u_fogEnd", fogEnd);
        shader.setUniformf("u_fogColor", fogColor[0], fogColor[1], fogColor[2]);
        shader.setUniformi("u_texture", 0);
        atlas.bind(0);

        // Massive quad centered on camera
        float planeSize = 4000.0f;
        float x0 = cameraPos.x - planeSize / 2f;
        float z0 = cameraPos.z - planeSize / 2f;
        float x1 = cameraPos.x + planeSize / 2f;
        float z1 = cameraPos.z + planeSize / 2f;

        // Ensure winding order is correct for GL_BACK culling
        // Counter-clockwise usually means front face
        float[] vertices = {
            x0,
            WATER_LEVEL,
            z0,
            x1,
            WATER_LEVEL,
            z0,
            x1,
            WATER_LEVEL,
            z1,
            x0,
            WATER_LEVEL,
            z1,
        };

        waterMesh.setVertices(vertices);
        waterMesh.render(shader, GL20.GL_TRIANGLES);

        shader.end();

        Gdx.gl.glDepthMask(true);
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    public void dispose() {
        if (shader != null) shader.dispose();
        if (waterMesh != null) waterMesh.dispose();
    }
}
