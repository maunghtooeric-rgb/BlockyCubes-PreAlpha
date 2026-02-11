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
 * Seed reset confirmation menu shown when R is pressed.
 * Allows player to reset world with a new random seed.
 */
public class SeedResetMenu {
    
    public interface SeedResetListener {
        void onConfirmReset();
        void onCancel();
    }
    
    private boolean isOpen = false;
    private SeedResetListener listener;
    
    // UI rendering
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final GlyphLayout layout;
    
    // Colors
    private static final Color BACKGROUND_COLOR = new Color(0f, 0f, 0f, 0.7f); // 70% transparent black
    private static final Color PANEL_COLOR = new Color(0.25f, 0.15f, 0.15f, 0.95f); // Reddish for danger
    private static final Color YES_BUTTON_COLOR = new Color(0.8f, 0.2f, 0.2f, 1f); // Red for danger
    private static final Color YES_BUTTON_HOVER = new Color(0.95f, 0.3f, 0.3f, 1f);
    private static final Color NO_BUTTON_COLOR = new Color(0.2f, 0.5f, 0.3f, 1f); // Green for safe
    private static final Color NO_BUTTON_HOVER = new Color(0.3f, 0.65f, 0.4f, 1f);
    private static final Color TEXT_COLOR = new Color(0.9f, 0.9f, 0.95f, 1f);
    private static final Color TITLE_COLOR = new Color(1f, 0.3f, 0.3f, 1f); // Red title
    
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
    
    public SeedResetMenu(BitmapFont font) {
        this.font = font;
        this.shapeRenderer = new ShapeRenderer();
        this.layout = new GlyphLayout();
        font.getData().setScale(1.2f);
        initializeButtons();
    }
    
    private void initializeButtons() {
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        
        // Button dimensions
        float buttonWidth = 150f;
        float buttonHeight = 50f;
        float spacing = 20f;
        
        // Center buttons horizontally
        float centerX = screenWidth / 2f;
        float centerY = screenHeight / 2f;
        
        // YES button on the left, NO button on the right
        float yesX = centerX - buttonWidth - (spacing / 2f);
        float noX = centerX + (spacing / 2f);
        float buttonY = centerY - 50f; // Moved down to avoid covering message
        
        buttons = new Button[2];
        buttons[0] = new Button(yesX, buttonY, buttonWidth, buttonHeight, "YES", 
                () -> onConfirmReset());
        buttons[1] = new Button(noX, buttonY, buttonWidth, buttonHeight, "NO", 
                () -> onCancel());
    }
    
    public void setListener(SeedResetListener listener) {
        this.listener = listener;
    }
    
    public boolean isOpen() {
        return isOpen;
    }
    
    public void open() {
        isOpen = true;
        hoveredButtonIndex = -1;
    }
    
    public void close() {
        isOpen = false;
    }
    
    public void handleInput() {
        if (!isOpen) return;
        
        // Handle mouse hover
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY(); // Flip Y coordinate
        
        hoveredButtonIndex = -1;
        for (int i = 0; i < buttons.length; i++) {
            if (buttons[i].bounds.contains(mouseX, mouseY)) {
                hoveredButtonIndex = i;
                buttons[i].hovered = true;
                
                // Click handling
                if (Gdx.input.isButtonJustPressed(com.badlogic.gdx.Input.Buttons.LEFT)) {
                    buttons[i].action.run();
                }
            } else {
                buttons[i].hovered = false;
            }
        }
        
        // ESC to cancel
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            onCancel();
        }
    }
    
    private void onConfirmReset() {
        if (listener != null) {
            listener.onConfirmReset();
        }
        close();
    }
    
    private void onCancel() {
        if (listener != null) {
            listener.onCancel();
        }
        close();
    }
    
    public void render(SpriteBatch batch) {
        if (!isOpen) return;
        
        float screenWidth = Gdx.graphics.getWidth();
        float screenHeight = Gdx.graphics.getHeight();
        
        // Draw semi-transparent background
        batch.end();
        // CRITICAL: Disable depth test to prevent text from being clipped by 3D depth buffer
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(BACKGROUND_COLOR);
        shapeRenderer.rect(0, 0, screenWidth, screenHeight);
        shapeRenderer.end();
        batch.begin();
        
        // Draw panel background
        float panelWidth = 600f;
        float panelHeight = 220f;
        float panelX = (screenWidth - panelWidth) / 2f;
        float panelY = (screenHeight - panelHeight) / 2f;
        
        batch.end();
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(PANEL_COLOR);
        shapeRenderer.rect(panelX, panelY, panelWidth, panelHeight);
        shapeRenderer.end();
        
        // Draw border around panel
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        shapeRenderer.setColor(TITLE_COLOR);
        shapeRenderer.rect(panelX, panelY, panelWidth, panelHeight);
        shapeRenderer.end();
        batch.begin();
        
        // Draw title
        String title = "RESET WORLD?";
        layout.setText(font, title);
        float titleX = (screenWidth - layout.width) / 2f;
        float titleY = panelY + panelHeight - 40f;
        font.setColor(TITLE_COLOR);
        font.draw(batch, layout, titleX, titleY);
        
        // Draw message
        String message = "Delete progress and randomize seed?";
        layout.setText(font, message);
        float messageX = (screenWidth - layout.width) / 2f;
        float messageY = titleY - 70f;
        font.setColor(TEXT_COLOR);
        font.draw(batch, layout, messageX, messageY);
        
        // Draw buttons
        for (int i = 0; i < buttons.length; i++) {
            Button btn = buttons[i];
            
            batch.end();
            shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
            
            // Button background
            if (i == 0) { // YES button (red)
                shapeRenderer.setColor(btn.hovered ? YES_BUTTON_HOVER : YES_BUTTON_COLOR);
            } else { // NO button (green)
                shapeRenderer.setColor(btn.hovered ? NO_BUTTON_HOVER : NO_BUTTON_COLOR);
            }
            shapeRenderer.rect(btn.bounds.x, btn.bounds.y, btn.bounds.width, btn.bounds.height);
            
            // Button border
            shapeRenderer.setColor(TEXT_COLOR);
            shapeRenderer.end();
            shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
            shapeRenderer.rect(btn.bounds.x, btn.bounds.y, btn.bounds.width, btn.bounds.height);
            shapeRenderer.end();
            batch.begin();
            
            // Button text
            layout.setText(font, btn.text);
            float btnTextX = btn.bounds.x + (btn.bounds.width - layout.width) / 2f;
            float btnTextY = btn.bounds.y + btn.bounds.height - (btn.bounds.height - layout.height) / 2f;
            font.setColor(1f, 1f, 1f, 1f);
            font.draw(batch, layout, btnTextX, btnTextY);
        }
        
        // Reset font scale
        font.getData().setScale(1f);
        font.setColor(Color.WHITE);
    }
    
    public void dispose() {
        shapeRenderer.dispose();
    }
}
