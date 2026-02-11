package com.blocky.cubes.render;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.RenderContext;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.GdxRuntimeException;

/**
 * Custom shader for entities that includes fog effect.
 * Supports basic lighting and fog blending.
 */
public class FoggedEntityShader implements Shader {
    private ShaderProgram program;
    private RenderContext context;
    private int uProjViewTrans;
    private int uWorldTrans;
    private int uTexture;
    private int uCameraPos;
    private int uFogStart;
    private int uFogEnd;
    private int uFogColor;
    private int uDiffuseColor;
    
    private float[] cameraPos = {0f, 0f, 0f};
    private float fogStart = 100f;
    private float fogEnd = 500f;
    private float[] fogColor = {0.7f, 0.7f, 0.75f};
    private Matrix4 combined = new Matrix4();

    private static final String VERTEX_SHADER =
            "attribute vec3 a_position;\n" +
            "attribute vec4 a_color;\n" +
            "attribute vec2 a_texCoord0;\n" +
            "uniform mat4 u_projViewTrans;\n" +
            "uniform mat4 u_worldTrans;\n" +
            "uniform vec3 u_cameraPos;\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoord;\n" +
            "varying float v_depth;\n" +
            "void main() {\n" +
            "    v_texCoord = a_texCoord0;\n" +
            "    v_color = a_color;\n" +
            "    vec4 worldPos = u_worldTrans * vec4(a_position, 1.0);\n" +
            "    v_depth = length(worldPos.xyz - u_cameraPos);\n" +
            "    gl_Position = u_projViewTrans * worldPos;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#ifdef GL_ES\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoord;\n" +
            "varying float v_depth;\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform float u_fogStart;\n" +
            "uniform float u_fogEnd;\n" +
            "uniform vec3 u_fogColor;\n" +
            "uniform vec4 u_diffuseColor;\n" +
            "void main() {\n" +
            "    vec4 texColor = texture2D(u_texture, v_texCoord);\n" +
            "    vec4 finalColor = texColor * u_diffuseColor;\n" +
            "    float fogFactor = clamp((v_depth - u_fogStart) / (u_fogEnd - u_fogStart), 0.0, 1.0);\n" +
            "    finalColor.rgb = mix(finalColor.rgb, u_fogColor, fogFactor);\n" +
            "    gl_FragColor = finalColor;\n" +
            "}\n";

    @Override
    public void init() {
        program = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!program.isCompiled()) {
            throw new GdxRuntimeException("Fogged entity shader compile error:\n" + program.getLog());
        }
        uProjViewTrans = program.getUniformLocation("u_projViewTrans");
        uWorldTrans = program.getUniformLocation("u_worldTrans");
        uTexture = program.getUniformLocation("u_texture");
        uCameraPos = program.getUniformLocation("u_cameraPos");
        uFogStart = program.getUniformLocation("u_fogStart");
        uFogEnd = program.getUniformLocation("u_fogEnd");
        uFogColor = program.getUniformLocation("u_fogColor");
        uDiffuseColor = program.getUniformLocation("u_diffuseColor");
    }

    @Override
    public void begin(com.badlogic.gdx.graphics.Camera camera, RenderContext context) {
        this.context = context;
        program.bind();
        combined.set(camera.combined);
        program.setUniformMatrix(uProjViewTrans, combined);
        program.setUniformf(uCameraPos, cameraPos[0], cameraPos[1], cameraPos[2]);
        program.setUniformf(uFogStart, fogStart);
        program.setUniformf(uFogEnd, fogEnd);
        program.setUniformf(uFogColor, fogColor[0], fogColor[1], fogColor[2]);
        context.setDepthTest(GL20.GL_LEQUAL);
        context.setBlending(true, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    @Override
    public void render(Renderable renderable) {
        program.setUniformMatrix(uWorldTrans, renderable.worldTransform);

        // Bind texture
        TextureAttribute texAttr = (TextureAttribute) renderable.material.get(TextureAttribute.Diffuse);
        if (texAttr != null) {
            Texture texture = texAttr.textureDescription.texture;
            texture.bind(0);
            program.setUniformi(uTexture, 0);
        }
        
        // Pass diffuse color (for tinting/flash effect)
        com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute colAttr = 
            (com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute) renderable.material.get(com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute.Diffuse);
        if (colAttr != null) {
            program.setUniformf(uDiffuseColor, colAttr.color.r, colAttr.color.g, colAttr.color.b, colAttr.color.a);
        } else {
            program.setUniformf(uDiffuseColor, 1f, 1f, 1f, 1f);
        }

        renderable.meshPart.render(program);
    }

    @Override
    public void end() {
        // no-op
    }

    @Override
    public void dispose() {
        if (program != null) {
            program.dispose();
        }
    }

    @Override
    public boolean canRender(Renderable instance) {
        return instance.material.has(TextureAttribute.Diffuse);
    }

    @Override
    public int compareTo(Shader other) {
        return 0; // No specific sorting needed
    }

    public void setCameraPos(float x, float y, float z) {
        this.cameraPos[0] = x;
        this.cameraPos[1] = y;
        this.cameraPos[2] = z;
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
}
