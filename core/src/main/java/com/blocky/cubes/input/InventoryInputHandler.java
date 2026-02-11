package com.blocky.cubes.input;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.blocky.cubes.inventory.Hotbar;
import com.blocky.cubes.inventory.Inventory;
import com.blocky.cubes.inventory.Item;
import com.blocky.cubes.inventory.ItemDropManager;
import com.blocky.cubes.ui.InventoryRenderer;
import com.blocky.cubes.ui.CraftingUI;
import com.badlogic.gdx.math.Vector3;

/**
 * Handles input for inventory management including hotbar, inventory UI, and item dropping.
 */
public class InventoryInputHandler {
    private final Inventory inventory;
    private final Hotbar hotbar;
    private final InventoryRenderer inventoryRenderer;
    private final CraftingUI craftingUI;
    private final ItemDropManager itemDropManager;
    private final Vector3 playerPos;
    
    // Drag and drop state
    private boolean isDragging = false;
    private int dragSourceSlot = -1;
    private Item draggedItem;
    private boolean isRightClickDrag = false;
    
    public InventoryInputHandler(Inventory inventory, Hotbar hotbar, InventoryRenderer inventoryRenderer,
                               CraftingUI craftingUI, ItemDropManager itemDropManager, Vector3 playerPos) {
        this.inventory = inventory;
        this.hotbar = hotbar;
        this.inventoryRenderer = inventoryRenderer;
        this.craftingUI = craftingUI;
        this.itemDropManager = itemDropManager;
        this.playerPos = playerPos;
        this.draggedItem = new Item(Item.ITEM_NONE);
    }
    
    /**
     * Handle all inventory-related input. Call this each frame.
     */
    public void handleInput() {
        handleKeyboardInput();
        handleMouseInput();
        handleDragAndDrop();
    }
    
    /**
     * Handle keyboard input for inventory management.
     */
    private void handleKeyboardInput() {
        // Toggle inventory with 'E' key
        if (Gdx.input.isKeyJustPressed(Input.Keys.E)) {
            inventoryRenderer.toggleInventory();
        }
        
        // Toggle crafting UI with 'C' key
        if (Gdx.input.isKeyJustPressed(Input.Keys.C)) {
            craftingUI.toggle();
        }
        
        // Drop current item with 'Q' key
        if (Gdx.input.isKeyJustPressed(Input.Keys.Q)) {
            dropSelectedItem();
        }
        
        // Drop entire stack with Ctrl+Q
        if (Gdx.input.isKeyJustPressed(Input.Keys.Q) && Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)) {
            dropSelectedStack();
        }
        
