package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Align;

/**
 * Main Menu screen displayed when the game starts.
 * Supports a Minecraft-style scrolling 16×16 dirt background when assets/dirt.png is present.
 */
public class MainMenu {

    public interface MenuListener {
        void onLoadWorld();
        void onJoinFriends();
        void onSettings(float fov); // Simple settings for now
        void onExit();
    }

    /** Scroll downward only (no horizontal movement). */
    private static final float SCROLL_SPEED_Y = 0.3f;
    private static final float OVERLAY_ALPHA = 0.5f;
    /** On-screen size of each tile in pixels (64 = bigger, less dizzy). Source texture is still 16×16. */
    private static final float TILE_DISPLAY_SIZE_PX = 64f;
    private static final float SOURCE_TILE_SIZE_PX = 16f;

    private MenuListener listener;
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final BitmapFont titleFont; // Larger font for title
    private final GlyphLayout layout;

    /** 16×16 dirt texture with repeat wrap; null if dirt.png not found (solid BG used). */
    private Texture dirtTexture;
    private float scrollY;

    // UI State
    private boolean isVisible = true;
    private boolean showSettings = false;
    private float currentFov = 90f;

    // Colors
    private static final Color BG_COLOR = new Color(0.1f, 0.1f, 0.15f, 1f);
    private static final Color BUTTON_COLOR = new Color(0.2f, 0.4f, 0.6f, 1f);
    private static final Color BUTTON_HOVER_COLOR = new Color(0.3f, 0.5f, 0.7f, 1f);
    private static final Color TEXT_COLOR = new Color(0.9f, 0.9f, 0.95f, 1f);

    public MainMenu(BitmapFont font) {
        this.font = font;
        this.shapeRenderer = new ShapeRenderer();
        this.layout = new GlyphLayout();
        loadDirtTexture();
        // Create independent font for title to avoid texture sharing issues
        this.titleFont = new BitmapFont(); // Create fresh font instance
        this.titleFont.getRegion().getTexture().setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        this.titleFont.getData().setScale(4.0f); // Moderate integer scale for clarity
    }

