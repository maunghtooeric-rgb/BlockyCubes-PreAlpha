package com.blocky.cubes.world;

/**
 * Specialized mountain terrain generator using Perlin and Simplex noise.
 * Creates realistic mountains with sharp peaks, erosion patterns, and natural variation.
 *
 * Key features:
 * - Multiple noise octaves for complex mountain structures
 * - Turbulence and ridge noise for sharp peaks
 * - Erosion-like effects for natural valleys
 * - Mountain biome detection to control mountain frequency
 * - Realistic elevation changes with steep slopes
 */
public class MountainGenerator {

    private final PerlinNoise peakNoise; // Sharp peaks using Perlin
    private final PerlinNoise ridgeNoise; // Mountain ridges
    private final SimplexNoise erosionNoise; // Erosion patterns
    private final SimplexNoise roughnessNoise; // Surface roughness
    private final SimplexNoise slopeNoise; // Slope variation
    private final SimplexNoise valleyNoise; // Valley formation

    // Mountain generation parameters
    private static final double MOUNTAIN_PEAK_SCALE = 0.0008; // Scale for peak generation
    private static final double MOUNTAIN_RIDGE_SCALE = 0.0015; // Scale for ridge features
    private static final double MOUNTAIN_EROSION_SCALE = 0.003; // Scale for erosion patterns
    private static final double MOUNTAIN_ROUGHNESS_SCALE = 0.02; // Fine detail scale
    private static final double MOUNTAIN_SLOPE_SCALE = 0.004; // Slope variation
    private static final double MOUNTAIN_VALLEY_SCALE = 0.0012; // Valley scale

    // Height multipliers for different mountain features
    private static final double BASE_PEAK_HEIGHT = 70.0; // Base peak amplification (increased for taller peaks)
    private static final double RIDGE_HEIGHT_MULTIPLIER = 35.0; // Ridge prominence (increased)
    private static final double EROSION_DEPTH = 15.0; // Erosion valley depth
    private static final double ROUGHNESS_AMPLITUDE = 3.0; // Surface roughness
    private static final double VALLEY_DEPTH = 20.0; // Valley depth

    // Mountain frequency and distribution
    private static final double MOUNTAIN_RARITY = 0.6; // Higher = more common mountains
    private static final double MOUNTAIN_THRESHOLD = 0.65; // Noise threshold for mountains
    private static final double STEEP_SLOPE_THRESHOLD = 0.55; // Threshold for steep terrain
    private static final double PEAK_SHARPNESS = 3.0; // Exponent for peak acuteness (increased for sharper peaks)

    // Biome parameters
    private static final double MOUNTAIN_BIOME_SCALE = 0.0003; // Very large scale for biome regions
    private static final int MOUNTAIN_BIOME_THRESHOLD = 400; // Noise value threshold (0-1000)

    private final long seed;

    public MountainGenerator(long seed) {
        this.seed = seed;
        this.peakNoise = new PerlinNoise(seed + 20000);
        this.ridgeNoise = new PerlinNoise(seed + 21000);
        this.erosionNoise = new SimplexNoise(seed + 22000);
        this.roughnessNoise = new SimplexNoise(seed + 23000);
        this.slopeNoise = new SimplexNoise(seed + 24000);
        this.valleyNoise = new SimplexNoise(seed + 25000);
    }

    /**
     * Determine if a coordinate is in a mountain biome region
     * Mountains are relatively uncommon and clustered together
     */
    public boolean isMountainBiome(int worldX, int worldZ) {
        // Large-scale noise to determine mountain regions
        double mountainRegion = peakNoise.fbm2D(
            worldX * MOUNTAIN_BIOME_SCALE,
            worldZ * MOUNTAIN_BIOME_SCALE,
            3,
            0.6,
            2.2
        );
        mountainRegion = (mountainRegion + 1.0) * 500.0; // Convert to 0-1000 scale

        return mountainRegion > MOUNTAIN_BIOME_THRESHOLD;
    }

