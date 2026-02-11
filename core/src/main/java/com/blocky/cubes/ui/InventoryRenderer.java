package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.blocky.cubes.inventory.Inventory;
import com.blocky.cubes.inventory.Item;

/**
 * Handles rendering of inventory UI elements including hotbar and inventory grid.
 */
public class InventoryRenderer {

    private static final int INVENTORY_COLS = 8;
    private static final int INVENTORY_ROWS = 3;

    // Calibrated Offsets (from raw 256x256 image coordinates at 3.5x scale)
    // Top-left slot corner (raw): 17, 149
    // Slot size (raw): 19x19
    // OFFSET_X = 17 * 3.5 = 59.5
    // OFFSET_Y (raw bottom edge) = 256 - 149 - 19 = 88
    // OFFSET_Y = 88 * 3.5 = 308
    private static final float OFFSET_X = 59.5f;
    private static final float OFFSET_Y = 308f; // Bottom edge of the top row
    private static final float SLOT_SIZE = 63f; // Reduced slightly to make room for gaps
    
    // --- ADJUST GAPS HERE ---
    private static final float GAP_X = 10.5f; // Horizontal space between slots (3.5 = 1px raw * 3.5)
    private static final float GAP_Y = 10.5f; // Vertical space between slots

    // Debug positioning variables
    private float debugStartX = 0;
    private float debugStartY = 0;
    private boolean debugMode = false;

    private final SpriteBatch spriteBatch;
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final Texture atlas;
    private final int tilesPerRow;

    // UI state
    private boolean showInventory = false;
    private Rectangle inventoryBounds;
    private float stateTime = 0;

    public InventoryRenderer(
        SpriteBatch spriteBatch,
        ShapeRenderer shapeRenderer,
        BitmapFont font,
        Texture atlas,
        int tilesPerRow
    ) {
        this.spriteBatch = spriteBatch;
        this.shapeRenderer = shapeRenderer;
        this.font = font;
        this.atlas = atlas;
        this.tilesPerRow = tilesPerRow;

        calculateBounds();
    }

    /**
     * Calculate UI bounds based on screen size.
     */
    private void calculateBounds() {
        // Minimal implementation to avoid errors, will be updated during render or click
        if (inventoryBounds == null) inventoryBounds = new Rectangle();
    }

