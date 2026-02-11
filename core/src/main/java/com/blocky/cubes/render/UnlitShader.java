package com.blocky.cubes.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g3d.Renderable;
import com.badlogic.gdx.graphics.g3d.Shader;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.RenderContext;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.GdxRuntimeException;

public class UnlitShader implements Shader {
    private ShaderProgram program;
    private RenderContext context;
    private int uProjViewTrans;
    private int uWorldTrans;
    private int uTexture;
    private int uUseTexture;
    private int uGlobalLight;
    private int uSkyColor;
    private int uAmbientLight;
    private int uFogStart;
    private int uFogEnd;
    private int uFogColor;
    private int uCameraPos;
    private float globalLight = 1f;
    private float[] skyColor = {0.55f, 0.7f, 0.9f};
    private float ambientLight = 0.3f;
    private float fogStart = 100f;
    private float fogEnd = 500f;
    private float[] fogColor = {0.7f, 0.7f, 0.75f};  // Neutral gray fog
    private float[] cameraPos = {0f, 0f, 0f};
    private Matrix4 combined = new Matrix4();

    private static final String VERTEX_SHADER =
            "attribute vec3 a_position;\n" +
            "attribute vec4 a_color;\n" +
            "attribute vec2 a_texCoord0;\n" +
            "uniform mat4 u_projViewTrans;\n" +
            "uniform mat4 u_worldTrans;\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoord;\n" +
            "varying vec3 v_position;\n" +
            "varying float v_depth;\n" +
            "uniform vec3 u_cameraPos;\n" +
            "void main() {\n" +
            "    v_texCoord = a_texCoord0;\n" +
            "    v_color = a_color;\n" +
            "    vec4 worldPos = u_worldTrans * vec4(a_position, 1.0);\n" +
            "    v_position = worldPos.xyz;\n" +
            "    v_depth = length(worldPos.xyz - u_cameraPos);  // Distance from camera for fog\n" +
            "    gl_Position = u_projViewTrans * worldPos;\n" +
            "}\n";

    private static final String FRAGMENT_SHADER =
            "#ifdef GL_ES\n" +
            "precision mediump float;\n" +
            "#endif\n" +
            "varying vec4 v_color;\n" +
            "varying vec2 v_texCoord;\n" +
            "varying vec3 v_position;\n" +
            "varying float v_depth;\n" +
            "uniform sampler2D u_texture;\n" +
            "uniform float u_globalLight;\n" +
            "uniform vec3 u_skyColor;\n" +
            "uniform float u_ambientLight;\n" +
            "uniform float u_fogStart;\n" +
            "uniform float u_fogEnd;\n" +
            "uniform vec3 u_fogColor;\n" +
            "uniform int u_useTexture;\n" +
            "\n" +
            "// Advanced lighting with natural brightness and depth fog\n" +
            "void main() {\n" +
            "    vec4 tex;\n" +
            "    if (u_useTexture == 1) {\n" +
            "        tex = texture2D(u_texture, v_texCoord);\n" +
            "        // Discard fully transparent pixels (alpha < 0.1)\n" +
            "        if (tex.a < 0.1) {\n" +
            "            discard;\n" +
            "        }\n" +
            "    } else {\n" +
            "        tex = vec4(1.0, 1.0, 1.0, 1.0); // White color for untextured materials\n" +
            "    }\n" +
            "    \n" +
            "    // v_color.rgb = base light (includes AO)\n" +
            "    // v_color.a = mask: 0.0 = light source, 1.0 = sky-lit\n" +
            "    \n" +
            "    // Smooth light blending with curves for better visuals\n" +
            "    float skyMultiplier = u_globalLight;\n" +
            "    \n" +
            "    // Apply smooth curve for more natural lighting transitions\n" +
            "    // Lighter gamma correction to preserve brightness\n" +
            "    skyMultiplier = pow(skyMultiplier, 0.85);\n" +
            "    \n" +
            "    // Separate light source from sky-lit blocks\n" +
            "    vec3 baseColor = v_color.rgb;\n" +
            "    float isSkyLit = v_color.a;\n" +
            "    \n" +
            "    // Day/night factor for sky light\n" +
            "    float skyFactor = u_globalLight;\n" +
            "    \n" +
            "    // Calculate final light level\n" +
            "    // For light sources (isSkyLit=0), we use baseBrightness directly (which is 1.0)\n" +
            "    // For sky-lit blocks (isSkyLit=1), we multiply by skyFactor and an ambient floor\n" +
            "    float lightAmount;\n" +
            "    if (isSkyLit > 0.5) {\n" +
            "        // Sky-lit: affected by day/night cycle and ambient light\n" +
            "        float ambient = u_ambientLight * 0.4;\n" +
            "        lightAmount = mix(ambient, 1.0, skyFactor);\n" +
            "    } else {\n" +
            "        // Not sky-lit (block light or light source): fully bright or gradient\n" +
            "        lightAmount = 1.0;\n" +
            "    }\n" +
            "    \n" +
            "    vec3 finalTint = baseColor * lightAmount;\n" +
            "    \n" +
            "    // Very subtle color grading to match time of day\n" +
            "    vec3 dayColor = vec3(1.0, 1.0, 0.95);    // Warm day\n" +
            "    vec3 nightColor = vec3(0.6, 0.7, 1.0);  // Cool night\n" +
            "    vec3 timeTint = mix(nightColor, dayColor, skyFactor);\n" +
            "    \n" +
            "    // Apply brightness and tint\n" +
            "    vec3 finalColor = tex.rgb * finalTint;\n" +
            "    finalColor *= mix(vec3(1.0), timeTint, 0.1); // 10% tint influence\n" +
            "    \n" +
            "    // Calculate fog based on distance (linear fog)\n" +
            "    float distance = v_depth;\n" +
            "    float fogFactor = clamp((distance - u_fogStart) / (u_fogEnd - u_fogStart), 0.0, 1.0);\n" +
            "    \n" +
            "    // Blend between final color and fog color based on distance\n" +
            "    finalColor = mix(finalColor, u_fogColor, fogFactor);\n" +
            "    \n" +
            "    gl_FragColor = vec4(finalColor, tex.a);\n" +
            "}\n";

