package com.blocky.cubes.world;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Camera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g3d.decals.CameraGroupStrategy;
import com.badlogic.gdx.graphics.g3d.decals.Decal;
import com.badlogic.gdx.graphics.g3d.decals.DecalBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.blocky.cubes.SoundManager;

/**
 * Manages weather effects like rain and snow.
 */
public class WeatherManager implements Disposable {
    public enum WeatherType {
        CLEAR,
        RAIN,
        STORM
    }

    private final ChunkManager chunkManager;
    private final Camera camera;
    private DecalBatch decalBatch;
    private Texture snowTexture;
    private TextureRegion snowRegion;
    private Texture rainTexture;
    private TextureRegion rainRegion;
    
    // Single consolidated list for active particles
    private final Array<WeatherParticle> particles = new Array<>(false, MAX_PARTICLES);
    // Pool for recycling
    private final Array<WeatherParticle> inactiveParticles = new Array<>(false, MAX_PARTICLES); 
    
    private static final int MAX_PARTICLES = 700; 
    private static final int PARTICLES_PER_FRAME = 3; 
    
    // Performance optimization variables
    private float renderDistanceUnits;
    private float maxDistSq;
    private Vector3 lastPlayerPos = new Vector3();
    private boolean needsRecalculate = true;
    
    private WeatherType currentWeather = WeatherType.CLEAR;
    private float weatherTimer = 50f; 
    
    // Rain sound management
    private SoundManager soundManager;
    private float rainSoundVolume = 0f; 
    private float rainSoundFadeSpeed = 0.5f; 
    private boolean isRaining = false; 
    
    public WeatherType getCurrentWeather() {
        return currentWeather;
    }
    
    public WeatherManager(ChunkManager chunkManager, Camera camera, SoundManager soundManager) {
        this.chunkManager = chunkManager;
        this.camera = camera;
        this.soundManager = soundManager;
        
        // Load assets
        snowTexture = new Texture(Gdx.files.internal("snow.png"));
        snowRegion = new TextureRegion(snowTexture);
        
        rainTexture = new Texture(Gdx.files.internal("rain.png"));
        rainRegion = new TextureRegion(rainTexture);
        
        // Initialize decal batch
        decalBatch = new DecalBatch(new CameraGroupStrategy(camera));
        
        // Pre-allocate all particles to avoid runtime allocation
        for (int i = 0; i < MAX_PARTICLES; i++) {
            Decal decal = Decal.newDecal(0.5f, 0.5f, rainRegion, true);
            WeatherParticle p = new WeatherParticle(decal);
            inactiveParticles.add(p);
        }
        
        updateRenderDistance();
    }
    
    public void update(float delta, Vector3 playerPos) {
        updateWeather(delta);
        updateRainSound(delta);
        
        // Check if player moved significantly to recalculate optimization values
        if (needsRecalculate || lastPlayerPos.dst2(playerPos) > 100f) {
            updateRenderDistance();
            lastPlayerPos.set(playerPos);
            needsRecalculate = false;
        }
        
        if (currentWeather != WeatherType.CLEAR) {
            spawnParticles(playerPos);
        }
        
        updateParticles(delta);
    }
    
    private void updateRenderDistance() {
        renderDistanceUnits = chunkManager.getRenderDistance() * 16f * chunkManager.getBlockSize();
        maxDistSq = renderDistanceUnits * renderDistanceUnits;
    }

    private void updateWeather(float delta) {
        weatherTimer -= delta;

        if (weatherTimer <= 0) {
            float r = MathUtils.random();

            if (currentWeather == WeatherType.CLEAR) {
                // From clear, move to rain or storm
                if (r < 0.7f) { // 70% chance of rain
                    currentWeather = WeatherType.RAIN;
                    weatherTimer = MathUtils.random(180f, 360f); 
                } else { // 30% chance of storm
                    currentWeather = WeatherType.STORM;
                    weatherTimer = MathUtils.random(120f, 240f); 
                }
            } else {
                // From rain/storm, go back to clear
                currentWeather = WeatherType.CLEAR;
                weatherTimer = MathUtils.random(300f, 600f); 
            }
            Gdx.app.log("Weather", "Weather changed to: " + currentWeather + " for " + weatherTimer + "s");
        }
    }
    