        // Hotbar selection is handled by Hotbar.handleInput()
        hotbar.handleInput();
    }
    
    /**
     * Handle mouse input for inventory UI.
     */
    private void handleMouseInput() {
        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();
        
        // Handle left click
        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            handleLeftClick(mouseX, mouseY);
        }
        
        // Handle right click
        if (Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            handleRightClick(mouseX, mouseY);
        }
        
        // Handle mouse release
        if (Gdx.input.isButtonJustPressed(Input.Buttons.LEFT) || Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT)) {
            // Will be handled in drag and drop
        }
    }
    
    /**
     * Handle left mouse button clicks.
     */
    private void handleLeftClick(float mouseX, float mouseY) {
        // Check crafting UI first (it has priority)
        if (craftingUI.isOpen()) {
            int craftingSlot = craftingUI.getCraftingSlotAt(mouseX, mouseY);
            if (craftingSlot >= 0) {
                handleCraftingSlotClick(craftingSlot, false);
                return;
            }
            
            if (craftingUI.isResultSlotAt(mouseX, mouseY)) {
                // Crafting is handled by CraftingUI.handleInput()
                return;
            }
        }
        
        // Check inventory slots
        if (inventoryRenderer.isInventoryVisible()) {
            int inventorySlot = inventoryRenderer.getInventorySlotAt(mouseX, mouseY);
            if (inventorySlot >= 0) {
                handleInventorySlotClick(inventorySlot, false);
                return;
            }
        }
        
        // Check hotbar slots - temporarily disabled
        // int hotbarSlot = inventoryRenderer.getHotbarSlotAt(mouseX, mouseY);
        // if (hotbarSlot >= 0) {
        //     handleHotbarSlotClick(hotbarSlot, false);
        //     return;
        // }
    }
    
    /**
     * Handle right mouse button clicks.
     */
    private void handleRightClick(float mouseX, float mouseY) {
        // Check crafting UI first
        if (craftingUI.isOpen()) {
            int craftingSlot = craftingUI.getCraftingSlotAt(mouseX, mouseY);
            if (craftingSlot >= 0) {
                handleCraftingSlotClick(craftingSlot, true);
                return;
            }
        }
        
        // Check inventory slots
        if (inventoryRenderer.isInventoryVisible()) {
            int inventorySlot = inventoryRenderer.getInventorySlotAt(mouseX, mouseY);
            if (inventorySlot >= 0) {
                handleInventorySlotClick(inventorySlot, true);
                return;
            }
        }
        
        // Check hotbar slots - temporarily disabled
        // int hotbarSlot = inventoryRenderer.getHotbarSlotAt(mouseX, mouseY);
        // if (hotbarSlot >= 0) {
        //     handleHotbarSlotClick(hotbarSlot, true);
        //     return;
        // }
    }
    
    /**
     * Handle clicks on inventory slots.
     */
    private void handleInventorySlotClick(int slotIndex, boolean rightClick) {
        if (rightClick) {
            handleRightClickSlot(slotIndex);
        } else {
            handleLeftClickSlot(slotIndex);
        }
    }
    
    /**
     * Handle clicks on hotbar slots.
     */
    private void handleHotbarSlotClick(int hotbarSlot, boolean rightClick) {
        int slotIndex = Hotbar.HOTBAR_START_SLOT + hotbarSlot;
        if (rightClick) {
            handleRightClickSlot(slotIndex);
        } else {
            handleLeftClickSlot(slotIndex);
        }
    }
    
    /**
     * Handle clicks on crafting slots.
     */
    private void handleCraftingSlotClick(int craftingSlot, boolean rightClick) {
        // Crafting slots use indices 10-18 in the player inventory
        int slotIndex = 10 + craftingSlot;
        if (rightClick) {
            handleRightClickSlot(slotIndex);
        } else {
            handleLeftClickSlot(slotIndex);
        }
        craftingUI.updateCraftingResult();
    }
    
    /**
     * Handle left click on a slot (pickup/swap entire stack).
     */
    private void handleLeftClickSlot(int slotIndex) {
        if (isDragging) {
            // Complete the drag operation
            completeDrag(slotIndex);
        } else {
            // Start dragging or swap
            Item slotItem = inventory.getItem(slotIndex);
            if (draggedItem.isEmpty()) {
                // Pick up the entire stack
                draggedItem = slotItem.copy();
                inventory.setItem(slotIndex, new Item(Item.ITEM_NONE));
                isDragging = true;
                isRightClickDrag = false;
                dragSourceSlot = slotIndex;
            } else {
                // Swap items
                inventory.setItem(slotIndex, draggedItem);
                draggedItem = slotItem.copy();
                dragSourceSlot = slotIndex;
            }
        }
    }
    
    /**
     * Handle right click on a slot (pickup/drop half stack).
     */
    private void handleRightClickSlot(int slotIndex) {
        Item slotItem = inventory.getItem(slotIndex);
        
        if (isDragging) {
            // Drop one item from dragged stack
            if (!draggedItem.isEmpty()) {
                int remaining = inventory.getSlot(slotIndex).addItem(new Item(draggedItem.getItemType(), 1));
                draggedItem.removeStack(1);
                if (draggedItem.isEmpty()) {
                    isDragging = false;
                    dragSourceSlot = -1;
                }
            }
        } else {
            // Pick up half stack
            if (!slotItem.isEmpty()) {
                int halfStack = (slotItem.getStackSize() + 1) / 2;
                draggedItem = new Item(slotItem.getItemType(), halfStack);
                inventory.getSlot(slotIndex).removeItem(halfStack);
                isDragging = true;
                isRightClickDrag = true;
                dragSourceSlot = slotIndex;
            }
        }
    }
    
    /**
     * Handle drag and drop operations.
     */
    private void handleDragAndDrop() {
        // Check if mouse was released
        if (isDragging && !Gdx.input.isButtonPressed(Input.Buttons.LEFT) && !Gdx.input.isButtonPressed(Input.Buttons.RIGHT)) {
            // Drop the item if not over a valid slot
            if (dragSourceSlot >= 0 && !draggedItem.isEmpty()) {
                // Try to return to source slot
                int remaining = inventory.getSlot(dragSourceSlot).addItem(draggedItem);
                if (remaining > 0) {
                    // Drop the rest on the ground
                    itemDropManager.dropItem(new Item(draggedItem.getItemType(), remaining), playerPos.x, playerPos.y, playerPos.z);
                }
            }
            
            // Cancel drag
            isDragging = false;
            dragSourceSlot = -1;
            draggedItem = new Item(Item.ITEM_NONE);
        }
    }
    
    /**
     * Complete a drag operation by placing items in the target slot.
     */
    private void completeDrag(int targetSlot) {
        if (targetSlot < 0 || targetSlot >= inventory.getSize()) {
            return;
        }
        
        Item targetItem = inventory.getItem(targetSlot);
        
        if (targetItem.isEmpty()) {
            // Place entire dragged stack
            inventory.setItem(targetSlot, draggedItem);
            draggedItem = new Item(Item.ITEM_NONE);
        } else if (targetItem.getItemType() == draggedItem.getItemType()) {
            // Add to existing stack
            int remaining = inventory.getSlot(targetSlot).addItem(draggedItem);
            draggedItem.removeStack(draggedItem.getStackSize() - remaining);
            
            if (draggedItem.isEmpty()) {
                isDragging = false;
                dragSourceSlot = -1;
            }
        } else {
            // Swap items
            inventory.setItem(targetSlot, draggedItem);
            draggedItem = targetItem.copy();
            dragSourceSlot = targetSlot;
        }
        
        if (draggedItem.isEmpty()) {
            isDragging = false;
            dragSourceSlot = -1;
        }
    }
    
    /**
     * Drop the currently selected item.
     */
    private void dropSelectedItem() {
        Item selectedItem = hotbar.getSelectedItem();
        if (!selectedItem.isEmpty()) {
            itemDropManager.dropSelectedItem(selectedItem, playerPos);
            hotbar.getInventorySlot(hotbar.getSelectedSlot()).removeItem(1);
        }
    }
    
    /**
     * Drop the entire selected stack.
     */
    private void dropSelectedStack() {
        Item selectedItem = hotbar.getSelectedItem();
        if (!selectedItem.isEmpty()) {
            itemDropManager.dropSelectedStack(selectedItem, playerPos);
            hotbar.getInventorySlot(hotbar.getSelectedSlot()).clear();
        }
    }
    
    /**
     * Get the currently dragged item.
     */
    public Item getDraggedItem() {
        return draggedItem;
    }
    
    /**
     * Check if currently dragging an item.
     */
    public boolean isDragging() {
        return isDragging;
    }
    
    /**
     * Cancel any ongoing drag operation.
     */
    public void cancelDrag() {
        if (isDragging && dragSourceSlot >= 0 && !draggedItem.isEmpty()) {
            // Return items to source slot
            int remaining = inventory.getSlot(dragSourceSlot).addItem(draggedItem);
            if (remaining > 0) {
                // Drop the rest on the ground
                itemDropManager.dropItem(new Item(draggedItem.getItemType(), remaining), playerPos.x, playerPos.y, playerPos.z);
            }
        }
        
        isDragging = false;
        dragSourceSlot = -1;
        draggedItem = new Item(Item.ITEM_NONE);
    }
    
    /**
     * Update player position for item dropping.
     */
    public void updatePlayerPosition(Vector3 playerPos) {
        this.playerPos.set(playerPos);
    }
}