    @Override
    public void init() {
        program = new ShaderProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (!program.isCompiled()) {
            throw new GdxRuntimeException("Unlit shader compile error:\n" + program.getLog());
        }
        uProjViewTrans = program.getUniformLocation("u_projViewTrans");
        uWorldTrans = program.getUniformLocation("u_worldTrans");
        uTexture = program.getUniformLocation("u_texture");
        uUseTexture = program.getUniformLocation("u_useTexture");
        uGlobalLight = program.getUniformLocation("u_globalLight");
        uSkyColor = program.getUniformLocation("u_skyColor");
        uAmbientLight = program.getUniformLocation("u_ambientLight");
        uFogStart = program.getUniformLocation("u_fogStart");
        uFogEnd = program.getUniformLocation("u_fogEnd");
        uFogColor = program.getUniformLocation("u_fogColor");
        uCameraPos = program.getUniformLocation("u_cameraPos");
    }

    @Override
    public void begin(com.badlogic.gdx.graphics.Camera camera, RenderContext context) {
        this.context = context;
        program.bind();
        combined.set(camera.combined);
        program.setUniformMatrix(uProjViewTrans, combined);
        program.setUniformf(uGlobalLight, globalLight);
        program.setUniformf(uSkyColor, skyColor[0], skyColor[1], skyColor[2]);
        program.setUniformf(uAmbientLight, ambientLight);
        program.setUniformf(uFogStart, fogStart);
        program.setUniformf(uFogEnd, fogEnd);
        program.setUniformf(uFogColor, fogColor[0], fogColor[1], fogColor[2]);
        program.setUniformf(uCameraPos, cameraPos[0], cameraPos[1], cameraPos[2]);
        context.setDepthTest(GL20.GL_LEQUAL);
        context.setBlending(false, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        // Enable backface culling for camera-based face visibility (like Minecraft)
        // This ensures glass back faces aren't visible from certain angles
        context.setCullFace(GL20.GL_BACK);
    }

    @Override
    public void render(Renderable renderable) {
        program.setUniformMatrix(uWorldTrans, renderable.worldTransform);

        TextureAttribute attr = (TextureAttribute) renderable.material.get(TextureAttribute.Diffuse);
        if (attr != null) {
            // Material has a texture
            Texture texture = attr.textureDescription.texture;
            texture.bind(0);
            program.setUniformi(uTexture, 0);
            program.setUniformi(uUseTexture, 1); // Enable texture sampling
        } else {
            // Material doesn't have a texture, use white texture
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, 0);
            program.setUniformi(uTexture, 0);
            program.setUniformi(uUseTexture, 0); // Disable texture sampling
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
        // Can render both textured and untextured materials now
        return true;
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

    @Override
    public int compareTo(Shader other) {
        return 0;
    }
}
