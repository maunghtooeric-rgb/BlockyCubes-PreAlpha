package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;

/**
 * Pause menu shown when ESC is pressed during gameplay.
 * Allows player to continue, save, or save and exit.
 */
public class PauseMenu {
    
    public interface PauseMenuListener {
        void onContinue();
        void onSave();
        void onSaveAndExit();
    }
    
    private boolean isOpen = false;
    private PauseMenuListener listener;
    
    // UI rendering
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final GlyphLayout layout;
    
    // Colors
    private static final Color BACKGROUND_COLOR = new Color(0f, 0f, 0f, 0.5f); // 50% transparent black
    private static final Color PANEL_COLOR = new Color(0.15f, 0.15f, 0.2f, 0.95f);
    private static final Color BUTTON_COLOR = new Color(0.2f, 0.4f, 0.6f, 1f);
    private static final Color BUTTON_HOVER_COLOR = new Color(0.3f, 0.5f, 0.7f, 1f);
    private static final Color BUTTON_ACTIVE_COLOR = new Color(0.4f, 0.6f, 0.8f, 1f);
    private static final Color TEXT_COLOR = new Color(0.9f, 0.9f, 0.95f, 1f);
    private static final Color TITLE_COLOR = new Color(1f, 1f, 1f, 1f);
    
    // Button definitions
    private static class Button {
        Rectangle bounds;
        String text;
        boolean hovered;
        Runnable action;
        
        Button(float x, float y, float width, float height, String text, Runnable action) {
            this.bounds = new Rectangle(x, y, width, height);
            this.text = text;
            this.action = action;
            this.hovered = false;
        }
    }
    
    private Button[] buttons;
    private int hoveredButtonIndex = -1;
    
    public PauseMenu(BitmapFont font) {
        this.font = font;
        this.shapeRenderer = new ShapeRenderer();
        this.layout = new GlyphLayout();
        // Make button text a bit larger for readability
        this.font.getData().setScale(1.2f);
        initializeButtons();
    }
    
    private void initializeButtons() {
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        
        // Button dimensions
        float buttonWidth = 200f;
        float buttonHeight = 50f;
        float spacing = 20f;
        float totalHeight = (buttonHeight * 3) + (spacing * 2);
        
        // Center horizontally and vertically
        float buttonX = (screenWidth - buttonWidth) / 2f;
        float startY = (screenHeight + totalHeight) / 2f; // Start from middle, go down
        
        // Create buttons (top to bottom)
        buttons = new Button[3];
        buttons[0] = new Button(buttonX, startY - buttonHeight, buttonWidth, buttonHeight, "Continue", 
                () -> onContinue());
        buttons[1] = new Button(buttonX, startY - (buttonHeight * 2 + spacing), buttonWidth, buttonHeight, "Save", 
                () -> onSave());
        buttons[2] = new Button(buttonX, startY - (buttonHeight * 3 + spacing * 2), buttonWidth, buttonHeight, "Save and Exit", 
                () -> onSaveAndExit());
    }
    
    public void setListener(PauseMenuListener listener) {
        this.listener = listener;
    }
    
    public boolean isOpen() {
        return isOpen;
    }
    
    public void open() {
        this.isOpen = true;
        hoveredButtonIndex = -1;
    }
    
    public void close() {
        this.isOpen = false;
    }
    
    public void handleInput() {
        if (!isOpen) return;
        
        // ESC to close/continue
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            onContinue();
            return;
        }
        
        // Mouse input
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY(); // Flip Y (LibGDX inverts)
        
        // Update hover state
        hoveredButtonIndex = -1;
        for (int i = 0; i < buttons.length; i++) {
            if (buttons[i].bounds.contains(mouseX, mouseY)) {
                hoveredButtonIndex = i;
                
                // Click detection
                if (Gdx.input.isButtonJustPressed(com.badlogic.gdx.Input.Buttons.LEFT)) {
                    buttons[i].action.run();
                }
                break;
            }
        }
    }
    
    public void render(SpriteBatch batch) {
        if (!isOpen) return;
        
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        // End batch for shape renderer and set up 2D rendering state
        batch.end();
        
        // CRITICAL: Disable depth test to prevent text from being clipped by 3D depth buffer
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
        // Draw background, panel and buttons using ShapeRenderer while batch is ended
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        // 50% transparent full-screen background
        shapeRenderer.setColor(BACKGROUND_COLOR);
        shapeRenderer.rect(0, 0, screenWidth, screenHeight);

        // Panel background
        float panelWidth = 350f;
        float panelHeight = 280f;
        float panelX = (screenWidth - panelWidth) / 2f;
        float panelY = (screenHeight - panelHeight) / 2f;
        shapeRenderer.setColor(PANEL_COLOR);
        shapeRenderer.rect(panelX, panelY, panelWidth, panelHeight);

        // Buttons
        for (int i = 0; i < buttons.length; i++) {
            Button btn = buttons[i];
            if (i == hoveredButtonIndex) {
                shapeRenderer.setColor(BUTTON_HOVER_COLOR);
            } else {
                shapeRenderer.setColor(BUTTON_COLOR);
            }
            shapeRenderer.rect(btn.bounds.x, btn.bounds.y, btn.bounds.width, btn.bounds.height);
        }
        shapeRenderer.end();

        // Panel border
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        shapeRenderer.setColor(BUTTON_COLOR);
        shapeRenderer.rect(panelX, panelY, panelWidth, panelHeight);
        shapeRenderer.end();

        // Resume batch to draw text
        batch.begin();

        // Draw title
        layout.setText(font, "PAUSED");
        float titleX = screenWidth / 2f - layout.width / 2f;
        float titleY = panelY + panelHeight - 30f;
        font.setColor(TITLE_COLOR);
        font.draw(batch, layout, titleX, titleY);

        // Draw buttons text
        for (int i = 0; i < buttons.length; i++) {
            Button btn = buttons[i];
            layout.setText(font, btn.text);
            float textX = btn.bounds.x + (btn.bounds.width - layout.width) / 2f;
            float textY = btn.bounds.y + (btn.bounds.height + layout.height) / 2f;
            font.setColor(TEXT_COLOR);
            font.draw(batch, layout, textX, textY);
        }

        // Reset shared font state to prevent leaking into other menus
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);

        // Blending remains enabled for SpriteBatch text rendering
    }
    
    private void onContinue() {
        close();
        if (listener != null) {
            listener.onContinue();
        }
    }
    
    private void onSave() {
        if (listener != null) {
            listener.onSave();
        }
    }
    
    private void onSaveAndExit() {
        if (listener != null) {
            listener.onSaveAndExit();
        }
    }
    
    public void dispose() {
        if (shapeRenderer != null) {
            shapeRenderer.dispose();
        }
    }
}
