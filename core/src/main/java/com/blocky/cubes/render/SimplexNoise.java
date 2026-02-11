package com.blocky.cubes.render;

/**
 * Simplex Noise implementation for cloud generation.
 * Optimized for 2D noise generation with good performance.
 */
public class SimplexNoise {
    // Gradient vectors for 2D
    private static final int[][] GRADIENTS = {
        {1, 1}, {-1, 1}, {1, -1}, {-1, -1},
        {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };
    
    // Permutation table
    private final int[] perm = new int[512];
    
    /**
     * Initialize SimplexNoise with a random seed.
     */
    public SimplexNoise() {
        this(System.currentTimeMillis());
    }
    
    /**
     * Initialize SimplexNoise with a specific seed.
     */
    public SimplexNoise(long seed) {
        // Initialize permutation table with seed
        java.util.Random random = new java.util.Random(seed);
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            p[i] = i;
        }
        
        // Shuffle
        for (int i = 255; i > 0; i--) {
            int j = random.nextInt(i + 1);
            int temp = p[i];
            p[i] = p[j];
            p[j] = temp;
        }
        
        // Duplicate for overflow
        for (int i = 0; i < 512; i++) {
            perm[i] = p[i & 255];
        }
    }
    
    /**
     * Generate 2D simplex noise value.
     * @param x X coordinate
     * @param y Y coordinate
     * @return Noise value between -1.0 and 1.0
     */
    public float noise2D(float x, float y) {
        // Skewing factors for 2D
        final float F2 = 0.5f * (float)(Math.sqrt(3.0) - 1.0);
        final float G2 = (3.0f - (float)Math.sqrt(3.0)) / 6.0f;
        
        // Skew the input space to determine which simplex cell we're in
        float s = (x + y) * F2;
        int i = fastFloor(x + s);
        int j = fastFloor(y + s);
        
        float t = (i + j) * G2;
        float X0 = i - t;
        float Y0 = j - t;
        float x0 = x - X0;
        float y0 = y - Y0;
        
        // Determine which simplex we are in
        int i1, j1;
        if (x0 > y0) {
            i1 = 1; j1 = 0;
        } else {
            i1 = 0; j1 = 1;
        }
        
        // Offsets for remaining corners
        float x1 = x0 - i1 + G2;
        float y1 = y0 - j1 + G2;
        float x2 = x0 - 1.0f + 2.0f * G2;
        float y2 = y0 - 1.0f + 2.0f * G2;
        
        // Hash the simplex corners
        int ii = i & 255;
        int jj = j & 255;
        int gi0 = perm[ii + perm[jj]] % 8;
        int gi1 = perm[ii + i1 + perm[jj + j1]] % 8;
        int gi2 = perm[ii + 1 + perm[jj + 1]] % 8;
        
        // Calculate contributions from the three corners
        float n0 = calculateContribution(x0, y0, gi0);
        float n1 = calculateContribution(x1, y1, gi1);
        float n2 = calculateContribution(x2, y2, gi2);
        
        // Scale to [-1, 1] range
        return 70.0f * (n0 + n1 + n2);
    }
    
    /**
     * Generate fractal noise with multiple octaves.
     * @param x X coordinate
     * @param y Y coordinate
     * @param octaves Number of octaves
     * @param persistence Amplitude multiplier per octave
     * @param scale Frequency multiplier per octave
     * @return Fractal noise value
     */
    public float fractalNoise2D(float x, float y, int octaves, float persistence, float scale) {
        float total = 0.0f;
        float frequency = scale;
        float amplitude = 1.0f;
        float maxValue = 0.0f;
        
        for (int i = 0; i < octaves; i++) {
            total += noise2D(x * frequency, y * frequency) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= scale;
        }
        
        return total / maxValue;
    }
    
    /**
     * Fast floor implementation.
     */
    private int fastFloor(float x) {
        return x >= 0 ? (int)x : (int)x - 1;
    }
    
    /**
     * Calculate contribution from a single corner.
     */
    private float calculateContribution(float x, float y, int gradientIndex) {
        // Distance from corner
        float t = 0.5f - x * x - y * y;
        if (t < 0) {
            return 0.0f;
        }
        
        t *= t;
        t *= t;
        
        // Dot product with gradient
        int[] grad = GRADIENTS[gradientIndex];
        return t * (grad[0] * x + grad[1] * y);
    }
}
