package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.blocky.cubes.inventory.CraftingSystem;
import com.blocky.cubes.inventory.Inventory;
import com.blocky.cubes.inventory.Item;

/**
 * Handles the crafting table UI.
 */
public class CraftingUI {

    private static final int CRAFTING_SLOT_SIZE = 36;
    private static final int CRAFTING_SLOT_SPACING = 3;
    private static final int CRAFTING_GRID_SIZE = 3;

    private final SpriteBatch spriteBatch;
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final CraftingSystem craftingSystem;
    private final Inventory playerInventory;
    private final Texture atlas;
    private final int tilesPerRow;

    // UI state
    private boolean isOpen = false;
    private Rectangle craftingBounds;
    private Rectangle resultSlotBounds;
    private Rectangle[] gridSlotBounds;
    private int[] craftingGridSlots; // Indices in player inventory for crafting grid

    // Crafting state
    private Item currentResult;
    private boolean canCraft;

    public CraftingUI(
        SpriteBatch spriteBatch,
        ShapeRenderer shapeRenderer,
        BitmapFont font,
        CraftingSystem craftingSystem,
        Inventory playerInventory,
        Texture atlas,
        int tilesPerRow
    ) {
        this.spriteBatch = spriteBatch;
        this.shapeRenderer = shapeRenderer;
        this.font = font;
        this.craftingSystem = craftingSystem;
        this.playerInventory = playerInventory;
        this.atlas = atlas;
        this.tilesPerRow = tilesPerRow;

        this.craftingGridSlots = new int[9];
        this.gridSlotBounds = new Rectangle[9];

        calculateBounds();
        initializeCraftingSlots();
    }

    /**
     * Calculate UI bounds based on screen size.
     */
    private void calculateBounds() {
        int screenWidth = Gdx.graphics.getWidth();
        int screenHeight = Gdx.graphics.getHeight();

        // Crafting table bounds - centered
        int craftingWidth =
            CRAFTING_GRID_SIZE * CRAFTING_SLOT_SIZE +
            (CRAFTING_GRID_SIZE - 1) * CRAFTING_SLOT_SPACING;
        int resultSlotOffset = 40;
        int totalWidth = craftingWidth + resultSlotOffset + CRAFTING_SLOT_SIZE;
        int totalHeight = craftingWidth + 60; // Extra space for title

        int craftingX = (screenWidth - totalWidth) / 2;
        int craftingY = (screenHeight - totalHeight) / 2 + 50;

        craftingBounds = new Rectangle(
            craftingX,
            craftingY,
            totalWidth,
            totalHeight
        );

        // Result slot bounds
        resultSlotBounds = new Rectangle(
            craftingX + craftingWidth + resultSlotOffset,
            craftingY + (craftingWidth - CRAFTING_SLOT_SIZE) / 2,
            CRAFTING_SLOT_SIZE,
            CRAFTING_SLOT_SIZE
        );

        // Grid slot bounds
        for (int i = 0; i < 9; i++) {
            int row = i / 3;
            int col = i % 3;
            float slotX =
                craftingX + col * (CRAFTING_SLOT_SIZE + CRAFTING_SLOT_SPACING);
            float slotY =
                craftingY +
                (2 - row) * (CRAFTING_SLOT_SIZE + CRAFTING_SLOT_SPACING);
            gridSlotBounds[i] = new Rectangle(
                slotX,
                slotY,
                CRAFTING_SLOT_SIZE,
                CRAFTING_SLOT_SIZE
            );
        }
    }

    /**
     * Initialize crafting grid slot indices in player inventory.
     */
    private void initializeCraftingSlots() {
        // Use slots 10-18 for crafting grid (after hotbar)
        for (int i = 0; i < 9; i++) {
            craftingGridSlots[i] = 10 + i;
        }
    }

    /**
     * Toggle crafting UI visibility.
     */
    public void toggle() {
        isOpen = !isOpen;
        if (isOpen) {
            updateCraftingResult();
        }
    }