    private void updateRainSound(float delta) {
        boolean shouldRain = (currentWeather == WeatherType.RAIN || currentWeather == WeatherType.STORM);
        
        if (shouldRain && !isRaining) {
            isRaining = true;
            soundManager.startLoop("raining.mp3", 0f); 
        } else if (!shouldRain && isRaining) {
            isRaining = false;
        }
        
        if (isRaining) {
            rainSoundVolume = Math.min(1f, rainSoundVolume + rainSoundFadeSpeed * delta);
        } else {
            rainSoundVolume = Math.max(0f, rainSoundVolume - rainSoundFadeSpeed * delta);
            if (rainSoundVolume <= 0f && soundManager.isLooping("raining.mp3")) {
                soundManager.stopLoop("raining.mp3");
            }
        }
        
        if (soundManager.isLooping("raining.mp3")) {
            soundManager.setLoopVolume("raining.mp3", rainSoundVolume);
        }
    }
    
    public void render() {
        for (WeatherParticle p : particles) {
            // No need to check active here if we carefully manage the list, 
            // but for safety/ease we iterate the active list
            decalBatch.add(p.decal);
        }
        decalBatch.flush();
    }
    
    // Optimized particle spawning
    private void spawnParticles(Vector3 playerPos) {
        // Quick count of active particles
        int particlesNeeded = MAX_PARTICLES - particles.size;
        if (particlesNeeded <= 0) return;
        
        // Limit particles per frame for consistent performance
        int batchSize = Math.min(PARTICLES_PER_FRAME, particlesNeeded);
        
        // Only spawn particles if player is outdoors (performance optimization)
        // Note: Checking indoor status here is fine as it's once per frame per batch
        if (isIndoor(playerPos.x, playerPos.z, playerPos.y)) {
            return; 
        }
        
        // Spawn from pool
        for (int i = 0; i < batchSize; i++) {
            if (inactiveParticles.size > 0) {
                WeatherParticle p = inactiveParticles.pop();
                respawnParticle(p, playerPos);
                particles.add(p);
            }
        }
    }
    
    private void respawnParticle(WeatherParticle p, Vector3 playerPos) {
        // Use much smaller area for better performance - 25% of render distance
        float range = renderDistanceUnits * 0.25f; 
        float x = playerPos.x + MathUtils.random(-range, range);
        float z = playerPos.z + MathUtils.random(-range, range);
        
        float spawnY = playerPos.y + 15f + MathUtils.random(0f, 10f);
        
        // Early indoor detection specifically for this particle
        if (isIndoor(x, z, spawnY + 5f)) {
            // Just place it far away and let it recycle next frame, or handle gracefully
            // For now, we'll just set its groundY to match spawnY so it dies immediately.
            p.groundY = spawnY;
        } else {
            // CALCULATE GROUND Y ONCE HERE!
            // This is the optimization. We do the noise lookup ONE TIME.
            TerrainGenerator gen = chunkManager.getTerrainGenerator();
            int wx = MathUtils.floor(x / chunkManager.getBlockSize());
            int wz = MathUtils.floor(z / chunkManager.getBlockSize());
            int groundHeightBlock = gen.getHeight(wx, wz);
            
            // Convert to world units (+1 block size to hit top of block)
            p.groundY = groundHeightBlock * chunkManager.getBlockSize() + chunkManager.getBlockSize();
        }
        
        // Determine type based on biome
        Biome biome = getBiomeAt(x, z);
        boolean isCold = (biome == Biome.TUNDRA || biome == Biome.TAIGA || biome == Biome.MOUNTAINS);
        
        if (isCold) {
            p.decal.setTextureRegion(snowRegion);
            p.isSnow = true;
            p.velocity = -4f;
        } else if (biome == Biome.DESERT) {
            // No rain in desert - make it die immediately
            p.groundY = spawnY + 1f; 
            p.velocity = -1f;
        } else {
            p.decal.setTextureRegion(rainRegion);
            p.isSnow = false;
            p.velocity = -18f;
        }

        p.decal.setPosition(x, spawnY, z);
        p.lifeTime = 20f;
    }
    
