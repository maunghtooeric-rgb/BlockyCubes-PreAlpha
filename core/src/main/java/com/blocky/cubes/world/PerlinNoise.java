package com.blocky.cubes.world;

/**
 * Perlin Noise implementation for terrain generation.
 * Uses gradient-based noise for smooth, continuous values.
 * Provides an alternative to Simplex noise with different characteristics.
 */
public class PerlinNoise {

    private static final int PERMUTATION_SIZE = 256;
    private final int[] perm = new int[PERMUTATION_SIZE * 2];
    private static final double FADE_CURVE_FACTOR = 6.0; // Controls smoothness of transitions

    public PerlinNoise(long seed) {
        int[] p = new int[PERMUTATION_SIZE];

        // Initialize permutation table
        for (int i = 0; i < PERMUTATION_SIZE; i++) {
            p[i] = i;
        }

        // Shuffle using seed for deterministic randomization
        java.util.Random random = new java.util.Random(seed);
        for (int i = PERMUTATION_SIZE - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int temp = p[i];
            p[i] = p[j];
            p[j] = temp;
        }

        // Duplicate permutation table for wrapping
        for (int i = 0; i < PERMUTATION_SIZE; i++) {
            perm[PERMUTATION_SIZE + i] = perm[i] = p[i];
        }
    }

    /**
     * Fade curve for smooth interpolation (Perlin's original smoothstep)
     * f(t) = 6t^5 - 15t^4 + 10t^3
     */
    private static double fade(double t) {
        return t * t * t * (t * (t * FADE_CURVE_FACTOR - 15.0) + 10.0);
    }

    /**
     * Gradient function - dot product of gradient vector with distance vector
     */
    private static double grad(int hash, double x, double y) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 8 ? y : x;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /**
     * Gradient function for 3D noise
     */
    private static double grad(int hash, double x, double y, double z) {
        int h = hash & 15;
        double u = h < 8 ? x : y;
        double v = h < 8 ? y : z;
        return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
    }

    /**
     * 2D Perlin noise - produces smooth, continuous values from -1 to 1
     */
    public double noise2D(double x, double y) {
        int xi = (int) Math.floor(x) & 255;
        int yi = (int) Math.floor(y) & 255;

        double xf = x - Math.floor(x);
        double yf = y - Math.floor(y);

        double u = fade(xf);
        double v = fade(yf);

        int aa = perm[xi] + yi;
        int ab = perm[xi] + yi + 1;
        int ba = perm[xi + 1] + yi;
        int bb = perm[xi + 1] + yi + 1;

        double x1 = lerp(
            grad(perm[aa], xf, yf),
            grad(perm[ba], xf - 1.0, yf),
            u
        );
        double x2 = lerp(
            grad(perm[ab], xf, yf - 1.0),
            grad(perm[bb], xf - 1.0, yf - 1.0),
            u
        );

        return lerp(x1, x2, v);
    }

    /**
     * 3D Perlin noise
     */
    public double noise3D(double x, double y, double z) {
        int xi = (int) Math.floor(x) & 255;
        int yi = (int) Math.floor(y) & 255;
        int zi = (int) Math.floor(z) & 255;

        double xf = x - Math.floor(x);
        double yf = y - Math.floor(y);
        double zf = z - Math.floor(z);

        double u = fade(xf);
        double v = fade(yf);
        double w = fade(zf);

        int aaa = perm[perm[perm[xi] + yi] + zi];
        int aba = perm[perm[perm[xi] + yi + 1] + zi];
        int aab = perm[perm[perm[xi] + yi] + zi + 1];
        int abb = perm[perm[perm[xi] + yi + 1] + zi + 1];
        int baa = perm[perm[perm[xi + 1] + yi] + zi];
        int bba = perm[perm[perm[xi + 1] + yi + 1] + zi];
        int bab = perm[perm[perm[xi + 1] + yi] + zi + 1];
        int bbb = perm[perm[perm[xi + 1] + yi + 1] + zi + 1];

        double x1 = lerp(grad(aaa, xf, yf, zf), grad(baa, xf - 1.0, yf, zf), u);
        double x2 = lerp(
            grad(aba, xf, yf - 1.0, zf),
            grad(bba, xf - 1.0, yf - 1.0, zf),
            u
        );
        double y1 = lerp(x1, x2, v);

        x1 = lerp(
            grad(aab, xf, yf, zf - 1.0),
            grad(bab, xf - 1.0, yf, zf - 1.0),
            u
        );
        x2 = lerp(
            grad(abb, xf, yf - 1.0, zf - 1.0),
            grad(bbb, xf - 1.0, yf - 1.0, zf - 1.0),
            u
        );
        double y2 = lerp(x1, x2, v);

        return lerp(y1, y2, w);
    }

    /**
     * Linear interpolation
     */
    private static double lerp(double a, double b, double t) {
        return a + t * (b - a);
    }

    /**
     * Fractal Brownian Motion - combines multiple octaves of noise
     * Creates more complex, natural-looking terrain by layering noise at different scales
     */
    public double fbm2D(
        double x,
        double y,
        int octaves,
        double persistence,
        double lacunarity
    ) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0.0;

        for (int i = 0; i < octaves; i++) {
            total += noise2D(x * frequency, y * frequency) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }

        return total / maxValue;
    }

    /**
     * Fractal Brownian Motion for 3D noise
     */
    public double fbm3D(
        double x,
        double y,
        double z,
        int octaves,
        double persistence,
        double lacunarity
    ) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0.0;

        for (int i = 0; i < octaves; i++) {
            total +=
                noise3D(x * frequency, y * frequency, z * frequency) *
                amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }

        return total / maxValue;
    }

    /**
     * Turbulence - creates sharp, dramatic features like mountain peaks
     * Uses absolute value of noise to create ridges
     */
    public double turbulence2D(
        double x,
        double y,
        int octaves,
        double persistence,
        double lacunarity
    ) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0.0;

        for (int i = 0; i < octaves; i++) {
            total +=
                Math.abs(noise2D(x * frequency, y * frequency)) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }

        return total / maxValue;
    }

    /**
     * Ridge noise - creates sharp mountain ridges
     * Amplifies peaks and valleys for dramatic terrain features
     */
    public double ridge2D(
        double x,
        double y,
        int octaves,
        double persistence,
        double lacunarity,
        double offset
    ) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0.0;

        for (int i = 0; i < octaves; i++) {
            double n = noise2D(x * frequency, y * frequency);
            // Create ridge by flipping negative values and reducing
            double ridgeValue = offset - Math.abs(n);
            ridgeValue = ridgeValue * ridgeValue;
            total += ridgeValue * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }

        return total / maxValue;
    }

    /**
     * Billow noise - creates puffy, cloud-like features
     * Similar to turbulence but produces different visual characteristics
     */
    public double billow2D(
        double x,
        double y,
        int octaves,
        double persistence,
        double lacunarity
    ) {
        double total = 0.0;
        double amplitude = 1.0;
        double frequency = 1.0;
        double maxValue = 0.0;

        for (int i = 0; i < octaves; i++) {
            double n = noise2D(x * frequency, y * frequency);
            // Billow: map from [-1,1] to [0,1] by taking absolute value and remapping
            double billowValue = 1.0 - (Math.abs(n) * 2.0 - 1.0);
            total += billowValue * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }

        return total / maxValue;
    }
}
