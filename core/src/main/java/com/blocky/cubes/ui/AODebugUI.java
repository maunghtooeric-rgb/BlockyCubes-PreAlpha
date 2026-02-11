package com.blocky.cubes.ui;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.blocky.cubes.render.AmbientOcclusionConfig;

/**
 * UI overlay for adjusting ambient occlusion settings in real-time.
 */
public class AODebugUI {
    private BitmapFont font;
    private boolean visible = false;
    private AmbientOcclusionConfig.QualityPreset currentPreset = AmbientOcclusionConfig.QualityPreset.MEDIUM;
    
    public AODebugUI(BitmapFont font) {
        this.font = font;
    }
    
    /**
     * Toggle visibility of AO debug UI (Press 'L' in-game).
     */
    public void toggleVisibility() {
        visible = !visible;
    }
    
    /**
     * Cycle through quality presets (Press 'K' in-game).
     */
    public void cycleQualityPreset() {
        if (currentPreset == AmbientOcclusionConfig.QualityPreset.LOW) {
            currentPreset = AmbientOcclusionConfig.QualityPreset.MEDIUM;
        } else if (currentPreset == AmbientOcclusionConfig.QualityPreset.MEDIUM) {
            currentPreset = AmbientOcclusionConfig.QualityPreset.HIGH;
        } else {
            currentPreset = AmbientOcclusionConfig.QualityPreset.LOW;
        }
        AmbientOcclusionConfig.setQualityPreset(currentPreset);
    }
    
    /**
     * Render the debug UI.
     */
    public void render(SpriteBatch batch) {
        if (!visible) return;
        
        batch.begin();
        
        float y = 250;
        float x = 20;
        
        // Title
        font.setColor(1f, 1f, 0f, 1f);  // Yellow
        font.draw(batch, "=== AMBIENT OCCLUSION DEBUG ===", x, y);
        
        y -= 30;
        
        // Quality Preset
        font.setColor(1f, 1f, 1f, 1f);  // White
        font.draw(batch, "Quality Preset (Press K): " + currentPreset.name(), x, y);
        
        y -= 30;
        
        // Current Settings
        font.setColor(0.8f, 0.8f, 0.8f, 1f);  // Light Gray
        font.draw(batch, "Max Darkness: " + String.format("%.2f", AmbientOcclusionConfig.getTunedDarkness()), x, y);
        y -= 20;
        font.draw(batch, "Min Brightness: " + String.format("%.2f", AmbientOcclusionConfig.getTunedMinBrightness()), x, y);
        y -= 20;
        font.draw(batch, "Far Sample Weight: " + String.format("%.2f", AmbientOcclusionConfig.getEffectiveFarSampleWeight()), x, y);
        y -= 20;
        font.draw(batch, "Position Variation: " + String.format("%.2f", AmbientOcclusionConfig.getEffectivePositionVariation()), x, y);
        y -= 20;
        font.draw(batch, "Edge Enhancement: " + (AmbientOcclusionConfig.shouldUseEdgeEnhancement() ? "ON" : "OFF"), x, y);
        
        y -= 30;
        
        // Controls
        font.setColor(0.5f, 1f, 0.5f, 1f);  // Light Green
        font.draw(batch, "Press K - Cycle Quality Presets", x, y);
        y -= 20;
        font.draw(batch, "Press L - Toggle This UI", x, y);
        
        batch.end();
    }
    
    /**
     * Check if debug UI is visible.
     */
    public boolean isVisible() {
        return visible;
    }
    
    /**
     * Get current quality preset.
     */
    public AmbientOcclusionConfig.QualityPreset getQualityPreset() {
        return currentPreset;
    }
}