    /**
     * Get base mountain height at a coordinate
     * Only call this when already confirmed to be in mountain biome
     */
    public double getMountainHeight(
        int worldX,
        int worldZ,
        int baseHeight,
        double continentValue
    ) {
        double x = worldX;
        double z = worldZ;

        // Calculate peak prominence using Perlin noise
        double peakValue = peakNoise.fbm2D(
            x * MOUNTAIN_PEAK_SCALE,
            z * MOUNTAIN_PEAK_SCALE,
            5, // More octaves for complex peaks
            0.55, // Higher persistence for more dramatic features
            2.1 // Lacunarity for different scales
        );
        peakValue = (peakValue + 1.0) * 0.5; // Normalize to 0-1

        // Apply power curve to create sharp peaks
        double sharpPeaks = Math.pow(peakValue, PEAK_SHARPNESS);

        // Ridge features for realistic mountain silhouettes
        double ridgeValue = ridgeNoise.ridge2D(
            x * MOUNTAIN_RIDGE_SCALE,
            z * MOUNTAIN_RIDGE_SCALE,
            4,
            0.5,
            2.0,
            0.5
        );
        ridgeValue = Math.max(0.0, ridgeValue); // Clamp to positive

        // Combine peaks and ridges
        double peakStructure = (sharpPeaks * 0.6 + ridgeValue * 0.4);

        // Erosion patterns create valleys and natural-looking slopes
        double erosionPattern = erosionNoise.fbm2D(
            x * MOUNTAIN_EROSION_SCALE,
            z * MOUNTAIN_EROSION_SCALE,
            4,
            0.5,
            2.0
        );
        erosionPattern = (erosionPattern + 1.0) * 0.5;

        // Valley formation using valley noise
        double valleyPattern = valleyNoise.fbm2D(
            x * MOUNTAIN_VALLEY_SCALE,
            z * MOUNTAIN_VALLEY_SCALE,
            3,
            0.6,
            2.0
        );
        valleyPattern = (valleyPattern + 1.0) * 0.5;
        // Create valleys by inverting and scaling
        double valleys = Math.pow(1.0 - valleyPattern, 1.8) * VALLEY_DEPTH;

        // Calculate height from peak structure
        double mountainHeight = peakStructure * BASE_PEAK_HEIGHT;

        // Apply erosion to create natural-looking terrain
        // High erosion values create smoother areas, low values create rough areas
        double erosionInfluence = (erosionPattern - 0.5) * EROSION_DEPTH;
        mountainHeight += erosionInfluence;

        // Subtract valleys to create natural depression zones
        mountainHeight -= valleys * 0.5;

        // Surface roughness - add fine detail to the surface
        double roughness = roughnessNoise.fbm2D(
            x * MOUNTAIN_ROUGHNESS_SCALE,
            z * MOUNTAIN_ROUGHNESS_SCALE,
            3,
            0.5,
            2.0
        );
        roughness = (roughness - 0.5) * ROUGHNESS_AMPLITUDE;
        mountainHeight += roughness;

        // Slope variation - adds steepness changes
        double slopeVariation = slopeNoise.noise2D(
            x * MOUNTAIN_SLOPE_SCALE,
            z * MOUNTAIN_SLOPE_SCALE
        );
        slopeVariation = (slopeVariation + 1.0) * 0.5;
        // Steeper mountains in regions with high slope variation
        mountainHeight *= (0.8 + slopeVariation * 0.4);

        // Amplify mountains based on continent value (more dramatic in mountain regions)
        double continentAmplifier = Math.max(0.5, (continentValue - 0.6) / 0.4);
        mountainHeight *= continentAmplifier;

        return mountainHeight;
    }

    /**
     * Get slope steepness at a coordinate (0-1, where 1 is very steep)
     * Used for determining terrain characteristics
     */
    public double getSlopesteepness(int worldX, int worldZ) {
        double slopeValue = slopeNoise.fbm2D(
            worldX * MOUNTAIN_SLOPE_SCALE,
            worldZ * MOUNTAIN_SLOPE_SCALE,
            3,
            0.5,
            2.0
        );
        slopeValue = (slopeValue + 1.0) * 0.5; // Normalize to 0-1
        return slopeValue;
    }