    private void loadDirtTexture() {
        if (Gdx.files.internal("dirt.png").exists()) {
            try {
                dirtTexture = new Texture(Gdx.files.internal("dirt.png"));
                dirtTexture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
                dirtTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
                return;
            } catch (Exception e) {
                Gdx.app.error("MainMenu", "Failed to load dirt.png: " + e.getMessage());
            }
        }
        // Fallback: 16×16 brown tile so scrolling background still works without dirt.png
        Pixmap pixmap = new Pixmap((int) SOURCE_TILE_SIZE_PX, (int) SOURCE_TILE_SIZE_PX, Pixmap.Format.RGBA8888);
        pixmap.setColor(new Color(0.45f, 0.32f, 0.22f, 1f));
        pixmap.fill();
        pixmap.setColor(new Color(0.38f, 0.28f, 0.18f, 1f));
        for (int i = 0; i < 16; i += 4) {
            for (int j = 0; j < 16; j += 4) {
                if ((i + j) % 8 == 0) pixmap.fillRectangle(i, j, 2, 2);
            }
        }
        dirtTexture = new Texture(pixmap);
        pixmap.dispose();
        dirtTexture.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat);
        dirtTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
    }

    /** Call when shutting down to free the dirt texture (e.g. from Main.dispose()). */
    public void dispose() {
        if (dirtTexture != null) {
            dirtTexture.dispose();
            dirtTexture = null;
        }
    }

    public void setListener(MenuListener listener) {
        this.listener = listener;
    }
    
    public boolean isVisible() {
        return isVisible;
    }
    
    public void setVisible(boolean visible) {
        this.isVisible = visible;
        Gdx.input.setCursorCatched(!visible);
    }

    public void render(SpriteBatch batch, boolean allowInput) {
        if (!isVisible) return;

        float screenW = Gdx.graphics.getWidth();
        float screenH = Gdx.graphics.getHeight();
        float mx = Gdx.input.getX();
        float my = screenH - Gdx.input.getY(); // Flip Y for render coords

        // Animate scrolling dirt: downward only (Minecraft-style, less dizzy)
        float delta = Gdx.graphics.getDeltaTime();
        scrollY += delta * SCROLL_SPEED_Y;

        // 1. Draw background: scrolling dirt (if available) then overlay
        if (dirtTexture != null) {
            // Scale UVs so each tile appears TILE_DISPLAY_SIZE_PX (64px) on screen
            float tilesW = screenW / TILE_DISPLAY_SIZE_PX;
            float tilesH = screenH / TILE_DISPLAY_SIZE_PX;
            // Flip V so tiles are right-side up (LibGDX texture has V=0 at top)
            batch.draw(dirtTexture, 0, 0, screenW, screenH, 0f, scrollY + tilesH, tilesW, scrollY);
        }

        batch.end(); // End batch to use ShapeRenderer

        // CRITICAL: Disable depth test to prevent text from being clipped by 3D depth buffer
        Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
        Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA, com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA);

        shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        // Dark overlay (Minecraft-style: so text and buttons pop) or solid BG if no dirt
        if (dirtTexture != null) {
            shapeRenderer.setColor(0f, 0f, 0f, OVERLAY_ALPHA);
            shapeRenderer.rect(0, 0, screenW, screenH);
        } else {
            shapeRenderer.setColor(BG_COLOR);
            shapeRenderer.rect(0, 0, screenW, screenH);
        }

        if (showSettings) {
             renderSettings(screenW, screenH, mx, my, allowInput);
        } else {
             renderMainButtons(screenW, screenH, mx, my, allowInput);
        }

        shapeRenderer.end();
        batch.begin(); // Resume batch for text
        
        if (showSettings) {
             renderSettingsText(batch, screenW, screenH);
        } else {
             renderMainText(batch, screenW, screenH);
        }

        // Version Text
        font.getData().setScale(1.0f);
        font.setColor(new Color(0.5f, 0.5f, 0.5f, 1f));
        font.draw(batch, "v0.3.0", 10, 20);

        // Reset shared font state to prevent leaking into other menus
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
    }
    
    // Maintain old overload for compatibility if needed, but we'll update Main.java
    public void render(SpriteBatch batch) {
        render(batch, true);
    }

    private void renderMainButtons(float w, float h, float mx, float my, boolean allowInput) {
        float buttonW = 220;
        float buttonH = 60;
        float spacing = 20;
        float startY = h / 2; // Center vertically roughly
        float x = (w - buttonW) / 2;

        // Load World Button
        float loadY = startY;
        drawButton(x, loadY, buttonW, buttonH, mx, my, allowInput, () -> {
            if (listener != null) listener.onLoadWorld();
        });

        // Join Friends Button
        float joinY = startY - (buttonH + spacing);
        drawButton(x, joinY, buttonW, buttonH, mx, my, allowInput, () -> {
             if (listener != null) listener.onJoinFriends();
        });

        // Settings Button
        float setY = joinY - (buttonH + spacing);
        drawButton(x, setY, buttonW, buttonH, mx, my, allowInput, () -> {
            showSettings = true;
        });
        
        // Exit Button
        float exitY = setY - (buttonH + spacing);
        drawButton(x, exitY, buttonW, buttonH, mx, my, allowInput, () -> {
            Gdx.app.exit();
        });
    }
    
    private void renderMainText(SpriteBatch batch, float w, float h) {
        float buttonW = 220;
        float buttonH = 60;
        float spacing = 20;
        float startY = h / 2;
        float centerX = w / 2;

        // Title
        // Use moderate integer scaling for crisp text rendering
        titleFont.getData().setScale(4.0f); 
        titleFont.setColor(Color.WHITE);
        layout.setText(titleFont, "BlockyCubes");
        
        // Draw shadow/bold outline
        titleFont.setColor(Color.BLACK);
        titleFont.draw(batch, "BlockyCubes", centerX - layout.width / 2 + 6, h - 100 - 6);
        
        // Draw main title
        titleFont.setColor(Color.WHITE);
        titleFont.draw(batch, "BlockyCubes", centerX - layout.width / 2, h - 100);

        // Button Texts
        font.getData().setScale(1.2f);
        font.setColor(TEXT_COLOR);
        
        drawCenteredText(batch, font, "Load World", centerX, startY + buttonH / 2 + 5);
        drawCenteredText(batch, font, "Join Friends", centerX, startY - (buttonH + spacing) + buttonH / 2 + 5);
        drawCenteredText(batch, font, "Settings", centerX, startY - (buttonH + spacing) * 2 + buttonH / 2 + 5);
        drawCenteredText(batch, font, "Exit", centerX, startY - (buttonH + spacing) * 3 + buttonH / 2 + 5);
    }
    
    private void renderSettings(float w, float h, float mx, float my, boolean allowInput) {
        float panelW = 400;
        float panelH = 300;
        float x = (w - panelW) / 2;
        float y = (h - panelH) / 2;
        
        // Panel BG
        shapeRenderer.setColor(new Color(0.15f, 0.15f, 0.2f, 1f));
        shapeRenderer.rect(x, y, panelW, panelH);
        
        // Back Button
        float buttonW = 100;
        float buttonH = 40;
        float backX = x + panelW / 2 - buttonW / 2;
        float backY = y + 20;
        
        drawButton(backX, backY, buttonW, buttonH, mx, my, allowInput, () -> {
            showSettings = false;
            // Apply settings
            if (listener != null) listener.onSettings(currentFov);
        });
        
        // FOV Slider Rail
        float sliderW = 300;
        float sliderH = 10;
        float sliderX = x + (panelW - sliderW) / 2;
        float sliderY = y + 150;
        
        shapeRenderer.setColor(Color.DARK_GRAY);
        shapeRenderer.rect(sliderX, sliderY, sliderW, sliderH);
        
        // FOV Slider Knob
        float knobSize = 20;
        // Map 70-110 FOV to 0-1
        float t = (currentFov - 70) / (110 - 70); 
        float knobX = sliderX + t * sliderW - knobSize / 2;
        float knobY = sliderY - knobSize / 2 + sliderH / 2;
        
        shapeRenderer.setColor(BUTTON_COLOR);
        shapeRenderer.rect(knobX, knobY, knobSize, knobSize);
        
        // Input handling for slider
        if (allowInput && Gdx.input.isButtonPressed(Input.Buttons.LEFT)) {
            if (mx >= sliderX && mx <= sliderX + sliderW && my >= sliderY - 20 && my <= sliderY + 30) {
                 float newT = (mx - sliderX) / sliderW;
                 newT = Math.max(0, Math.min(1, newT));
                 currentFov = 70 + newT * (110 - 70);
            }
        }
    }
    
    private void renderSettingsText(SpriteBatch batch, float w, float h) {
        float centerX = w / 2;
        float panelY = (h - 300) / 2;
        
        font.getData().setScale(1.5f);
        font.setColor(Color.WHITE);
        drawCenteredText(batch, font, "SETTINGS", centerX, panelY + 260);
        
        font.getData().setScale(1.2f);
        drawCenteredText(batch, font, "FOV: " + (int)currentFov, centerX, panelY + 180);
        
        drawCenteredText(batch, font, "Back", centerX, panelY + 45);
    }

    private void drawButton(float x, float y, float w, float h, float mx, float my, boolean allowInput, Runnable action) {
        boolean hover = mx >= x && mx <= x + w && my >= y && my <= y + h;
        // Only highlight if input is allowed or if we want visual feedback regardless (usually only if allowed)
        // Let's only hover if allowInput is true to avoid confusion
        if (!allowInput) hover = false;
        
        shapeRenderer.setColor(hover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(x, y, w, h);
        
        if (hover && allowInput && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
             action.run();
        }
    }
    
    private void drawCenteredText(SpriteBatch batch, BitmapFont font, String text, float x, float y) {
        layout.setText(font, text);
        font.draw(batch, text, x - layout.width / 2, y);
    }
}