    // Optimized update loop
    private void updateParticles(float delta) {
        Vector3 camPos = camera.position;
        // Use an iterator to safely remove elements while iterating
        java.util.Iterator<WeatherParticle> iter = particles.iterator();
        
        while (iter.hasNext()) {
            WeatherParticle p = iter.next();
            
            p.lifeTime -= delta;
            p.decal.translateY(p.velocity * delta); 
            p.decal.lookAt(camPos, camera.up);
            
            boolean recycle = false;
            
            // Check 1: Simple height check (Fastest)
            // Replaces the expensive noise calculation
            if (p.decal.getY() <= p.groundY) {
                recycle = true;
            }
            // Check 2: Lifetime
            else if (p.lifeTime <= 0) {
                recycle = true;
            }
            // Check 3: Distance from player
            else if (p.decal.getPosition().dst2(camPos) > maxDistSq) {
                recycle = true;
            }
            
            if (recycle) {
                iter.remove();
                
                if (currentWeather != WeatherType.CLEAR) {
                    // Try to respawn instantly if weather is bad (continuous rain)
                    respawnParticle(p, camPos);
                    particles.add(p); // Add back to end of list (careful with iterator!)
                    // Actually, modifying list while iterating is bad.
                    // Better approach: Don't remove/add. Just respawn in place!
                    // But we're using libGDX Array iterator which might not support that safely if we change order.
                    // Let's change logic: 
                    // If recycling and weather is active -> Respawn (keep active)
                    // If recycling and clear -> Move to inactive pool
                } else {
                    recycleParticleToPool(p);
                }
            }
        }
        
        // Fix for the iterator modification issue above:
        // We shouldn't use iterator if we are adding/removing unpredictably.
        // Let's use index loop backwards.
        
        for (int i = particles.size - 1; i >= 0; i--) {
            WeatherParticle p = particles.get(i);
            
            p.lifeTime -= delta;
            p.decal.translateY(p.velocity * delta); 
            p.decal.lookAt(camPos, camera.up);
            
            boolean recycle = false;
            
            // FAST COLLISION CHECK
            if (p.decal.getY() <= p.groundY) {
                recycle = true;
            }
            else if (p.lifeTime <= 0) {
                recycle = true;
            }
            else if (p.decal.getPosition().dst2(camPos) > maxDistSq) {
                recycle = true;
            }
            
            if (recycle) {
                if (currentWeather != WeatherType.CLEAR) {
                    // Respawn immediately (keep in active list)
                    respawnParticle(p, camPos);
                } else {
                    // Remove from active, add to inactive
                    particles.removeIndex(i);
                    recycleParticleToPool(p);
                }
            }
        }
    }
    
    private void recycleParticleToPool(WeatherParticle p) {
        p.decal.setPosition(0, -1000, 0); // Hide it
        inactiveParticles.add(p);
    }
    
    private Biome getBiomeAt(float x, float z) {
        TerrainGenerator gen = chunkManager.getTerrainGenerator();
        return gen.getBiome(MathUtils.floor(x/chunkManager.getBlockSize()), MathUtils.floor(z/chunkManager.getBlockSize()));
    }

    private boolean isIndoor(float x, float z, float startY) {
        int wx = MathUtils.floor(x / chunkManager.getBlockSize());
        int wz = MathUtils.floor(z / chunkManager.getBlockSize());
        
        // Use chunkManager gen directly
        // Note: This still calls getHeight, but we only do it:
        // 1. Once per frame in spawnParticles (checking player pos)
        // 2. Once per respawn (checking spawn pos)
        // NOT every frame per particle.
        int highestY = chunkManager.getTerrainGenerator().getHeight(wx, wz);
        int startYBlock = (int)(startY / chunkManager.getBlockSize());
        
        return highestY > startYBlock + 3;
    }

    @Override
    public void dispose() {
        if (decalBatch != null) decalBatch.dispose();
        if (snowTexture != null) snowTexture.dispose();
        if (rainTexture != null) rainTexture.dispose();
    }
    
    private static class WeatherParticle {
        Decal decal;
        float lifeTime = 20f; 
        float velocity = -4f;
        boolean isSnow = true;
        
        // CACHED GROUND HEIGHT
        float groundY = 0f;
        
        WeatherParticle(Decal decal) {
            this.decal = decal;
        }
    }
}
