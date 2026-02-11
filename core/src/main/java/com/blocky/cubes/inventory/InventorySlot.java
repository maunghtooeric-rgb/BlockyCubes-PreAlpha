package com.blocky.cubes.inventory;

/**
 * Represents a single slot in an inventory that can hold one item stack.
 */
public class InventorySlot {
    private Item item;
    private int slotIndex;
    
    public InventorySlot(int slotIndex) {
        this.slotIndex = slotIndex;
        this.item = new Item(Item.ITEM_NONE);
    }
    
    public InventorySlot(int slotIndex, Item item) {
        this.slotIndex = slotIndex;
        this.item = item != null ? item : new Item(Item.ITEM_NONE);
    }
    
    /**
     * Get the item in this slot.
     */
    public Item getItem() {
        return item;
    }
    
    /**
     * Set the item in this slot.
     */
    public void setItem(Item item) {
        this.item = item != null ? item : new Item(Item.ITEM_NONE);
    }
    
    /**
     * Check if this slot is empty.
     */
    public boolean isEmpty() {
        return item.isEmpty();
    }
    
    /**
     * Check if this slot is full.
     */
    public boolean isFull() {
        return item.isFull();
    }
    
    /**
     * Get the slot index.
     */
    public int getSlotIndex() {
        return slotIndex;
    }
    
    /**
     * Try to add an item to this slot.
     * Returns true if the item was fully added, false if partially or not added.
     */
    public boolean canAddItem(Item itemToAdd) {
        if (itemToAdd == null || itemToAdd.isEmpty()) return true;
        
        if (isEmpty()) {
            return true; // Can add to empty slot
        }
        
        // Can only add if same item type and not full
        return item.getItemType() == itemToAdd.getItemType() && !isFull();
    }
    
    /**
     * Add an item to this slot. Returns the amount that couldn't be added.
     */
    public int addItem(Item itemToAdd) {
        if (itemToAdd == null || itemToAdd.isEmpty()) return 0;
        
        if (isEmpty()) {
            // Set the item in this empty slot
            item = itemToAdd.copy();
            return 0;
        }
        
        if (item.getItemType() == itemToAdd.getItemType()) {
            // Add to existing stack
            return item.addStack(itemToAdd.getStackSize());
        }
        
        // Different item type - can't add
        return itemToAdd.getStackSize();
    }
    
    /**
     * Remove a specific amount from this slot.
     * Returns the amount that couldn't be removed.
     */
    public int removeItem(int amount) {
        if (isEmpty() || amount <= 0) return amount;
        
        int remaining = item.removeStack(amount);
        
        // If the stack is empty, replace with empty item
        if (item.isEmpty()) {
            item = new Item(Item.ITEM_NONE);
        }
        
        return remaining;
    }
    
    /**
     * Remove the entire stack from this slot and return it.
     */
    public Item takeEntireStack() {
        Item result = item;
        item = new Item(Item.ITEM_NONE);
        return result;
    }
    
    /**
     * Swap items with another slot.
     */
    public void swapWith(InventorySlot other) {
        if (other == null) return;
        
        Item temp = this.item;
        this.item = other.item;
        other.item = temp;
    }
    
    /**
     * Split this slot's stack. Returns a new item with the split amount.
     */
    public Item splitStack(int amount) {
        if (isEmpty() || amount <= 0) return new Item(Item.ITEM_NONE);
        
        Item result = item.split(amount);
        
        // If the stack is empty, replace with empty item
        if (item.isEmpty()) {
            item = new Item(Item.ITEM_NONE);
        }
        
        return result;
    }
    
    /**
     * Get the total count of items in this slot.
     */
    public int getCount() {
        return item.getStackSize();
    }
    
    /**
     * Get the item type in this slot.
     */
    public int getItemType() {
        return item.getItemType();
    }
    
    /**
     * Clear this slot.
     */
    public void clear() {
        item = new Item(Item.ITEM_NONE);
    }
    
    @Override
    public String toString() {
        return "Slot[" + slotIndex + "]: " + item.toString();
    }
}
