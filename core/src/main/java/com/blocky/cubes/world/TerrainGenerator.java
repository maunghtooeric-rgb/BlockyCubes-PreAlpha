package com.blocky.cubes.world;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.MathUtils;
import java.util.Random;

/**
 * Generates terrain using simplex noise.
 * Uses 2D noise for heightmap and 3D noise for caves.
 * Also generates biome data (temperature/humidity) for tinting.
 */
public class TerrainGenerator {

    private final SimplexNoise heightNoise;
    private final SimplexNoise mountainNoise;
    private final SimplexNoise caveNoise;
    private final SimplexNoise detailNoise;
    private final SimplexNoise temperatureNoise;
    private final SimplexNoise humidityNoise;
    private final SimplexNoise wormNoise;
    private final SimplexNoise riverNoise;

    // Biome parameter noises
    private final SimplexNoise continentalNoise;
    private final SimplexNoise erosionNoise;
    private final SimplexNoise weirdnessNoise;
    private final SimplexNoise depthNoise;
    private final SimplexNoise floatingIslandNoise;
    private final SimplexNoise overhangNoise;
    private final SimplexNoise lakeNoise; // For lake generation

    // Mountain generation system using Perlin and Simplex noise
    private final MountainGenerator mountainGenerator;

    private final long seed;

    // Terrain parameters
    private static final int SEA_LEVEL = 64; // Water generation level
    private static final int WATER_LEVEL = 64; // Actual water level (same as sea level for now)
    private static final int MAX_HEIGHT = 256; // Allow very tall mountains
    private static final int MIN_HEIGHT = 0; // Bedrock level

    // Noise scales (larger = more stretched out features)
    private static final double HEIGHT_SCALE = 0.0004; // Base terrain scale (more gradual)
    private static final double MOUNTAIN_SCALE = 0.02; // Mountain scale (broader mountains)
    private static final double DETAIL_SCALE = 0.0015; // Detail/variation scale (reduced)
    private static final double BIOME_SCALE = 0.004; // Biome scale (smaller for more variety)
    private static final double RIVER_SCALE = 0.00006; // River scale (large flowing features)

    // Biome parameter scales (large features for smooth transitions)
    private static final double CONTINENTAL_SCALE = 0.005; // Very large features

    // Cave system: worm tunnels from surface down (early Minecraft style)
    private static final int CAVE_BEDROCK_Y = 8; // Don't carve below this (above bedrock)
    private static final int CAVE_ENTRANCE_OFFSET_MAX = 4; // Start 0–4 blocks below surface
    private static final int CAVE_RARITY = 2; // 1 in 2 chunks get cave worms (more common)
    private static final int MIN_CAVE_WORMS_PER_CHUNK = 2;
    private static final int MAX_CAVE_WORMS_PER_CHUNK = 6;
    private static final int MIN_CAVE_WORM_LENGTH = 150;
    private static final int MAX_CAVE_WORM_LENGTH = 400;
    private static final double MIN_CAVE_WORM_RADIUS = 2.5;
    private static final double MAX_CAVE_WORM_RADIUS = 5.5;
    private static final double CAVE_WORM_TURN_ANGLE = 0.35; // Weird, unexpected turns
    private static final double CAVE_WORM_SHARP_TURN_CHANCE = 0.09; // Occasional big direction change
    private static final double CAVE_WORM_SHARP_TURN_ANGLE = 1.4; // Radians
    private static final double CAVE_WORM_DOWNWARD_BIAS = 0.92; // Tend to go deeper
    private static final int CHUNK_CHECK_RADIUS = 1; // Check immediate neighbors for cross-chunk caves
    
    // Cache for generated worms to avoid recalculation
    private final java.util.Map<Long, boolean[][][]> wormCache = new java.util.concurrent.ConcurrentHashMap<>();

    // River parameters
    private static final double RIVER_THRESHOLD = 0.68; // Threshold for river detection
    private static final int RIVER_WIDTH = 3; // Width of river in blocks
    private static final int RIVER_SAND_WIDTH = 2; // Width of sand on each side of river

    // Vegetation parameters
    private static final float VEGETATION_SPAWN_CHANCE = 0.01f; // 1% chance for vegetation to spawn

