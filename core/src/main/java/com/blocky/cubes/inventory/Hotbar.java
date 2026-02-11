package com.blocky.cubes.inventory;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/**
 * Hotbar system for quick item access.
 * Manages the bottom row of the player's inventory for fast switching.
 */
public class Hotbar {
    public static final int HOTBAR_SIZE = 9;
    public static final int HOTBAR_START_SLOT = 0;
    
    private final Inventory inventory;
    private int selectedSlot = 0;
    
    public Hotbar(Inventory inventory) {
        this.inventory = inventory;
        if (inventory.getSize() < HOTBAR_SIZE) {
            throw new IllegalArgumentException("Inventory must have at least " + HOTBAR_SIZE + " slots for hotbar");
        }
    }
    
    /**
     * Get the currently selected slot index (0-8).
     */
    public int getSelectedSlot() {
        return selectedSlot;
    }
    
    /**
     * Set the selected slot index.
     */
    public void setSelectedSlot(int slot) {
        if (slot >= 0 && slot < HOTBAR_SIZE) {
            this.selectedSlot = slot;
        }
    }
    
    /**
     * Get the currently selected item.
     */
    public Item getSelectedItem() {
        return inventory.getItem(HOTBAR_START_SLOT + selectedSlot);
    }
    
    /**
     * Get the item in a specific hotbar slot.
     */
    public Item getHotbarItem(int slot) {
        if (slot < 0 || slot >= HOTBAR_SIZE) {
            return new Item(Item.ITEM_NONE);
        }
        return inventory.getItem(HOTBAR_START_SLOT + slot);
    }
    
    /**
     * Set the item in a specific hotbar slot.
     */
    public void setHotbarItem(int slot, Item item) {
        if (slot >= 0 && slot < HOTBAR_SIZE) {
            inventory.setItem(HOTBAR_START_SLOT + slot, item);
        }
    }
    
    /**
     * Select the next slot in the hotbar.
     */
    public void selectNext() {
        selectedSlot = (selectedSlot + 1) % HOTBAR_SIZE;
    }
    
    /**
     * Select the previous slot in the hotbar.
     */
    public void selectPrevious() {
        selectedSlot = (selectedSlot - 1 + HOTBAR_SIZE) % HOTBAR_SIZE;
    }
    
    /**
     * Handle input for hotbar selection.
     * Call this method each frame to handle keyboard input.
     */
    public void handleInput() {
        // Number keys 1-9 for direct slot selection
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1 + i)) {
                setSelectedSlot(i);
                break;
            }
        }
        
        // Mouse wheel for scrolling - using a simple approach
        // Note: getScrollY() might not be available in this version, try alternative
        if (Gdx.input.isKeyJustPressed(Input.Keys.EQUALS)) { // = key for next slot
            selectNext();
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.MINUS)) { // - key for previous slot
            selectPrevious();
        }
    }
    
    /**
     * Try to add an item to the hotbar first, then to the rest of the inventory.
     * Returns the amount that couldn't be added.
     */
    public int addItem(Item item) {
        if (item == null || item.isEmpty()) return 0;
        
        int remaining = item.getStackSize();
        
        // First try to add to existing stacks in hotbar
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            InventorySlot slot = inventory.getSlot(HOTBAR_START_SLOT + i);
            if (!slot.isEmpty() && slot.getItemType() == item.getItemType() && !slot.isFull()) {
                remaining = slot.addItem(new Item(item.getItemType(), remaining));
                if (remaining == 0) return 0;
            }
        }
        
        // Then try to add to empty slots in hotbar
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            InventorySlot slot = inventory.getSlot(HOTBAR_START_SLOT + i);
            if (slot.isEmpty()) {
                remaining = slot.addItem(new Item(item.getItemType(), remaining));
                if (remaining == 0) return 0;
            }
        }
        
        // Finally add to the rest of the inventory
        for (int i = HOTBAR_SIZE; i < inventory.getSize(); i++) {
            InventorySlot slot = inventory.getSlot(i);
            if (slot.canAddItem(new Item(item.getItemType(), remaining))) {
                remaining = slot.addItem(new Item(item.getItemType(), remaining));
                if (remaining == 0) return 0;
            }
        }
        
        return remaining;
    }
    
    /**
     * Check if the hotbar contains at least the specified amount of an item type.
     */
    public boolean contains(int itemType, int amount) {
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            InventorySlot slot = inventory.getSlot(HOTBAR_START_SLOT + i);
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                amount -= slot.getCount();
                if (amount <= 0) return true;
            }
        }
        return false;
    }
    
    /**
     * Get the total count of a specific item type in the hotbar.
     */
    public int getCount(int itemType) {
        int count = 0;
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            InventorySlot slot = inventory.getSlot(HOTBAR_START_SLOT + i);
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                count += slot.getCount();
            }
        }
        return count;
    }
    
    /**
     * Find the first hotbar slot containing the specified item type.
     * Returns -1 if not found.
     */
    public int findSlot(int itemType) {
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            InventorySlot slot = inventory.getSlot(HOTBAR_START_SLOT + i);
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                return i;
            }
        }
        return -1;
    }
    
    /**
     * Swap items between two hotbar slots.
     */
    public void swapSlots(int slot1, int slot2) {
        if (slot1 >= 0 && slot1 < HOTBAR_SIZE && slot2 >= 0 && slot2 < HOTBAR_SIZE) {
            inventory.swapSlots(HOTBAR_START_SLOT + slot1, HOTBAR_START_SLOT + slot2);
        }
    }
    
    /**
     * Get the underlying inventory slot for a hotbar position.
     */
    public InventorySlot getInventorySlot(int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot >= HOTBAR_SIZE) {
            throw new IndexOutOfBoundsException("Hotbar slot out of bounds: " + hotbarSlot);
        }
        return inventory.getSlot(HOTBAR_START_SLOT + hotbarSlot);
    }
    
    /**
     * Check if a hotbar slot is empty.
     */
    public boolean isSlotEmpty(int slot) {
        if (slot < 0 || slot >= HOTBAR_SIZE) return true;
        return inventory.getSlot(HOTBAR_START_SLOT + slot).isEmpty();
    }
    
    /**
     * Clear all hotbar slots.
     */
    public void clear() {
        for (int i = 0; i < HOTBAR_SIZE; i++) {
            inventory.getSlot(HOTBAR_START_SLOT + i).clear();
        }
    }
}