    /**
     * Determine if terrain at this location should be considered "steep"
     * Useful for cave prevention or special block placement
     */
    public boolean isSteepTerrain(int worldX, int worldZ) {
        double steepness = getSlopesteepness(worldX, worldZ);
        return steepness > STEEP_SLOPE_THRESHOLD;
    }

    /**
     * Get turbulent mountain variation for dramatic peaks and valleys
     * Creates more chaotic, dramatic mountain features
     */
    public double getTurbulentMountainHeight(
        int worldX,
        int worldZ,
        int baseHeight
    ) {
        double x = worldX;
        double z = worldZ;

        // Turbulent peaks
        double turbulence = peakNoise.turbulence2D(
            x * MOUNTAIN_PEAK_SCALE * 0.8,
            z * MOUNTAIN_PEAK_SCALE * 0.8,
            4,
            0.5,
            2.1
        );

        // Ridge noise for mountain crests
        double ridges = ridgeNoise.ridge2D(
            x * MOUNTAIN_RIDGE_SCALE,
            z * MOUNTAIN_RIDGE_SCALE,
            3,
            0.55,
            2.0,
            0.6
        );

        // Combine turbulent features
        double dramaticPeaks =
            (turbulence * 0.5 + ridges * 0.5) * BASE_PEAK_HEIGHT;

        return dramaticPeaks;
    }

    /**
     * Apply mountain generation to modify terrain height
     * This is the main entry point for integrating mountains into terrain
     */
    public int applyMountainGeneration(
        int worldX,
        int worldZ,
        int baseHeight,
        double continentValue
    ) {
        // Check if in mountain biome
        if (!isMountainBiome(worldX, worldZ)) {
            return baseHeight;
        }

        // Check if terrain is actually mountainous at this location
        double mountainFactor = peakNoise.fbm2D(
            worldX * MOUNTAIN_PEAK_SCALE,
            worldZ * MOUNTAIN_PEAK_SCALE,
            4,
            0.55,
            2.1
        );
        mountainFactor = (mountainFactor + 1.0) * 0.5;

        // Apply mountain generation if factor is high enough
        if (mountainFactor < (1.0 - MOUNTAIN_RARITY)) {
            return baseHeight;
        }

        // Generate mountain height
        double mountainHeight = getMountainHeight(
            worldX,
            worldZ,
            baseHeight,
            continentValue
        );

        // Prevent negative mountain height (valley subtraction shouldn't create holes)
        if (mountainHeight < 0.0) {
            mountainHeight = 0.0;
        }

        // Slightly amplify the strongest peaks (when mountainFactor is very high)
        if (mountainFactor > 0.9) {
            mountainHeight *= 1.25;
        }

        // Combine with base height
        double finalHeight = baseHeight + mountainHeight;

        // Ensure height is within valid bounds
        int maxHeight = 256;
        int minHeight = 0;
        return Math.max(minHeight, Math.min(maxHeight - 10, (int) finalHeight));
    }

    /**
     * Get raw peak value for debugging or visualization (0-1)
     */
    public double getDebugPeakValue(int worldX, int worldZ) {
        double peakValue = peakNoise.fbm2D(
            worldX * MOUNTAIN_PEAK_SCALE,
            worldZ * MOUNTAIN_PEAK_SCALE,
            5,
            0.55,
            2.1
        );
        return (peakValue + 1.0) * 0.5;
    }

    /**
     * Get raw biome value for debugging or visualization (0-1000)
     */
    public double getDebugBiomeValue(int worldX, int worldZ) {
        double mountainRegion = peakNoise.fbm2D(
            worldX * MOUNTAIN_BIOME_SCALE,
            worldZ * MOUNTAIN_BIOME_SCALE,
            3,
            0.6,
            2.2
        );
        return (mountainRegion + 1.0) * 500.0;
    }
}
