package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * Splash screen displayed before the main menu.
 * Shows "Powered by Evergreen Engineworks" with a professional appearance.
 */
public class SplashScreen {

    public interface SplashListener {
        void onSplashComplete();
    }

    private SplashListener listener;
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final BitmapFont titleFont;
    private final GlyphLayout layout;
    private final com.badlogic.gdx.graphics.Texture logoTexture;

    // Splash state
    private boolean isVisible = true;
    private float displayTimer = 0f;
    private static final float SPLASH_DURATION = 5.0f; // 3 seconds display
    private float fadeAlpha = 0f;
    private boolean fadingIn = true;
    private boolean fadingOut = false;

    // Colors
    private static final Color BG_COLOR = new Color(0.05f, 0.05f, 0.1f, 1f);
    private static final Color TEXT_COLOR = new Color(0.8f, 0.9f, 1.0f, 1f);
    private static final Color ACCENT_COLOR = new Color(0.2f, 0.6f, 0.8f, 1f);

    public SplashScreen(BitmapFont font) {
        this.font = font;
        this.shapeRenderer = new ShapeRenderer();
        this.layout = new GlyphLayout();
        
        com.badlogic.gdx.graphics.Texture tex = null;
        try {
            tex = new com.badlogic.gdx.graphics.Texture(Gdx.files.internal("logo.png"));
            // Enable linear filtering for smooth scaling
            tex.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        } catch (Exception e) {
            Gdx.app.error("SplashScreen", "Failed to load logo.png: " + e.getMessage());
        }
        this.logoTexture = tex;
        
        // Create a completely independent font for splash text to avoid texture sharing issues
        this.titleFont = new BitmapFont(); // Create fresh font instance
        // Use linear filtering for smooth rendering at large sizes
        this.titleFont.getRegion().getTexture().setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        // Use integer scaling for crisp rendering
        this.titleFont.getData().setScale(4.0f); // Moderate integer scale
    }

    public void setListener(SplashListener listener) {
        this.listener = listener;
    }

    public boolean isVisible() {
        return isVisible;
    }

    public void setVisible(boolean visible) {
        this.isVisible = visible;
        if (visible) {
            displayTimer = 0f;
            fadeAlpha = 0f;
            fadingIn = true;
            fadingOut = false;
        }
    }

    public void update(float delta) {
        if (!isVisible) return;

        displayTimer += delta;

        // Handle fade in
        if (fadingIn) {
            fadeAlpha += delta * 2.0f; // 0.5 second fade in
            if (fadeAlpha >= 1.0f) {
                fadeAlpha = 1.0f;
                fadingIn = false;
            }
        }

        // Check if splash duration is complete
        if (displayTimer >= SPLASH_DURATION && !fadingOut) {
            fadingOut = true;
            fadingIn = false;
        }

        // Handle fade out
        if (fadingOut) {
            fadeAlpha -= delta * 1.5f; // ~0.67 second fade out
            if (fadeAlpha <= 0f) {
                fadeAlpha = 0f;
                isVisible = false;
                if (listener != null) {
                    listener.onSplashComplete();
                }
            }
        }
    }

