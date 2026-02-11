package com.blocky.cubes.inventory;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents an inventory with multiple slots for storing items.
 */
public class Inventory {
    protected final InventorySlot[] slots;
    protected final int size;
    
    public Inventory(int size) {
        this.size = size;
        this.slots = new InventorySlot[size];
        for (int i = 0; i < size; i++) {
            slots[i] = new InventorySlot(i);
        }
    }
    
    /**
     * Get the number of slots in this inventory.
     */
    public int getSize() {
        return size;
    }
    
    /**
     * Get a specific slot by index.
     */
    public InventorySlot getSlot(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("Slot index out of bounds: " + index);
        }
        return slots[index];
    }
    
    /**
     * Get the item in a specific slot.
     */
    public Item getItem(int index) {
        return getSlot(index).getItem();
    }
    
    /**
     * Set the item in a specific slot.
     */
    public void setItem(int index, Item item) {
        getSlot(index).setItem(item);
    }
    
    /**
     * Try to add an item to the inventory.
     * Returns true if the item was fully added, false if partially or not added.
     */
    public boolean canAddItem(Item item) {
        if (item == null || item.isEmpty()) return true;
        
        // First try to add to existing stacks
        for (InventorySlot slot : slots) {
            if (slot.canAddItem(item)) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * Add an item to the inventory. Returns the amount that couldn't be added.
     */
    public int addItem(Item item) {
        if (item == null || item.isEmpty()) return 0;
        
        int remaining = item.getStackSize();
        
        // First try to add to existing stacks of the same type
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty() && slot.getItemType() == item.getItemType() && !slot.isFull()) {
                remaining = slot.addItem(new Item(item.getItemType(), remaining));
                if (remaining == 0) return 0;
            }
        }
        
        // Then try to add to empty slots
        for (InventorySlot slot : slots) {
            if (slot.isEmpty()) {
                remaining = slot.addItem(new Item(item.getItemType(), remaining));
                if (remaining == 0) return 0;
            }
        }
        
        return remaining;
    }
    
    /**
     * Remove a specific amount of an item type from the inventory.
     * Returns the amount that couldn't be removed.
     */
    public int removeItem(int itemType, int amount) {
        if (amount <= 0) return amount;
        
        int remaining = amount;
        
        // Remove from slots that contain this item type
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                remaining = slot.removeItem(remaining);
                if (remaining == 0) return 0;
            }
        }
        
        return remaining;
    }
    
    /**
     * Check if the inventory contains at least the specified amount of an item type.
     */
    public boolean contains(int itemType, int amount) {
        int count = 0;
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                count += slot.getCount();
                if (count >= amount) return true;
            }
        }
        return false;
    }
    
    /**
     * Get the total count of a specific item type in the inventory.
     */
    public int getCount(int itemType) {
        int count = 0;
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty() && slot.getItemType() == itemType) {
                count += slot.getCount();
            }
        }
        return count;
    }
    
    /**
     * Find the first slot containing the specified item type.
     * Returns -1 if not found.
     */
    public int findSlot(int itemType) {
        for (int i = 0; i < slots.length; i++) {
            if (!slots[i].isEmpty() && slots[i].getItemType() == itemType) {
                return i;
            }
        }
        return -1;
    }
    
    /**
     * Find the first empty slot.
     * Returns -1 if no empty slots available.
     */
    public int findEmptySlot() {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].isEmpty()) {
                return i;
            }
        }
        return -1;
    }
    
    /**
     * Swap items between two slots.
     */
    public void swapSlots(int slot1, int slot2) {
        if (slot1 < 0 || slot1 >= size || slot2 < 0 || slot2 >= size) {
            throw new IndexOutOfBoundsException("Slot index out of bounds");
        }
        slots[slot1].swapWith(slots[slot2]);
    }
    
    /**
     * Clear all slots in the inventory.
     */
    public void clear() {
        for (InventorySlot slot : slots) {
            slot.clear();
        }
    }
    
    /**
     * Get all non-empty items in the inventory.
     */
    public List<Item> getAllItems() {
        List<Item> items = new ArrayList<>();
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty()) {
                items.add(slot.getItem().copy());
            }
        }
        return items;
    }
    
    /**
     * Check if the inventory is empty.
     */
    public boolean isEmpty() {
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty()) {
                return false;
            }
        }
        return true;
    }
    
    /**
     * Get the number of occupied slots.
     */
    public int getOccupiedSlotCount() {
        int count = 0;
        for (InventorySlot slot : slots) {
            if (!slot.isEmpty()) {
                count++;
            }
        }
        return count;
    }
    
    /**
     * Get the number of empty slots.
     */
    public int getEmptySlotCount() {
        return size - getOccupiedSlotCount();
    }
}
