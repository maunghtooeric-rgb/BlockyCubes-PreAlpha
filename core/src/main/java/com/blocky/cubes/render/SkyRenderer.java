package com.blocky.cubes.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ShaderProvider;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.WeatherManager;

/**
 * Renders the sun and moon as billboarded quads that rotate around the sky
 * based on time of day, similar to Minecraft.
 */
public class SkyRenderer {
    private Model sunModel;
    private Model moonModel;
    private ModelInstance sunInstance;
    private ModelInstance moonInstance;
    private Texture sunTexture;
    private Texture moonTexture;
    private Model starsModel;
    private ModelInstance starsInstance;
    private Model skyDomeModel;
    private ModelInstance skyDomeInstance;
    private ModelBatch skyBatch;
    private ModelBatch foggedSkyBatch; // Separate batch for fogged sky dome
    
    private WeatherManager.WeatherType currentWeather = WeatherManager.WeatherType.CLEAR;

    // Sky dome radius - how far the sun/moon appear
    private final float skyRadius = 800f;
    // Size of the sun/moon quads
    private final float celestialSize = 120f;

    // Temporary vectors for calculations
    private final Vector3 sunPosition = new Vector3();
    private final Vector3 moonPosition = new Vector3();
    private final Vector3 tempVec = new Vector3();
    private final Matrix4 billboardMatrix = new Matrix4();

    public SkyRenderer() {
        skyBatch = new ModelBatch();
        createTextures();
        createModels();
    }
    
    /**
     * Constructor with fog shader provider for atmospheric sky dome.
     */
    public SkyRenderer(ShaderProvider fogShaderProvider) {
        skyBatch = new ModelBatch();
        foggedSkyBatch = new ModelBatch(fogShaderProvider);
        createTextures();
        createModels();
    }

    /**
     * Creates procedural sun and moon textures.
     */
    private void createTextures() {
        // Create sun texture - bright yellow/white circle with glow
        int sunSize = 64;
        Pixmap sunPixmap = new Pixmap(sunSize, sunSize, Pixmap.Format.RGBA8888);
        sunPixmap.setColor(0, 0, 0, 0);
        sunPixmap.fill();

        int sunCenter = sunSize / 2;
        float sunRadius = sunSize * 0.4f;

        for (int y = 0; y < sunSize; y++) {
            for (int x = 0; x < sunSize; x++) {
                float dx = x - sunCenter;
                float dy = y - sunCenter;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);

                if (dist < sunRadius) {
                    // Inner sun - bright white/yellow
                    float t = dist / sunRadius;
                    float r = 1f;
                    float g = 1f - t * 0.1f;
                    float b = 0.8f - t * 0.3f;
                    sunPixmap.setColor(r, g, b, 1f);
                    sunPixmap.drawPixel(x, y);
                } else if (dist < sunRadius * 1.5f) {
                    // Outer glow
                    float t = (dist - sunRadius) / (sunRadius * 0.5f);
                    float alpha = 1f - t;
                    alpha = alpha * alpha; // Smooth falloff
                    sunPixmap.setColor(1f, 0.95f, 0.7f, alpha * 0.6f);
                    sunPixmap.drawPixel(x, y);
                }
            }
        }
        sunTexture = new Texture(sunPixmap);
        sunPixmap.dispose();

        // Create moon texture - pale white/blue circle with craters
        int moonSize = 64;
        Pixmap moonPixmap = new Pixmap(moonSize, moonSize, Pixmap.Format.RGBA8888);
        moonPixmap.setColor(0, 0, 0, 0);
        moonPixmap.fill();

        int moonCenter = moonSize / 2;
        float moonRadius = moonSize * 0.4f;