    public void render(SpriteBatch batch) {
        if (!isVisible) return;

        float screenW = Gdx.graphics.getWidth();
        float screenH = Gdx.graphics.getHeight();
        float centerX = screenW / 2;
        float centerY = screenH / 2;

        // Draw background only - no accent elements
        batch.end();
        Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
        shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        
        shapeRenderer.setColor(BG_COLOR.r, BG_COLOR.g, BG_COLOR.b, fadeAlpha);
        shapeRenderer.rect(0, 0, screenW, screenH);
        
        shapeRenderer.end();
        batch.begin();

        // Set text alpha
        Color textColor = new Color(TEXT_COLOR.r, TEXT_COLOR.g, TEXT_COLOR.b, fadeAlpha);
        Color accentTextColor = new Color(ACCENT_COLOR.r, ACCENT_COLOR.g, ACCENT_COLOR.b, fadeAlpha);

        // Draw logo
        if (logoTexture != null) {
            float logoSize = 300f; // Scale down slightly to fit well, user said 500x500 image but we might want to display it properly
            // Actually user asked for the image to BE 500x500 transparent.
            // Let's render it at a reasonable size (e.g. 256x256 or 300x300) so it doesn't overwhelm the screen
            // If the user wants it mapped 1:1, we can use 500. Let's start with 350.
            float displaySize = 350f;
            float logoX = centerX - displaySize / 2f;
            float logoY = centerY + 20f; // Position above center
            
            batch.setColor(1f, 1f, 1f, fadeAlpha);
            batch.draw(logoTexture, logoX, logoY, displaySize, displaySize);
            
            // Adjust text positions to be below logo
            float textCenterY = logoY - 40f;
            
            // Draw "Powered by"
            titleFont.getData().setScale(2.5f);
            titleFont.setColor(accentTextColor);
            layout.setText(titleFont, "Powered by");
            titleFont.draw(batch, "Powered by", centerX - layout.width / 2, textCenterY);
            
            // Draw "Evergreen Engineworks" below that
            titleFont.getData().setScale(4.0f);
            titleFont.setColor(textColor);
            layout.setText(titleFont, "Evergreen Engineworks");
            float engineY = textCenterY - 60f;
            
            // Shadow
            titleFont.setColor(new Color(0, 0, 0, fadeAlpha * 0.5f));
            titleFont.draw(batch, "Evergreen Engineworks", centerX - layout.width / 2 + 3, engineY - 3);
            
            // Main text
            titleFont.setColor(textColor);
            titleFont.draw(batch, "Evergreen Engineworks", centerX - layout.width / 2, engineY);
        } else {
            // Fallback if logo fails
            // Draw main title
            titleFont.getData().setScale(3.0f); // Smaller integer scale for clarity
            titleFont.setColor(accentTextColor);
            layout.setText(titleFont, "Powered by");
            float titleY = centerY + 50;
            titleFont.draw(batch, "Powered by", centerX - layout.width / 2, titleY);

            // Draw "Evergreen Engineworks" with emphasis
            titleFont.getData().setScale(5.0f); // Moderate integer scale for main text
            titleFont.setColor(textColor);
            layout.setText(titleFont, "Evergreen Engineworks");
            float engineY = centerY - 10;
            
            // Draw shadow/bold outline for emphasis
            titleFont.setColor(new Color(0, 0, 0, fadeAlpha * 0.5f));
            titleFont.draw(batch, "Evergreen Engineworks", centerX - layout.width / 2 + 4, engineY - 4);
            
            // Draw main text
            titleFont.setColor(textColor);
            titleFont.draw(batch, "Evergreen Engineworks", centerX - layout.width / 2, engineY);
        }

        // Draw loading indicator at bottom
        if (!fadingOut) {
            font.getData().setScale(1.2f);
            font.setColor(new Color(TEXT_COLOR.r, TEXT_COLOR.g, TEXT_COLOR.b, fadeAlpha * 0.7f));
            
            // Pulsing effect for loading dots
            float pulse = (float) Math.sin(displayTimer * 3) * 0.5f + 0.5f;
            String dots = "";
            int dotCount = ((int)(displayTimer * 2) % 4);
            for (int i = 0; i < dotCount; i++) {
                dots += ".";
            }
            
            layout.setText(font, "Loading" + dots);
            font.draw(batch, "Loading" + dots, centerX - layout.width / 2, screenH * 0.2f);
        }

        // CRITICAL: Reset shared font and batch state to prevent leaking 0-alpha into menus
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
        batch.setColor(Color.WHITE);
    }

    public void dispose() {
        if (shapeRenderer != null) shapeRenderer.dispose();
        if (titleFont != null) titleFont.dispose();
        if (logoTexture != null) logoTexture.dispose();
    }
}