    public TerrainGenerator(long seed) {
        this.seed = seed;
        this.heightNoise = new SimplexNoise(seed);
        this.mountainNoise = new SimplexNoise(seed + 1000);
        this.caveNoise = new SimplexNoise(seed + 2000);
        this.detailNoise = new SimplexNoise(seed + 3000);
        this.temperatureNoise = new SimplexNoise(seed + 4000);
        this.humidityNoise = new SimplexNoise(seed + 5000);
        this.wormNoise = new SimplexNoise(seed + 6000);
        this.riverNoise = new SimplexNoise(seed + 7000);
        this.lakeNoise = new SimplexNoise(seed + 8000);

        // Biome parameter noises
        this.continentalNoise = new SimplexNoise(seed + 8000);
        this.erosionNoise = new SimplexNoise(seed + 9000);
        this.weirdnessNoise = new SimplexNoise(seed + 10000);
        this.depthNoise = new SimplexNoise(seed + 11000);
        this.floatingIslandNoise = new SimplexNoise(seed + 12000);
        this.overhangNoise = new SimplexNoise(seed + 13000);

        // Initialize mountain generation system
        this.mountainGenerator = new MountainGenerator(seed);
    }

    /**
     * Get the surface height at a given world X/Z coordinate.
     * Integrates base terrain with specialized mountain generation.
     */
    public int getHeight(int worldX, int worldZ) {
        double x = worldX;
        double z = worldZ;

        // Minecraft-style layered noise: continent + terrain
        // Continent noise determines large-scale land vs ocean
        double continentValue = continentalNoise.fbm2D(
            x * CONTINENTAL_SCALE,
            z * CONTINENTAL_SCALE,
            4,
            0.5,
            2.0
        );
        continentValue = (continentValue + 1.0) * 0.5; // Normalize to 0-1

        // Debug: Log continent distribution for first chunk
        if (worldX == 0 && worldZ == 0) {
            System.out.println(
                "DEBUG: Continent value at origin: " + continentValue
            );
        }

        // Terrain noise determines local hills and mountains
        double terrainValue = heightNoise.fbm2D(
            x * HEIGHT_SCALE,
            z * HEIGHT_SCALE,
            6,
            0.5,
            2.0
        );
        terrainValue = (terrainValue + 1.0) * 0.5; // Normalize to 0-1

        // Mountain factor - broader, more gradual mountains with pointy peaks
        double mountainFactor = mountainNoise.fbm2D(
            x * MOUNTAIN_SCALE,
            z * MOUNTAIN_SCALE,
            4,
            0.4,
            2.0
        );
        mountainFactor = (mountainFactor + 1.0) * 0.5; // Normalize to 0-1

        // Create pointy peaks using exponential falloff
        mountainFactor = Math.pow(mountainFactor, 1.8); // Balanced power for Minecraft-style mountains

        // Add ridge noise for more realistic mountain shapes
        double ridgeNoise = mountainNoise.noise2D(
            x * MOUNTAIN_SCALE * 2.0,
            z * MOUNTAIN_SCALE * 2.0
        );
        double ridgeFactor = (ridgeNoise + 1.0) * 0.5;
        mountainFactor = mountainFactor * (0.7 + ridgeFactor * 0.3); // Ridge variation

        // Minecraft Beta-style layered approach: gradual transitions
        // Base height determined by continent (oceans vs land)
        double baseHeight;
        if (continentValue < 0.4) {
            // Ocean areas - low base height that gradually rises
            baseHeight = WATER_LEVEL - 10 + continentValue * 25; // Ends at WATER_LEVEL (64)
        } else if (continentValue < 0.7) {
            // Coastal/plains areas - gentle transition from water
            // Starts at WATER_LEVEL, rises to WATER_LEVEL + 13.5
            baseHeight = WATER_LEVEL + (continentValue - 0.4) * 45; 
        } else {
            // Mountain areas - higher terrain base
            // Starts at WATER_LEVEL + 13.5
            baseHeight = WATER_LEVEL + 13.5 + (continentValue - 0.7) * 60; 
        }

        // Add terrain variation on top of base height (reduced for smoother transitions)
        double terrainVariation = (terrainValue - 0.5) * 8; // -4 to +4 (reduced for stability)

        // Add mountains only in mountainous regions
        double mountainHeight = 0;
        if (continentValue > 0.6) {
            // Create jagged mountains with exponential scaling for peaks
            double mountainIntensity = (continentValue - 0.6) / 0.4; // 0 to 1 in mountains
            double jaggedFactor = Math.pow(mountainFactor, 2.2); // More dramatic peaks
            mountainHeight = jaggedFactor * 40 * mountainIntensity; // 0 to 40, reduced from 60

            // Add secondary mountain detail for roughness
            double mountainDetail = mountainNoise.noise2D(
                x * MOUNTAIN_SCALE * 4.0,
                z * MOUNTAIN_SCALE * 4.0
            );
            mountainHeight += mountainDetail * 4 * mountainIntensity; // Rough surface, reduced from 8
        }

        // Minecraft Beta-style detail noise for natural terrain
        double detail = detailNoise.fbm2D(
            x * DETAIL_SCALE,
            z * DETAIL_SCALE,
            3,
            0.5,
            2.0
        );
        detail = detail * 1.5; // Natural detail variation (reduced from 2.5)

        // Combine all layers
        double height = baseHeight + terrainVariation + mountainHeight + detail;

        // Add corner smoothing for mountain transitions
        if (continentValue > 0.5 && continentValue < 0.7) {
            // In transition zones: blend between mountain and terrain
            double transitionFactor = (continentValue - 0.5) / 0.2; // 0 to 1
            double cornerSmoothing = Math.sin(transitionFactor * Math.PI * 0.5); // Smooth curve
            height =
                height * cornerSmoothing + baseHeight * (1.0 - cornerSmoothing);
        }

        // Minecraft Beta-style mountain smoothing - preserve peaks, smooth bases
        double smoothingFactor = 0.04; // Reduced to preserve mountain features
        double smoothedHeight;

        if (continentValue > 0.6) {
            // In mountains: smooth less to preserve jagged peaks
            smoothedHeight =
                height * (1.0 - smoothingFactor * 0.5) +
                baseHeight * smoothingFactor * 0.5;
        } else {
            // In non-mountains: normal smoothing
            smoothedHeight =
                height * (1.0 - smoothingFactor) + baseHeight * smoothingFactor;
        }

        // Clamp to valid range with headroom for pointy peaks
        // This prevents clipping at Y=256 which creates flat plateaus
        int maxHeightWithHeadroom = MAX_HEIGHT - 10; // Leave 10 blocks for pointy peaks
        int baseTerrainHeight = Math.max(
            MIN_HEIGHT,
            Math.min(maxHeightWithHeadroom, (int) smoothedHeight)
        );

        // Apply enhanced mountain generation if in mountain biome
        if (mountainGenerator.isMountainBiome(worldX, worldZ)) {
            return mountainGenerator.applyMountainGeneration(
                worldX,
                worldZ,
                baseTerrainHeight,
                continentValue
            );
        }

        return baseTerrainHeight;
    }