    /**
     * Check if crafting UI is open.
     */
    public boolean isOpen() {
        return isOpen;
    }

    /**
     * Close the crafting UI.
     */
    public void close() {
        isOpen = false;
    }

    /**
     * Handle input for crafting UI.
     */
    public void handleInput() {
        if (!isOpen) return;

        // ESC to close
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            close();
            return;
        }

        // Check for clicks on result slot to craft
        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            float mouseX = Gdx.input.getX();
            float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();

            if (resultSlotBounds.contains(mouseX, mouseY) && canCraft) {
                craftItem();
            }
        }
    }

    /**
     * Update the crafting result based on current grid contents.
     */
    public void updateCraftingResult() {
        if (!isOpen) return;

        Item[][] grid = CraftingSystem.createCraftingGrid(
            playerInventory,
            craftingGridSlots
        );
        currentResult = craftingSystem.getCraftingResult(grid);
        canCraft = currentResult != null && !currentResult.isEmpty();

        // Check if player has space for the result
        if (canCraft) {
            canCraft = playerInventory.canAddItem(currentResult);
        }
    }

    /**
     * Craft the current result item.
     */
    private void craftItem() {
        if (!canCraft || currentResult == null) return;

        Item[][] grid = CraftingSystem.createCraftingGrid(
            playerInventory,
            craftingGridSlots
        );
        CraftingSystem.CraftingResult result = craftingSystem.craft(grid);

        if (result.isSuccess()) {
            // Apply the cost to inventory
            if (
                CraftingSystem.applyCraftingCost(
                    playerInventory,
                    craftingGridSlots,
                    result.getConsumedItems()
                )
            ) {
                // Add the result to inventory
                playerInventory.addItem(result.getResult());

                // Update crafting result
                updateCraftingResult();
            }
        }
    }

    /**
     * Render the crafting UI.
     */
    public void render() {
        if (!isOpen) return;

        spriteBatch.end();
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        // Draw main background
        shapeRenderer.setColor(0.1f, 0.1f, 0.1f, 0.95f);
        shapeRenderer.rect(
            craftingBounds.x - 8,
            craftingBounds.y - 8,
            craftingBounds.width + 16,
            craftingBounds.height + 16
        );

        // Draw title background
        shapeRenderer.setColor(0.2f, 0.2f, 0.2f, 0.95f);
        shapeRenderer.rect(
            craftingBounds.x,
            craftingBounds.y + craftingBounds.height - 50,
            craftingBounds.width,
            50
        );

        // Draw crafting grid slots
        for (int i = 0; i < 9; i++) {
            Rectangle slotBounds = gridSlotBounds[i];
            shapeRenderer.setColor(0.3f, 0.3f, 0.3f, 0.8f);
            shapeRenderer.rect(
                slotBounds.x,
                slotBounds.y,
                slotBounds.width,
                slotBounds.height
            );

            // Draw slot border
            shapeRenderer.setColor(0.1f, 0.1f, 0.1f, 1f);
            shapeRenderer.rect(slotBounds.x, slotBounds.y, slotBounds.width, 1);
            shapeRenderer.rect(
                slotBounds.x,
                slotBounds.y + slotBounds.height - 1,
                slotBounds.width,
                1
            );
            shapeRenderer.rect(
                slotBounds.x,
                slotBounds.y,
                1,
                slotBounds.height
            );
            shapeRenderer.rect(
                slotBounds.x + slotBounds.width - 1,
                slotBounds.y,
                1,
                slotBounds.height
            );
        }

        // Draw result slot
        shapeRenderer.setColor(
            canCraft ? 0.4f : 0.2f,
            canCraft ? 0.3f : 0.2f,
            canCraft ? 0.2f : 0.2f,
            0.8f
        );
        shapeRenderer.rect(
            resultSlotBounds.x,
            resultSlotBounds.y,
            resultSlotBounds.width,
            resultSlotBounds.height
        );

        // Draw result slot border
        shapeRenderer.setColor(
            canCraft ? 0.6f : 0.3f,
            canCraft ? 0.5f : 0.3f,
            canCraft ? 0.3f : 0.3f,
            1f
        );
        shapeRenderer.rect(
            resultSlotBounds.x,
            resultSlotBounds.y,
            resultSlotBounds.width,
            2
        );
        shapeRenderer.rect(
            resultSlotBounds.x,
            resultSlotBounds.y + resultSlotBounds.height - 2,
            resultSlotBounds.width,
            2
        );
        shapeRenderer.rect(
            resultSlotBounds.x,
            resultSlotBounds.y,
            2,
            resultSlotBounds.height
        );
        shapeRenderer.rect(
            resultSlotBounds.x + resultSlotBounds.width - 2,
            resultSlotBounds.y,
            2,
            resultSlotBounds.height
        );

        shapeRenderer.end();
        spriteBatch.begin();

        // Draw title
        font.setColor(Color.WHITE);
        String title = "Crafting";
        float titleWidth =
            font.getRegion().getRegionWidth() * title.length() * 0.5f;
        font.draw(
            spriteBatch,
            title,
            craftingBounds.x + (craftingBounds.width - titleWidth) / 2,
            craftingBounds.y + craftingBounds.height - 15
        );

        // Draw items in crafting grid
        for (int i = 0; i < 9; i++) {
            int slotIndex = craftingGridSlots[i];
            Item item = playerInventory.getItem(slotIndex);
            if (!item.isEmpty()) {
                drawItemInSlot(item, gridSlotBounds[i], CRAFTING_SLOT_SIZE);
            }
        }

        // Draw result item
        if (currentResult != null && !currentResult.isEmpty()) {
            drawItemInSlot(currentResult, resultSlotBounds, CRAFTING_SLOT_SIZE);

            // Draw result count if more than 1
            if (currentResult.getStackSize() > 1) {
                font.setColor(Color.WHITE);
                String countText = String.valueOf(currentResult.getStackSize());
                font.draw(
                    spriteBatch,
                    countText,
                    resultSlotBounds.x + 2,
                    resultSlotBounds.y + 15
                );
            }
        }

        // Draw "Craft" hint if can craft
        if (canCraft) {
            font.setColor(Color.YELLOW);
            String hint = "Click to craft";
            font.draw(
                spriteBatch,
                hint,
                resultSlotBounds.x,
                resultSlotBounds.y - 5
            );
        }
    }

    /**
     * Draw an item in a slot.
     */
    private void drawItemInSlot(Item item, Rectangle slotBounds, int slotSize) {
        if (item.isEmpty()) return;

        // Calculate item drawing area (with some padding)
        int padding = 4;
        float itemX = slotBounds.x + padding;
        float itemY = slotBounds.y + padding;
        float itemSize = slotSize - padding * 2;

        // Get normalized texture coordinates [u0, v0, u1, v1]
        float[] uv = item.getTextureCoords(tilesPerRow);

        // Convert normalized UVs to pixel source rectangle to avoid sampling/bleeding/stretching issues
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

        // Draw the item texture using the integer source-rect overload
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
            font.draw(
                spriteBatch,
                countText,
                slotBounds.x + 2,
                slotBounds.y + 15
            );
        }
    }

    /**
     * Get the crafting grid slot at the given screen coordinates.
     */
    public int getCraftingSlotAt(float screenX, float screenY) {
        if (!isOpen) return -1;

        for (int i = 0; i < 9; i++) {
            if (gridSlotBounds[i].contains(screenX, screenY)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Get the result slot at the given screen coordinates.
     */
    public boolean isResultSlotAt(float screenX, float screenY) {
        return isOpen && resultSlotBounds.contains(screenX, screenY);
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
        // Resources are managed externally
    }
}