        for (int y = 0; y < moonSize; y++) {
            for (int x = 0; x < moonSize; x++) {
                float dx = x - moonCenter;
                float dy = y - moonCenter;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);

                if (dist < moonRadius) {
                    // Base moon color - pale white/gray
                    float brightness = 0.85f + 0.1f * (float) Math.sin(x * 0.3f + y * 0.2f);

                    // Add some crater-like darker spots
                    float crater1Dist = (float) Math.sqrt((x - moonCenter + 8) * (x - moonCenter + 8) +
                            (y - moonCenter - 5) * (y - moonCenter - 5));
                    float crater2Dist = (float) Math.sqrt((x - moonCenter - 10) * (x - moonCenter - 10) +
                            (y - moonCenter + 8) * (y - moonCenter + 8));
                    float crater3Dist = (float) Math.sqrt((x - moonCenter + 3) * (x - moonCenter + 3) +
                            (y - moonCenter + 12) * (y - moonCenter + 12));

                    if (crater1Dist < 6) brightness -= 0.15f * (1f - crater1Dist / 6f);
                    if (crater2Dist < 8) brightness -= 0.12f * (1f - crater2Dist / 8f);
                    if (crater3Dist < 5) brightness -= 0.1f * (1f - crater3Dist / 5f);

                    // Edge darkening
                    float edgeFactor = dist / moonRadius;
                    brightness *= 1f - edgeFactor * 0.2f;

                    moonPixmap.setColor(brightness, brightness, brightness * 1.05f, 1f);
                    moonPixmap.drawPixel(x, y);
                } else if (dist < moonRadius * 1.2f) {
                    // Subtle glow
                    float t = (dist - moonRadius) / (moonRadius * 0.2f);
                    float alpha = 1f - t;
                    alpha = alpha * alpha;
                    moonPixmap.setColor(0.9f, 0.9f, 1f, alpha * 0.3f);
                    moonPixmap.drawPixel(x, y);
                }
            }
        }
        moonTexture = new Texture(moonPixmap);
        moonPixmap.dispose();
    }

    /**
     * Creates quad models for sun and moon.
     */
    private void createModels() {
        ModelBuilder modelBuilder = new ModelBuilder();

        // Sun model - textured quad with additive blending
        Material sunMat = new Material(
                TextureAttribute.createDiffuse(sunTexture),
                ColorAttribute.createDiffuse(Color.WHITE),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 1f)
        );

        modelBuilder.begin();
        MeshPartBuilder mpb = modelBuilder.part("sun", GL20.GL_TRIANGLES,
                Usage.Position | Usage.TextureCoordinates, sunMat);
        float half = celestialSize / 2f;
        // Create a quad facing +Z, we'll rotate it with billboarding
        mpb.rect(
                -half, -half, 0,  // bottom-left
                half, -half, 0,   // bottom-right
                half, half, 0,    // top-right
                -half, half, 0,   // top-left
                0, 0, 1           // normal
        );
        sunModel = modelBuilder.end();
        sunInstance = new ModelInstance(sunModel);

        // Moon model - similar quad
        Material moonMat = new Material(
                TextureAttribute.createDiffuse(moonTexture),
                ColorAttribute.createDiffuse(Color.WHITE),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 1f)
        );

        modelBuilder.begin();
        mpb = modelBuilder.part("moon", GL20.GL_TRIANGLES,
                Usage.Position | Usage.TextureCoordinates, moonMat);
        mpb.rect(
                -half, -half, 0,
                half, -half, 0,
                half, half, 0,
                -half, half, 0,
                0, 0, 1
        );
        moonModel = modelBuilder.end();
        moonInstance = new ModelInstance(moonModel);
        
        // Create stars model - many small white quads
        createStarsModel();
        
        // Create sky dome for atmospheric fog
        createSkyDomeModel();
    }

    /**
     * Creates a model with many small randomly placed stars.
     */
    private void createStarsModel() {
        ModelBuilder modelBuilder = new ModelBuilder();
        Material starMat = new Material(
                ColorAttribute.createDiffuse(Color.WHITE),
                new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 1f)
        );

        modelBuilder.begin();
        MeshPartBuilder mpb = modelBuilder.part("stars", GL20.GL_TRIANGLES,
                Usage.Position | Usage.ColorUnpacked, starMat);
        
        int numStars = 1500;
        float starSize = 1.5f;

        for (int i = 0; i < numStars; i++) {
            // Random direction
            float u = MathUtils.random();
            float v = MathUtils.random();
            float theta = 2f * MathUtils.PI * u;
            float phi = (float) Math.acos(2f * v - 1f);

            // Position on a slightly larger sphere than sun/moon to avoid depth issues
            float r = skyRadius * 1.05f;
            float x = r * MathUtils.sin(phi) * MathUtils.cos(theta);
            float y = r * MathUtils.sin(phi) * MathUtils.sin(theta);
            float z = r * MathUtils.cos(phi);

            // Create a small quad at this position facing the center
            tempVec.set(x, y, z).nor();
            Vector3 normal = tempVec.cpy();
            
            // Perpendicular vectors for the quad
            Vector3 axis1 = new Vector3(normal.y, -normal.x, 0).nor();
            if (axis1.len2() < 0.01f) axis1.set(0, normal.z, -normal.y).nor();
            Vector3 axis2 = axis1.cpy().crs(normal).nor();

            float half = starSize * 0.5f;
            mpb.rect(
                x - axis1.x * half - axis2.x * half, y - axis1.y * half - axis2.y * half, z - axis1.z * half - axis2.z * half,
                x + axis1.x * half - axis2.x * half, y + axis1.y * half - axis2.y * half, z + axis1.z * half - axis2.z * half,
                x + axis1.x * half + axis2.x * half, y + axis1.y * half + axis2.y * half, z + axis1.z * half + axis2.z * half,
                x - axis1.x * half + axis2.x * half, y - axis1.y * half + axis2.y * half, z - axis1.z * half + axis2.z * half,
                -normal.x, -normal.y, -normal.z
            );
        }

        starsModel = modelBuilder.end();
        starsInstance = new ModelInstance(starsModel);
    }
    
    /**
     * Creates a sky dome for atmospheric fog effects.
     */
    private void createSkyDomeModel() {
        ModelBuilder modelBuilder = new ModelBuilder();
        
        // Create a simple hemisphere for the sky dome
        Material skyDomeMat = new Material(
            ColorAttribute.createDiffuse(new Color(0.6f, 0.7f, 0.9f, 0.4f)), // More transparent for natural atmosphere
            new BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, 0.4f)
        );
        
        // Create a large sphere that will be rendered from the inside
        modelBuilder.begin();
        MeshPartBuilder mpb = modelBuilder.part("skyDome", GL20.GL_TRIANGLES,
                Usage.Position | Usage.Normal | VertexAttributes.Usage.ColorUnpacked, skyDomeMat);
        
        // Create a simple dome using triangles
        float radius = 1000f; // Adjusted for new fog range (400-784 units)
        int segments = 24; // More segments for smoother dome
        int rings = 12;
        
        for (int ring = 0; ring < rings; ring++) {
            float phi1 = (float) Math.PI * ring / rings;
            float phi2 = (float) Math.PI * (ring + 1) / rings;
            
            for (int segment = 0; segment < segments; segment++) {
                float theta1 = 2f * (float) Math.PI * segment / segments;
                float theta2 = 2f * (float) Math.PI * (segment + 1) / segments;
                
                // Only create vertices for the upper hemisphere (y >= 0)
                if (phi1 <= Math.PI / 2) {
                    // Calculate vertices with color gradient (darker at top, lighter at horizon)
                    Vector3 v1 = new Vector3(
                        (float) (Math.sin(phi1) * Math.cos(theta1) * radius),
                        (float) (Math.cos(phi1) * radius),
                        (float) (Math.sin(phi1) * Math.sin(theta1) * radius)
                    );
                    
                    Vector3 v2 = new Vector3(
                        (float) (Math.sin(phi1) * Math.cos(theta2) * radius),
                        (float) (Math.cos(phi1) * radius),
                        (float) (Math.sin(phi1) * Math.sin(theta2) * radius)
                    );
                    
                    if (phi2 <= Math.PI / 2) {
                        Vector3 v3 = new Vector3(
                            (float) (Math.sin(phi2) * Math.cos(theta2) * radius),
                            (float) (Math.cos(phi2) * radius),
                            (float) (Math.sin(phi2) * Math.sin(theta2) * radius)
                        );
                        
                        Vector3 v4 = new Vector3(
                            (float) (Math.sin(phi2) * Math.cos(theta1) * radius),
                            (float) (Math.cos(phi2) * radius),
                            (float) (Math.sin(phi2) * Math.sin(theta1) * radius)
                        );
                        
                        // Create triangles with vertex colors for gradient effect
                        // Natural sky gradient - lighter at horizon, darker at zenith
                        float zenithFactor = 1.0f - (phi1 / ((float) Math.PI / 2f));
                        float horizonFactor = phi1 / ((float) Math.PI / 2f);
                        
                        // Natural sky colors that blend well with fog
                        Color c1 = new Color(0.7f + horizonFactor * 0.2f, 0.8f + horizonFactor * 0.1f, 0.9f + horizonFactor * 0.05f, 0.4f);
                        Color c2 = new Color(0.7f + horizonFactor * 0.2f, 0.8f + horizonFactor * 0.1f, 0.9f + horizonFactor * 0.05f, 0.4f);
                        
                        mpb.setColor(c1);
                        mpb.triangle(v1, v2, v3);
                        mpb.setColor(c2);
                        mpb.triangle(v1, v3, v4);
                    }
                }
            }
        }
        
        skyDomeModel = modelBuilder.end();
        skyDomeInstance = new ModelInstance(skyDomeModel);
    }

    /**
     * Updates sun and moon positions based on time of day.
     *
     * @param timeOfDay 0.0 to 1.0, where 0.25 is noon, 0.75 is midnight
     * @param camera    The player's camera for billboarding
     * @param weather   The current weather type
     */
    public void update(float timeOfDay, PerspectiveCamera camera, WeatherManager.WeatherType weather) {
        this.currentWeather = weather;
        // Convert timeOfDay to angle
        // At timeOfDay = 0.0, sun is at horizon (rising)
        // At timeOfDay = 0.25, sun is at zenith (noon)
        // At timeOfDay = 0.5, sun is at horizon (setting)
        // At timeOfDay = 0.75, moon is at zenith (midnight)

        // Sun angle: starts at 0° (horizon), goes to 90° (noon), 180° (horizon/setting)
        float sunAngle = timeOfDay * 360f;

        // Calculate sun position on the sky dome
        // Sun orbits in the X-Y plane (east-west), with Z being north-south
        float sunX = MathUtils.cosDeg(sunAngle) * skyRadius;
        float sunY = MathUtils.sinDeg(sunAngle) * skyRadius;
        float sunZ = 0;

        // Position relative to camera
        sunPosition.set(camera.position).add(sunX, sunY, sunZ);

        // Moon is opposite the sun
        float moonAngle = sunAngle + 180f;
        float moonX = MathUtils.cosDeg(moonAngle) * skyRadius;
        float moonY = MathUtils.sinDeg(moonAngle) * skyRadius;
        float moonZ = 0;

        moonPosition.set(camera.position).add(moonX, moonY, moonZ);

        // Billboard the sun to face the camera
        billboardToCamera(sunInstance, sunPosition, camera);
        billboardToCamera(moonInstance, moonPosition, camera);

        // Stars move with the camera but don't rotate (they are fixed on the sphere)
        starsInstance.transform.setTranslation(camera.position);
        
        // Sky dome follows the camera
        skyDomeInstance.transform.setTranslation(camera.position);
    }

    /**
     * Makes a model instance face the camera (billboarding).
     * Uses the camera's view matrix for robust billboarding that works at any angle.
     */
    private void billboardToCamera(ModelInstance instance, Vector3 position, PerspectiveCamera camera) {
        // Get the camera's rotation matrix (view matrix without translation)
        // and invert it so the quad faces the camera
        billboardMatrix.set(camera.view);

        // Zero out the translation part of the view matrix
        billboardMatrix.val[Matrix4.M03] = 0;
        billboardMatrix.val[Matrix4.M13] = 0;
        billboardMatrix.val[Matrix4.M23] = 0;

        // Transpose the 3x3 rotation part to invert the rotation
        // (for orthogonal matrices, transpose = inverse)
        float tmp;
        tmp = billboardMatrix.val[Matrix4.M01];
        billboardMatrix.val[Matrix4.M01] = billboardMatrix.val[Matrix4.M10];
        billboardMatrix.val[Matrix4.M10] = tmp;

        tmp = billboardMatrix.val[Matrix4.M02];
        billboardMatrix.val[Matrix4.M02] = billboardMatrix.val[Matrix4.M20];
        billboardMatrix.val[Matrix4.M20] = tmp;

        tmp = billboardMatrix.val[Matrix4.M12];
        billboardMatrix.val[Matrix4.M12] = billboardMatrix.val[Matrix4.M21];
        billboardMatrix.val[Matrix4.M21] = tmp;

        // Set the position
        billboardMatrix.val[Matrix4.M03] = position.x;
        billboardMatrix.val[Matrix4.M13] = position.y;
        billboardMatrix.val[Matrix4.M23] = position.z;

        instance.transform.set(billboardMatrix);
    }

    /**
     * Renders the sun and moon.
     * Call this BEFORE rendering the world, with depth test disabled.
     *
     * @param camera    The player's camera
     * @param timeOfDay 0.0 to 1.0
     */
    public void render(PerspectiveCamera camera, float timeOfDay) {
        // Calculate precipitation fade factor
        float precipitationFade = 1.0f;
        if (currentWeather == WeatherManager.WeatherType.RAIN) precipitationFade = 0.3f;
        else if (currentWeather == WeatherManager.WeatherType.STORM) precipitationFade = 0.1f;
        
        // Disable depth test so sun/moon always appear behind everything
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // Render sky dome with fog shader if available
        if (foggedSkyBatch != null && skyDomeInstance != null) {
            foggedSkyBatch.begin(camera);
            foggedSkyBatch.render(skyDomeInstance);
            foggedSkyBatch.end();
        } else if (skyDomeInstance != null) {
            // Fallback to regular batch if fog shader not available
            skyBatch.begin(camera);
            skyBatch.render(skyDomeInstance);
            skyBatch.end();
        } else {
            Gdx.app.error("SkyRenderer", "Cannot render sky dome - skyDomeInstance is null");
        }

        // Render sun/moon/stars with regular batch
        skyBatch.begin(camera);

        // Only render sun when it's above the horizon (roughly)
        // Sun is above horizon when its Y position relative to camera is positive
        float sunAngle = timeOfDay * 360f;
        float sunY = MathUtils.sinDeg(sunAngle);

        if (sunY > -0.2f) {
            // Fade sun near horizon
            float sunAlpha = MathUtils.clamp((sunY + 0.2f) / 0.4f, 0f, 1f) * precipitationFade;
            Material sunMat = sunInstance.materials.get(0);
            BlendingAttribute blend = (BlendingAttribute) sunMat.get(BlendingAttribute.Type);
            if (blend != null) {
                blend.opacity = sunAlpha;
            }
            skyBatch.render(sunInstance);
        }

        // Only render moon when it's above the horizon
        float moonAngle = sunAngle + 180f;
        float moonY = MathUtils.sinDeg(moonAngle);

        if (moonY > -0.2f) {
            // Fade moon near horizon
            float moonAlpha = MathUtils.clamp((moonY + 0.2f) / 0.4f, 0f, 1f) * precipitationFade;
            Material moonMat = moonInstance.materials.get(0);
            BlendingAttribute blend = (BlendingAttribute) moonMat.get(BlendingAttribute.Type);
            if (blend != null) {
                blend.opacity = moonAlpha;
            }
            skyBatch.render(moonInstance);
        }

        // Render stars at night
        // Stars are most visible between sun setting and rising
        // timeOfDay: 0 = dawn, 0.25 = noon, 0.5 = dusk, 0.75 = midnight
            float starAlpha = 0f;
            if (currentWeather == WeatherManager.WeatherType.CLEAR) {
                // Simpler alpha calculation:
                // Max visibility at 0.75 (midnight)
                // Hidden at 0.25 (noon)
                // Transition between 0.5-0.6 (sunset) and 0.9-1.0 (sunrise)
                if (timeOfDay >= 0.5f || timeOfDay <= 0.1f) {
                    if (timeOfDay >= 0.5f && timeOfDay <= 0.6f) {
                        // Fade in during dusk (0.5 to 0.6)
                        starAlpha = (timeOfDay - 0.5f) / 0.1f;
                    } else {
                        // Fully visible at night
                        starAlpha = 1f;
                    }
                    
                    // Adjust for sunrise (starts at 0.0/1.0, fully gone by 0.1)
                    if (timeOfDay >= 0.0f && timeOfDay <= 0.1f) {
                        starAlpha = 1f - (timeOfDay / 0.1f);
                    }
                }
            }

            if (starAlpha > 0) {
            Material starMat = starsInstance.materials.get(0);
            BlendingAttribute blend = (BlendingAttribute) starMat.get(BlendingAttribute.Type);
            if (blend != null) {
                blend.opacity = starAlpha * 0.7f; // Make them slightly faint
            }
            skyBatch.render(starsInstance);
        }

        skyBatch.end();

        // Re-enable depth test for world rendering
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
    }

    /**
     * Sets fog parameters for the sky dome to match world fog.
     */
    public void setFogParameters(float fogStart, float fogEnd, float r, float g, float b) {
        
        if (skyDomeInstance != null && skyDomeInstance.materials.size > 0) {
            Material material = skyDomeInstance.materials.get(0);
            ColorAttribute colorAttr = (ColorAttribute) material.get(ColorAttribute.Diffuse);
            if (colorAttr != null) {
                // Darkness factor based on weather
                float weatherDarkness = 1.0f;
                if (currentWeather == WeatherManager.WeatherType.RAIN) weatherDarkness = 0.5f;
                else if (currentWeather == WeatherManager.WeatherType.STORM) weatherDarkness = 0.3f;
                
                colorAttr.color.set(r * weatherDarkness, g * weatherDarkness, b * weatherDarkness, 0.8f);
            }
        } else {
            Gdx.app.error("SkyRenderer", "Sky dome instance or materials are null!");
        }
    }
    
    /**
     * Gets the current sun height (for sky color calculations).
     *
     * @param timeOfDay 0.0 to 1.0
     * @return Sun height from -1 (below horizon) to 1 (zenith)
     */
    public float getSunHeight(float timeOfDay) {
        float sunAngle = timeOfDay * 360f;
        return MathUtils.sinDeg(sunAngle);
    }

    public void dispose() {
        if (sunModel != null) sunModel.dispose();
        if (moonModel != null) moonModel.dispose();
        if (sunTexture != null) sunTexture.dispose();
        if (moonTexture != null) moonTexture.dispose();
        if (starsModel != null) starsModel.dispose();
        if (skyDomeModel != null) skyDomeModel.dispose();
        if (skyBatch != null) skyBatch.dispose();
        if (foggedSkyBatch != null) foggedSkyBatch.dispose();
    }
}