    /**
     * Cave/worm tunnel check using chunk-based cache.
     * Caves are worm tunnels from surface down with weird turns (any Y).
     */
    public boolean isWormTunnel(int worldX, int worldY, int worldZ) {
        if (worldY < MIN_HEIGHT || worldY >= MAX_HEIGHT) return false;
        int chunkX = Math.floorDiv(worldX, 16);
        int chunkZ = Math.floorDiv(worldZ, 16);
        return checkCachedWorms(chunkX, chunkZ, worldX, worldY, worldZ);
    }

    /**
     * Check cached worm data for this chunk and immediate neighbors.
     * Much more efficient than regenerating worms for every block check.
     */
    private boolean checkCachedWorms(int chunkX, int chunkZ, int worldX, int worldY, int worldZ) {
        // Check this chunk and immediate neighbors only
        for (int dx = -CHUNK_CHECK_RADIUS; dx <= CHUNK_CHECK_RADIUS; dx++) {
            for (int dz = -CHUNK_CHECK_RADIUS; dz <= CHUNK_CHECK_RADIUS; dz++) {
                int checkChunkX = chunkX + dx;
                int checkChunkZ = chunkZ + dz;
                
                // Get or generate worm data for this chunk
                boolean[][][] wormData = getOrCreateWormData(checkChunkX, checkChunkZ);
                
                // Check if the world position is within this chunk's bounds and affected by worms
                if (isPositionInWormData(wormData, checkChunkX, checkChunkZ, worldX, worldY, worldZ)) {
                    return true;
                }
            }
        }
        
        return false;
    }

    /**
     * Get or create worm data for a chunk, using cache to avoid recalculation.
     */
    private boolean[][][] getOrCreateWormData(int chunkX, int chunkZ) {
        long chunkKey = ((long) chunkX << 32) | (chunkZ & 0xffffffffL);
        
        // Check cache first
        boolean[][][] cached = wormCache.get(chunkKey);
        if (cached != null) {
            return cached;
        }
        
        // Generate worm data for this chunk
        boolean[][][] wormData = generateWormDataForChunk(chunkX, chunkZ);
        
        // Cache the result
        wormCache.put(chunkKey, wormData);
        
        return wormData;
    }