    /**
     * Handle debug input for positioning.
     */
    public void handleDebugInput() {
        if (!debugMode || !showInventory) return;

        float moveSpeed = 5f;

        if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            debugStartX -= moveSpeed;
            calculateBounds();
        }
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            debugStartX += moveSpeed;
            calculateBounds();
        }
        if (Gdx.input.isKeyPressed(Input.Keys.UP)) {
            debugStartY += moveSpeed;
            calculateBounds();
        }
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            debugStartY -= moveSpeed;
            calculateBounds();
        }

        // Print current position
        System.out.println(
            "Inventory Position - X: " + debugStartX + ", Y: " + debugStartY
        );
    }

    /**
     * Toggle inventory visibility.
     */
    public void toggleInventory() {
        showInventory = !showInventory;
    }

    /**
     * Check if inventory is visible.
     */
    public boolean isInventoryVisible() {
        return showInventory;
    }

    /**
     * Set inventory visibility.
     */
    public void setInventoryVisible(boolean visible) {
        this.showInventory = visible;
    }

    /**
     * Render the full inventory UI relative to the background image position.
     */
    public void renderInventory(Inventory inventory, float guiLeft, float guiTop) {
        if (!showInventory || inventory == null) return;

        // Position slots relative to guiLeft/guiTop
        inventoryBounds.set(guiLeft, guiTop, 0, 0); // We only care about origin now

        // Handle debug input
        handleDebugInput();

        // Draw debug squares if debugging is enabled
        if (debugMode) {
            spriteBatch.end();
            shapeRenderer.setProjectionMatrix(spriteBatch.getProjectionMatrix());
            shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
            shapeRenderer.setColor(Color.RED);
            
            for (int i = 0; i < INVENTORY_ROWS * INVENTORY_COLS; i++) {
                Rectangle rect = getInventorySlotRect(i, guiLeft, guiTop);
                shapeRenderer.rect(rect.x, rect.y, rect.width, rect.height);
            }
            
            shapeRenderer.end();
            spriteBatch.begin();
        }

        // Update state time for animations
        stateTime += Gdx.graphics.getDeltaTime();

        // 1. Draw Slot Backgrounds (Semi-transparent gray)
        // This ensures the slots are visible even if the inventory.png background is empty or solid
        spriteBatch.end();
        shapeRenderer.setProjectionMatrix(spriteBatch.getProjectionMatrix());
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        
        for (int i = 0; i < INVENTORY_ROWS * INVENTORY_COLS; i++) {
            int row = i / INVENTORY_COLS;
            int col = i % INVENTORY_COLS;
            float slotX = guiLeft + OFFSET_X + (col * (SLOT_SIZE + GAP_X));
            float slotY = guiTop + OFFSET_Y - (row * (SLOT_SIZE + GAP_Y));
            
            // Subtle dark gray background for the slot
            shapeRenderer.setColor(0.1f, 0.1f, 0.1f, 0.4f);
            shapeRenderer.rect(slotX, slotY, SLOT_SIZE, SLOT_SIZE);
            
            // Slightly lighter border
            shapeRenderer.setColor(0.3f, 0.3f, 0.3f, 0.5f);
            shapeRenderer.rect(slotX, slotY, SLOT_SIZE, 1);
            shapeRenderer.rect(slotX, slotY + SLOT_SIZE - 1, SLOT_SIZE, 1);
            shapeRenderer.rect(slotX, slotY, 1, SLOT_SIZE);
            shapeRenderer.rect(slotX + SLOT_SIZE - 1, slotY, 1, SLOT_SIZE);
        }
        shapeRenderer.end();
        spriteBatch.begin();

        // 2. Draw inventory items and hover highlights
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();

        for (int row = 0; row < INVENTORY_ROWS; row++) {
            for (int col = 0; col < INVENTORY_COLS; col++) {
                int slotIndex = row * INVENTORY_COLS + col;
                if (slotIndex >= inventory.getSize()) break;

                float slotX = guiLeft + OFFSET_X + (col * (SLOT_SIZE + GAP_X));
                float slotY = guiTop + OFFSET_Y - (row * (SLOT_SIZE + GAP_Y));

                // Draw item in slot
                Item item = inventory.getItem(slotIndex);
                if (!item.isEmpty()) {
                    drawItemInSlot(item, slotX, slotY, (int)SLOT_SIZE);
                }

                // Check for hover and draw pulsing highlight
                if (mouseX >= slotX && mouseX < slotX + SLOT_SIZE &&
                    mouseY >= slotY && mouseY < slotY + SLOT_SIZE) {
                    
                    float pulse = (float)(Math.sin(stateTime * 6.0f) + 1.0) / 2.0f; // 0 to 1
                    float alpha = 0.1f + pulse * 0.2f; // Pulse between 0.1 and 0.3 alpha
                    
                    spriteBatch.end();
                    shapeRenderer.setProjectionMatrix(spriteBatch.getProjectionMatrix());
                    shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
                    shapeRenderer.setColor(1f, 1f, 1f, alpha);
                    shapeRenderer.rect(slotX, slotY, SLOT_SIZE, SLOT_SIZE);
                    shapeRenderer.end();
                    spriteBatch.begin();
                }
            }
        }
    }

    /**
     * Legacy method for backward compatibility (if needed)
     */
    public void renderInventory(Inventory inventory) {
        renderInventory(inventory, inventoryBounds.x, inventoryBounds.y);
    }

    /**
     * Draw an item in a slot.
     */
    public void drawItemInSlot(
        Item item,
        float slotX,
        float slotY,
        int slotSize
    ) {
        if (item.isEmpty()) return;

        // Calculate item drawing area (with some padding)
        int padding = 4;
        float itemX = slotX + padding;
        float itemY = slotY + padding;
        float itemSize = slotSize - padding * 2;

        // Get normalized texture coordinates [u0, v0, u1, v1]
        float[] uv = item.getTextureCoords(tilesPerRow);

        // Convert normalized UVs to pixel source rectangle to avoid sampling/bleeding issues
        int atlasW = atlas.getWidth();
        int atlasH = atlas.getHeight();
        int srcX = Math.round(uv[0] * atlasW);
        int srcY = Math.round(uv[1] * atlasH);
        int srcW = Math.max(1, Math.round((uv[2] - uv[0]) * atlasW));
        int srcH = Math.max(1, Math.round((uv[3] - uv[1]) * atlasH));

        // Clamp to valid texture bounds (defensive)
        srcX = Math.max(0, Math.min(srcX, atlasW - 1));
        srcY = Math.max(0, Math.min(srcY, atlasH - 1));
        srcW = Math.max(1, Math.min(srcW, atlasW - srcX));
        srcH = Math.max(1, Math.min(srcH, atlasH - srcY));

        // Draw the item texture using the pixel source rectangle overload
        spriteBatch.setColor(Color.WHITE);
        spriteBatch.draw(
            atlas,
            itemX,
            itemY,
            itemSize,
            itemSize,
            srcX,
            srcY,
            srcW,
            srcH
        );

        // Draw stack count if more than 1
        if (item.getStackSize() > 1) {
            font.setColor(Color.WHITE);
            String countText = String.valueOf(item.getStackSize());
            font.draw(spriteBatch, countText, slotX + 2, slotY + 15);
        }
    }

    /**
     * Get the screen rectangle for an inventory slot relative to a GUI position.
     */
    public Rectangle getInventorySlotRect(int slot, float guiLeft, float guiTop) {
        if (slot < 0 || slot >= INVENTORY_ROWS * INVENTORY_COLS) {
            return null;
        }

        int row = slot / INVENTORY_COLS;
        int col = slot % INVENTORY_COLS;

        float slotX = guiLeft + OFFSET_X + (col * (SLOT_SIZE + GAP_X));
        float slotY = guiTop + OFFSET_Y - (row * (SLOT_SIZE + GAP_Y));

        return new Rectangle(
            slotX,
            slotY,
            SLOT_SIZE,
            SLOT_SIZE
        );
    }

    /**
     * Legacy method for backward compatibility
     */
    public Rectangle getInventorySlotRect(int slot) {
        return getInventorySlotRect(slot, inventoryBounds.x, inventoryBounds.y);
    }

    /**
     * Get the inventory slot at the given screen coordinates.
     */
    public int getInventorySlotAt(float screenX, float screenY, float guiLeft, float guiTop) {
        if (!showInventory) return -1;

        for (int i = 0; i < INVENTORY_ROWS * INVENTORY_COLS; i++) {
            Rectangle slotRect = getInventorySlotRect(i, guiLeft, guiTop);
            if (slotRect != null && slotRect.contains(screenX, screenY)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Legacy method for backward compatibility
     */
    public int getInventorySlotAt(float screenX, float screenY) {
        return getInventorySlotAt(screenX, screenY, inventoryBounds.x, inventoryBounds.y);
    }

    /**
     * Update bounds when screen size changes.
     */
    public void resize(int width, int height) {
        calculateBounds();
    }

    /**
     * Dispose resources.
     */
    public void dispose() {
        // SpriteBatch, ShapeRenderer, Font, and Texture are managed externally
    }

    /**
     * Set debug mode on/off.
     */
    public void setDebugMode(boolean enabled) {
        this.debugMode = enabled;
        calculateBounds(); // Recalculate bounds when switching modes
    }

    /**
     * Get debug mode status.
     */
    public boolean isDebugMode() {
        return debugMode;
    }

    /**
     * Get current debug position X.
     */
    public float getDebugStartX() {
        return debugStartX;
    }

    /**
     * Get current debug position Y.
     */
    public float getDebugStartY() {
        return debugStartY;
    }

    /**
     * Set debug position.
     */
    public void setDebugPosition(float x, float y) {
        this.debugStartX = x;
        this.debugStartY = y;
        if (debugMode) {
            calculateBounds();
        }
    }
}
