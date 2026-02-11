package com.blocky.cubes.render;

/**
 * Configuration for advanced ambient occlusion rendering.
 * Tune these values to achieve the desired visual quality.
 */
public class AmbientOcclusionConfig {
    
    // ==================== AO STRENGTH ====================
    /** Maximum darkness multiplier (0.4 = 40% darkening in corners) */
    public static final float MAX_DARKNESS = 0.4f;
    
    /** Minimum brightness to prevent pure black (0.6 = 60% minimum) */
    public static final float MIN_BRIGHTNESS = 0.6f;
    
    // ==================== SAMPLING ====================
    /** Weight for far samples in AO calculation (0.0-1.0) */
    public static final float FAR_SAMPLE_WEIGHT = 0.4f;
    
    /** Occlusion threshold for edge detection */
    public static final float OCCLUSION_THRESHOLD = 5.0f;
    
    /** Special case bonus when both immediate neighbors are solid */
    public static final float CORNER_BONUS = 1.0f;
    
    /** Bonus for corner solid block */
    public static final float CORNER_BLOCK_BONUS = 0.5f;
    
    // ==================== FALLOFF CURVE ====================
    /** Use smooth step curve for better transitions (0.0 = linear, 1.0 = cubic) */
    public static final float SMOOTHSTEP_STRENGTH = 1.0f;
    
    // ==================== GLOBAL LIGHT INTERACTION ====================
    /** How much global light affects AO shadows (0.0 = ignore, 1.0 = full effect) */
    public static final float GLOBAL_LIGHT_AO_INFLUENCE = 0.3f;
    
    /** Global light overall influence on brightness */
    public static final float GLOBAL_LIGHT_INFLUENCE = 0.8f;
    
    // ==================== POSITION-BASED VARIATION ====================
    /** Enable position-based AO variation for extra detail */
    public static final boolean USE_POSITION_VARIATION = true;
    
    /** Strength of position-based variation (0.0 = off, 0.3 = strong) */
    public static final float POSITION_VARIATION_STRENGTH = 0.1f;
    
    // ==================== EDGE ENHANCEMENT ====================
    /** Enable edge enhancement for better contrast */
    public static final boolean USE_EDGE_ENHANCEMENT = true;
    
    /** Edge enhancement strength (0.0-1.0) */
    public static final float EDGE_ENHANCEMENT_STRENGTH = 0.15f;
    
    /**
     * Tune AO strength globally
     */
    public static float getTunedDarkness() {
        return MAX_DARKNESS;
    }
    
    /**
     * Tune minimum brightness globally
     */
    public static float getTunedMinBrightness() {
        return MIN_BRIGHTNESS;
    }
    
    /**
     * Tune far sample weight
     */
    public static float getTunedFarSampleWeight() {
        return FAR_SAMPLE_WEIGHT;
    }
    
    /**
     * Tune for performance vs quality
     * LOW: Better performance, less detail
     * MEDIUM: Balanced
     * HIGH: Better quality, more processing
     */
    public enum QualityPreset {
        LOW {
            @Override
            public float getFarSampleWeight() { return 0.2f; }
            @Override
            public float getPositionVariation() { return 0.0f; }
            @Override
            public boolean useEdgeEnhancement() { return false; }
        },
        MEDIUM {
            @Override
            public float getFarSampleWeight() { return 0.4f; }
            @Override
            public float getPositionVariation() { return 0.1f; }
            @Override
            public boolean useEdgeEnhancement() { return true; }
        },
        HIGH {
            @Override
            public float getFarSampleWeight() { return 0.6f; }
            @Override
            public float getPositionVariation() { return 0.15f; }
            @Override
            public boolean useEdgeEnhancement() { return true; }
        };
        
        public abstract float getFarSampleWeight();
        public abstract float getPositionVariation();
        public abstract boolean useEdgeEnhancement();
    }
    
    private static QualityPreset currentPreset = QualityPreset.MEDIUM;
    
    public static void setQualityPreset(QualityPreset preset) {
        currentPreset = preset;
    }
    
    public static QualityPreset getQualityPreset() {
        return currentPreset;
    }
    
    /**
     * Get effective far sample weight based on quality preset
     */
    public static float getEffectiveFarSampleWeight() {
        return currentPreset.getFarSampleWeight();
    }
    
    /**
     * Get effective position variation strength based on quality preset
     */
    public static float getEffectivePositionVariation() {
        return currentPreset.getPositionVariation();
    }
    
    /**
     * Check if edge enhancement should be used
     */
    public static boolean shouldUseEdgeEnhancement() {
        return currentPreset.useEdgeEnhancement();
    }
}