    /**
     * Generate cave (worm) data for the target chunk.
     * Runs worms that start in this chunk and in all 8 neighbors, so tunnels
     * connect across chunks and from surface down into the deep.
     */
    private boolean[][][] generateWormDataForChunk(int targetChunkX, int targetChunkZ) {
        boolean[][][] wormData = new boolean[16][256][16];

        // Run worms that START in target chunk and in each neighbor; carve only into target chunk
        for (int dx = -CHUNK_CHECK_RADIUS; dx <= CHUNK_CHECK_RADIUS; dx++) {
            for (int dz = -CHUNK_CHECK_RADIUS; dz <= CHUNK_CHECK_RADIUS; dz++) {
                int startChunkX = targetChunkX + dx;
                int startChunkZ = targetChunkZ + dz;
                long chunkSeed = seed + startChunkX * 341873128712L + startChunkZ * 132897987541L;
                Random rand = new Random(chunkSeed);

                if (rand.nextInt(CAVE_RARITY) != 0) continue;

                int numWorms = MIN_CAVE_WORMS_PER_CHUNK + rand.nextInt(MAX_CAVE_WORMS_PER_CHUNK - MIN_CAVE_WORMS_PER_CHUNK + 1);
                for (int i = 0; i < numWorms; i++) {
                    generateCaveWorm(startChunkX, startChunkZ, targetChunkX, targetChunkZ, rand, wormData);
                }
            }
        }
        return wormData;
    }

    /**
     * Generate a single cave worm: starts at/near surface, winds down with weird turns.
     * Carves only into the target chunk so cross-chunk tunnels are correct.
     */
    private void generateCaveWorm(int startChunkX, int startChunkZ, int targetChunkX, int targetChunkZ, Random rand, boolean[][][] wormData) {
        float x = startChunkX * 16 + rand.nextFloat() * 16;
        float z = startChunkZ * 16 + rand.nextFloat() * 16;
        int wx = (int) Math.floor(x);
        int wz = (int) Math.floor(z);
        int surfaceY = getHeight(wx, wz);
        int entranceOffset = rand.nextInt(CAVE_ENTRANCE_OFFSET_MAX + 1);
        float y = (float) Math.max(CAVE_BEDROCK_Y + 2, surfaceY - entranceOffset);

        float yaw = rand.nextFloat() * 2 * (float) Math.PI;
        float pitch = -0.3f - rand.nextFloat() * 0.5f; // Start going down

        int length = MIN_CAVE_WORM_LENGTH + rand.nextInt(MAX_CAVE_WORM_LENGTH - MIN_CAVE_WORM_LENGTH + 1);
        float baseRadius = (float) (MIN_CAVE_WORM_RADIUS + rand.nextFloat() * (MAX_CAVE_WORM_RADIUS - MIN_CAVE_WORM_RADIUS));

        for (int step = 0; step < length; step++) {
            if (y < CAVE_BEDROCK_Y) break;

            float radius = calculateWormRadius(step, length, baseRadius);
            carveWormSphereIntoChunk(wormData, x, y, z, radius, targetChunkX, targetChunkZ);

            float hDist = (float) Math.cos(pitch);
            x += hDist * (float) Math.cos(yaw);
            y += (float) Math.sin(pitch);
            z += hDist * (float) Math.sin(yaw);

            // Smooth turn
            pitch += (rand.nextFloat() - 0.5f) * (float) CAVE_WORM_TURN_ANGLE;
            yaw += (rand.nextFloat() - 0.5f) * (float) CAVE_WORM_TURN_ANGLE;
            // Occasional sharp, unexpected turn
            if (rand.nextFloat() < CAVE_WORM_SHARP_TURN_CHANCE) {
                pitch += (rand.nextFloat() - 0.5f) * (float) CAVE_WORM_SHARP_TURN_ANGLE;
                yaw += (rand.nextFloat() - 0.5f) * (float) CAVE_WORM_SHARP_TURN_ANGLE;
            }
            pitch *= (float) CAVE_WORM_DOWNWARD_BIAS;
            pitch = (float) Math.max(-Math.PI * 0.6, Math.min(0.4f, pitch)); // Prefer going down, allow some up
            if (y < MIN_HEIGHT || y >= MAX_HEIGHT) break;
        }
    }

    /**
     * Carve a sphere at the worm position, writing only into the target chunk's worm data.
     * Used so worms that start in one chunk and cross into another still carve correctly.
     */
    private void carveWormSphereIntoChunk(boolean[][][] wormData, float wormX, float wormY, float wormZ, float radius, int targetChunkX, int targetChunkZ) {
        int radiusInt = (int) Math.ceil(radius);
        int centerBlockX = (int) Math.floor(wormX);
        int centerBlockY = (int) Math.floor(wormY);
        int centerBlockZ = (int) Math.floor(wormZ);

        for (int dx = -radiusInt; dx <= radiusInt; dx++) {
            for (int dy = -radiusInt; dy <= radiusInt; dy++) {
                for (int dz = -radiusInt; dz <= radiusInt; dz++) {
                    float distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq > radius * radius) continue;

                    int worldX = centerBlockX + dx;
                    int worldY = centerBlockY + dy;
                    int worldZ = centerBlockZ + dz;

                    int localX = worldX - targetChunkX * 16;
                    int localZ = worldZ - targetChunkZ * 16;
                    if (localX < 0 || localX >= 16 || localZ < 0 || localZ >= 16) continue;
                    if (worldY < 0 || worldY >= 256) continue;

                    wormData[localX][worldY][localZ] = true;
                }
            }
        }
    }

    /**
     * Check if a world position is affected by worm data.
     */
    private boolean isPositionInWormData(boolean[][][] wormData, int chunkX, int chunkZ, int worldX, int worldY, int worldZ) {
        // Convert to chunk-local coordinates
        int localX = worldX - chunkX * 16;
        int localY = worldY;
        int localZ = worldZ - chunkZ * 16;
        
        // Check bounds
        if (localX >= 0 && localX < 16 && localY >= 0 && localY < 256 && localZ >= 0 && localZ < 16) {
            return wormData[localX][localY][localZ];
        }
        
        return false;
    }

    /**
     * Calculate worm radius with tapering at start and end.
     */
    private float calculateWormRadius(int step, int totalLength, float baseRadius) {
        float progress = (float) step / totalLength;
        
        // Taper at start and end, fatter in middle
        float taperFactor;
        if (progress < 0.2f) {
            taperFactor = progress / 0.2f; // 0 to 1
        } else if (progress > 0.8f) {
            taperFactor = (1.0f - progress) / 0.2f; // 1 to 0
        } else {
            taperFactor = 1.0f; // Full radius in middle
        }
        
        return baseRadius * taperFactor;
    }


    /**
     * Cave check: worm tunnels from surface down with weird turns (early Minecraft style).
     * Same cache as isWormTunnel; caves connect terrain to deep underground.
     */
    public boolean isCave(int worldX, int worldY, int worldZ) {
        return isWormTunnel(worldX, worldY, worldZ);
    }

    /**
     * Check if a location is part of a river using Perlin noise.
     * Rivers flow through low-lying areas and carve channels.
     */
    public boolean isRiver(int worldX, int worldZ) {
        double x = worldX;
        double z = worldZ;

        // Use multi-octave noise for flowing river patterns
        double riverValue = 0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0;

        // Multiple octaves create sinuous river paths
        for (int octave = 0; octave < 3; octave++) {
            double sample = riverNoise.noise2D(
                x * RIVER_SCALE * frequency,
                z * RIVER_SCALE * frequency
            );
            riverValue += sample * amplitude;
            maxValue += amplitude;
            amplitude *= 0.5;
            frequency *= 2.0;
        }

        riverValue = (riverValue / maxValue + 1.0) * 0.5; // Normalize to 0-1

        // Rivers are high-threshold areas (creates thin river lines)
        return riverValue > RIVER_THRESHOLD;
    }

    /**
     * Get distance to nearest river center (for sand generation).
     * Returns distance in blocks, or -1 if not in a river area.
     */
    public double getDistanceToRiver(int worldX, int worldZ) {
        double x = worldX;
        double z = worldZ;

        double riverValue = 0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0;

        for (int octave = 0; octave < 3; octave++) {
            double sample = riverNoise.noise2D(
                x * RIVER_SCALE * frequency,
                z * RIVER_SCALE * frequency
            );
            riverValue += sample * amplitude;
            maxValue += amplitude;
            amplitude *= 0.5;
            frequency *= 2.0;
        }

        riverValue = (riverValue / maxValue + 1.0) * 0.5; // Normalize to 0-1

        // Convert river value to distance (1.0 = center, 0.0 = edge)
        // Distance grows as we move away from center
        double distanceToCenter =
            Math.abs(riverValue - RIVER_THRESHOLD) / (1.0 - RIVER_THRESHOLD);

        // Return distance in blocks, negative if too far from river
        double distance =
            distanceToCenter * (RIVER_WIDTH + RIVER_SAND_WIDTH * 2);

        if (distance > RIVER_WIDTH + RIVER_SAND_WIDTH * 2) {
            return -1; // Too far from river
        }

        return distance;
    }

    /**
     * Check if this block should be sand (on river edges).
     */
    public boolean shouldBeSand(int worldX, int worldZ) {
        if (!isRiver(worldX, worldZ)) {
            return false;
        }

        double distToRiver = getDistanceToRiver(worldX, worldZ);

        // Sand is on the edges of the river (outside the main channel)
        return (
            distToRiver > RIVER_WIDTH * 0.5 &&
            distToRiver <= RIVER_WIDTH * 0.5 + RIVER_SAND_WIDTH
        );
    }

    public long getSeed() {
        return seed;
    }

    public float getTemperature(int worldX, int worldZ) {
        double temp = temperatureNoise.fbm2D(
            worldX * BIOME_SCALE,
            worldZ * BIOME_SCALE,
            4,
            0.5,
            2.0
        );
        float normalized = (float) ((temp + 1.0) * 0.5);
        return MathUtils.clamp(normalized, 0f, 1f);
    }

    public float getHumidity(int worldX, int worldZ) {
        double humid = humidityNoise.fbm2D(
            worldX * BIOME_SCALE + 1000,
            worldZ * BIOME_SCALE + 1000,
            4,
            0.5,
            2.0
        );
        float normalized = (float) ((humid + 1.0) * 0.5);
        return MathUtils.clamp(normalized, 0f, 1f);
    }

    public float getChunkTemperature(
        int chunkX,
        int chunkZ,
        int sizeX,
        int sizeZ
    ) {
        int worldX0 = chunkX * sizeX;
        int worldZ0 = chunkZ * sizeZ;
        int cx = worldX0 + sizeX / 2;
        int cz = worldZ0 + sizeZ / 2;
        return getTemperature(cx, cz);
    }

    public float getChunkHumidity(
        int chunkX,
        int chunkZ,
        int sizeX,
        int sizeZ
    ) {
        int worldX0 = chunkX * sizeX;
        int worldZ0 = chunkZ * sizeZ;
        int cx = worldX0 + sizeX / 2;
        int cz = worldZ0 + sizeZ / 2;
        return getHumidity(cx, cz);
    }

    public Biome getBiome(int worldX, int worldZ) {
        float temperature = getTemperature(worldX, worldZ);
        float humidity = getHumidity(worldX, worldZ);

        // More balanced biome distribution - independent of height
        // Creates unusual landscapes at any altitude
        if (temperature > 0.7f && humidity < 0.4f) {
            return Biome.DESERT;
        }

        if (temperature < 0.35f && humidity < 0.6f) {
            return Biome.TUNDRA;
        }

        if (humidity > 0.65f) {
            return Biome.FOREST;
        }

        if (
            temperature > 0.45f &&
            temperature < 0.65f &&
            humidity > 0.3f &&
            humidity < 0.5f
        ) {
            return Biome.PLAINS;
        }

        // Default to plains for balanced distribution
        return Biome.PLAINS;
    }

    public int[][][] generateChunk(
        int chunkX,
        int chunkY,
        int chunkZ,
        int sizeX,
        int sizeY,
        int sizeZ
    ) {
        int[][][] blocks = new int[sizeX][sizeY][sizeZ];
        int worldX0 = chunkX * sizeX;
        int worldZ0 = chunkZ * sizeZ;

        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                int wx = worldX0 + x;
                int wz = worldZ0 + z;
                int h = getHeight(wx, wz);
                Biome biome = getBiome(wx, wz);

                // Adjust terrain height for rivers (carving)
                if (isRiver(wx, wz)) {
                    int riverDepth = 6; // Deep river channel
                    h -= riverDepth;

                    // Smooth transition at river edges would be nice but simple carving works for now
                }

                for (int y = 0; y < sizeY; y++) {
                    if (y <= h) {
                        // Terrain blocks
                        if (shouldBeSand(wx, wz) && y == h) {
                            blocks[x][y][z] = BlockWorld.BLOCK_SAND;
                        } else {
                            blocks[x][y][z] = getBlockForBiome(
                                biome,
                                y,
                                h,
                                wx,
                                wz
                            );
                        }
                    } else {
                        // Above terrain surface - check for water placement
                        boolean shouldPlaceWater = false;

                        // Minecraft-style ocean flooding: if terrain height is below water level, fill up to water level
                        if (h < WATER_LEVEL && y <= WATER_LEVEL) {
                            shouldPlaceWater = true;
                        }
                        // Check if this should be a lake above water level
                        else if (h > WATER_LEVEL && shouldBeLake(wx, wz)) {
                            int lakeWaterLevel = getLakeWaterLevel(wx, wz);
                            if (y <= lakeWaterLevel) {
                                shouldPlaceWater = true;
                            }
                        }

                        if (shouldPlaceWater) {
                            blocks[x][y][z] = BlockWorld.BLOCK_WATER;
                        } else {
                            blocks[x][y][z] = BlockWorld.BLOCK_AIR;
                        }

                        // Add beaches at water level
                        if (shouldPlaceWater && y == h) {
                            blocks[x][y][z] = BlockWorld.BLOCK_SAND;
                        }
                    }
                }

                // Carve caves and worm tunnels with connectivity checks
                for (int y = MIN_HEIGHT; y < sizeY; y++) {
                    if (
                        blocks[x][y][z] != BlockWorld.BLOCK_AIR &&
                        blocks[x][y][z] != BlockWorld.BLOCK_WATER
                    ) {
                        // Check if this block should be carved by caves/worms
                        boolean shouldCarve =
                            isCave(wx, y, wz) || isWormTunnel(wx, y, wz);

                        if (shouldCarve) {
                            // Prevent floating masses: only carve if connected to terrain below
                            // or if near surface (allow cave entrances)
                            int surfaceY = getHeight(wx, wz);

                            // Allow carving near surface (cave entrances)
                            if (y >= surfaceY - 5) {
                                // If below sea level, fill cave with water instead of air
                                blocks[x][y][z] = (y <= SEA_LEVEL)
                                    ? BlockWorld.BLOCK_WATER
                                    : BlockWorld.BLOCK_AIR;
                            }
                            // Allow carving if there's solid support below
                            else if (
                                y > MIN_HEIGHT &&
                                blocks[x][y - 1][z] != BlockWorld.BLOCK_AIR &&
                                blocks[x][y - 1][z] != BlockWorld.BLOCK_WATER
                            ) {
                                // Deep underwater caves can have water
                                blocks[x][y][z] = (y <= SEA_LEVEL)
                                    ? BlockWorld.BLOCK_WATER
                                    : BlockWorld.BLOCK_AIR;
                            }
                        }
                    }
                }
            }
        }

        // Pass 2: Surface Vegetation Spawning
        // Only spawn after all carving (rivers, caves) is done to ensure flowers aren't floating
        for (int x = 0; x < sizeX; x++) {
            for (int z = 0; z < sizeZ; z++) {
                int wx = worldX0 + x;
                int wz = worldZ0 + z;
                Biome biome = getBiome(wx, wz);
                int h = getHeight(wx, wz); // Get terrain height for water checking

                // Search downwards for the actual surface
                for (int y = sizeY - 2; y >= 0; y--) {
                    int block = blocks[x][y][z];
                    int above = blocks[x][y + 1][z];

                    // Only spawn on specific surface blocks if there's air above
                    if (
                        block != BlockWorld.BLOCK_AIR &&
                        above == BlockWorld.BLOCK_AIR
                    ) {
                        // Valid ground for vegetation: Grass terrain or Sand (but not in water)
                        // Check if this position is underwater
                        boolean isUnderwater = (y < WATER_LEVEL &&
                            h < WATER_LEVEL);
                        if (
                            (block == BlockWorld.BLOCK_GRASS_TERRAIN ||
                                block == BlockWorld.BLOCK_SAND) &&
                            !isUnderwater
                        ) {
                            blocks[x][y + 1][z] = generateVegetation(
                                biome,
                                wx,
                                wz,
                                y
                            );
                        }
                        break; // Found surface for this column, move to next column
                    }
                }
            }
        }

        return blocks;
    }

    /**
     * Check if a location should be a lake (depression above sea level).
     */
    private boolean shouldBeLake(int worldX, int worldZ) {
        // Get lake noise value
        double lakeValue = lakeNoise.noise2D(worldX * 0.003, worldZ * 0.003);
        lakeValue = (lakeValue + 1.0) * 0.5; // Normalize to 0-1

        // Lakes are rare depressions
        double lakeThreshold = 0.85; // High threshold for rarity

        // Check if this is a depression (lower than surrounding terrain)
        if (lakeValue > lakeThreshold) {
            int centerHeight = getHeight(worldX, worldZ);

            // Check surrounding heights
            int higherNeighbors = 0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    int neighborHeight = getHeight(worldX + dx, worldZ + dz);
                    if (neighborHeight > centerHeight + 1) {
                        higherNeighbors++;
                    }
                }
            }

            // Need enough higher neighbors to form a basin and must be above water level
            return (
                higherNeighbors >= 8 &&
                centerHeight > WATER_LEVEL + 10 &&
                centerHeight < MAX_HEIGHT - 20
            );
        }

        return false;
    }

    /**
     * Get the water level for a lake at this position.
     */
    private int getLakeWaterLevel(int worldX, int worldZ) {
        int baseHeight = getHeight(worldX, worldZ);

        // Find the lowest point in the surrounding area for water level
        int lowestPoint = baseHeight;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                int height = getHeight(worldX + dx, worldZ + dz);
                if (height < lowestPoint) {
                    lowestPoint = height;
                }
            }
        }

        // Water level is slightly above the lowest point, clamped to valid range
        int lakeWaterLevel = Math.min(lowestPoint + 2, baseHeight - 1);
        return Math.max(
            WATER_LEVEL + 5,
            Math.min(lakeWaterLevel, MAX_HEIGHT - 5)
        );
    }

    private int getBlockForBiome(
        Biome biome,
        int y,
        int surfaceY,
        int worldX,
        int worldZ
    ) {
        int depthFromSurface = surfaceY - y;

        switch (biome) {
            case DESERT:
                if (depthFromSurface <= 3) {
                    return BlockWorld.BLOCK_SAND;
                }
                return BlockWorld.BLOCK_TERRAIN_DIRT;
            case FOREST:
            case TAIGA:
            case PLAINS:
                if (depthFromSurface == 0) {
                    return BlockWorld.BLOCK_GRASS_TERRAIN;
                }
                return BlockWorld.BLOCK_TERRAIN_DIRT;
            case TUNDRA:
                if (depthFromSurface == 0) {
                    return BlockWorld.BLOCK_SNOW;
                }
                return BlockWorld.BLOCK_TERRAIN_DIRT;
            case MOUNTAINS:
                if (depthFromSurface == 0) {
                    return BlockWorld.BLOCK_GRASS_TERRAIN;
                }
                return BlockWorld.BLOCK_TERRAIN_DIRT;
            case OCEAN:
            default:
                return BlockWorld.BLOCK_TERRAIN_DIRT;
        }
    }

    /**
     * Generate vegetation for a given biome and position.
     */
    private int generateVegetation(
        Biome biome,
        int worldX,
        int worldZ,
        int surfaceY
    ) {
        // Use position-based seed for consistent generation
        long posSeed = (long) worldX * 312103L + (long) worldZ * 496103L + seed;
        Random rand = new Random(posSeed);
        float chance = rand.nextFloat();

        switch (biome) {
            case DESERT:
                if (chance < VEGETATION_SPAWN_CHANCE) {
                    return BlockWorld.BLOCK_DEAD_BUSH;
                }
                break;
            case PLAINS:
            case FOREST:
                if (chance < VEGETATION_SPAWN_CHANCE) {
                    float typeRand = rand.nextFloat();
                    if (typeRand < 0.2f) return BlockWorld.BLOCK_FLOWER;
                    if (typeRand < 0.4f) return BlockWorld.BLOCK_FERN;
                    return BlockWorld.BLOCK_SHORT_GRASS;
                }
                break;
            case TUNDRA:
                // No flowers generating at all
                break;
            default:
                break;
        }

        return BlockWorld.BLOCK_AIR;
    }

    public static Color computeBiomeTint(float temperature, float humidity) {
        float t = temperature; // 0..1
        float h = humidity; // 0..1

        // Minecraft Alpha style - very bright green leaves
        float r = lerp(0.1f, 0.05f + 0.2f * h, t); // Much lower red for pure green
        float g = lerp(0.7f + 0.3f * h, 0.95f, t); // Very high green for bright leaves
        float b = lerp(0.05f, 0.1f * h, t); // Very low blue for pure green

        return new Color(r, g, b, 1f);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * Math.max(0f, Math.min(1f, t));
    }

    /**
     * Check if a coordinate is in a mountain biome region
     * Mountains are relatively rare and clustered together
     */
    public boolean isMountainBiome(int worldX, int worldZ) {
        return mountainGenerator.isMountainBiome(worldX, worldZ);
    }

    /**
     * Get the slope steepness at a coordinate (0-1)
     * Higher values indicate steeper terrain
     */
    public double getMountainSlopesteepness(int worldX, int worldZ) {
        return mountainGenerator.getSlopesteepness(worldX, worldZ);
    }

    /**
     * Determine if terrain at this location is steep enough to affect gameplay
     * Useful for cave prevention or special block placement
     */
    public boolean isSteepTerrain(int worldX, int worldZ) {
        return mountainGenerator.isSteepTerrain(worldX, worldZ);
    }

    /**
     * Get debug information for mountain peak prominence
     * Returns a value from 0-1 indicating peak sharpness at this location
     */
    public double getDebugMountainPeakValue(int worldX, int worldZ) {
        return mountainGenerator.getDebugPeakValue(worldX, worldZ);
    }

    /**
     * Get debug information for mountain biome distribution
     * Returns a value from 0-1000 indicating likelihood of mountain at this location
     * Values above 250 are typically mountainous
     */
    public double getDebugMountainBiomeValue(int worldX, int worldZ) {
        return mountainGenerator.getDebugBiomeValue(worldX, worldZ);
    }

    /**
     * Get the raw mountain height contribution without base terrain
     * Useful for understanding how much mountains are affecting terrain
     */
    public double getDebugMountainHeightContribution(
        int worldX,
        int worldZ,
        int baseHeight,
        double continentValue
    ) {
        return mountainGenerator.getMountainHeight(
            worldX,
            worldZ,
            baseHeight,
            continentValue
        );
    }
}
