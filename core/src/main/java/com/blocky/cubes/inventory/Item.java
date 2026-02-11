package com.blocky.cubes.inventory;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Vector3;

/**
 * Base class for all items in the game.
 * This represents items that can be held in inventory, dropped, or used.
 */
public class Item {
    public static final int ITEM_NONE = 0;
    public static final int ITEM_DIRT = 1;
    public static final int ITEM_WOOD = 2;
    public static final int ITEM_GRASS = 3;
    public static final int ITEM_LIGHT_SOURCE = 4;
    public static final int ITEM_GLASS = 5;
    public static final int ITEM_SAND = 6;
    public static final int ITEM_SNOW = 7;
    public static final int ITEM_STICK = 8;
    public static final int ITEM_STONE = 9;
    public static final int ITEM_WOODEN_PICKAXE = 10;
    public static final int ITEM_WOODEN_AXE = 11;
    public static final int ITEM_WOODEN_SWORD = 12;
    public static final int ITEM_CRAFTING_TABLE = 13;
    public static final int ITEM_LEAVES = 14;

    private final int itemType;
    private int stackSize;
    private int maxStackSize;
    
    public Item(int itemType) {
        this.itemType = itemType;
        this.stackSize = 1;
        this.maxStackSize = getMaxStackSizeForType(itemType);
    }
    
    public Item(int itemType, int stackSize) {
        this.itemType = itemType;
        this.stackSize = Math.max(0, Math.min(stackSize, getMaxStackSizeForType(itemType)));
        this.maxStackSize = getMaxStackSizeForType(itemType);
    }
    
    /**
     * Get the maximum stack size for this item type.
     * Tools and weapons stack to 1, blocks stack to 64, items stack to 16.
     */
    private int getMaxStackSizeForType(int type) {
        switch (type) {
            case ITEM_WOODEN_PICKAXE:
            case ITEM_WOODEN_AXE:
            case ITEM_WOODEN_SWORD:
                return 1; // Tools don't stack
            case ITEM_STICK:
                return 16; // Items stack to 16
            default:
                return 64; // Blocks stack to 64
        }
    }
    
    public int getItemType() {
        return itemType;
    }
    
    public int getStackSize() {
        return stackSize;
    }
    
    public void setStackSize(int stackSize) {
        this.stackSize = Math.max(0, Math.min(stackSize, maxStackSize));
    }
    
    public int getMaxStackSize() {
        return maxStackSize;
    }
    
    public boolean isEmpty() {
        return itemType == ITEM_NONE || stackSize <= 0;
    }
    
    public boolean isFull() {
        return stackSize >= maxStackSize;
    }
    
    /**
     * Add items to this stack. Returns the amount that couldn't be added.
     */
    public int addStack(int amount) {
        if (isEmpty()) return amount;
        
        int spaceLeft = maxStackSize - stackSize;
        int toAdd = Math.min(amount, spaceLeft);
        stackSize += toAdd;
        return amount - toAdd;
    }
    
    /**
     * Remove items from this stack. Returns the amount that couldn't be removed.
     */
    public int removeStack(int amount) {
        if (isEmpty()) return amount;
        
        int toRemove = Math.min(amount, stackSize);
        stackSize -= toRemove;
        return amount - toRemove;
    }
    
    /**
     * Split this stack into two. Returns a new Item with the split amount.
     * This stack keeps the remainder.
     */
    public Item split(int amount) {
        if (isEmpty()) return new Item(ITEM_NONE);
        
        int toSplit = Math.min(amount, stackSize);
        stackSize -= toSplit;
        return new Item(itemType, toSplit);
    }
    
    /**
     * Get the display name for this item type.
     */
    public String getDisplayName() {
        switch (itemType) {
            case ITEM_NONE: return "Air";
            case ITEM_DIRT: return "Dirt";
            case ITEM_WOOD: return "Wood";
            case ITEM_GRASS: return "Grass";
            case ITEM_LIGHT_SOURCE: return "Light Source";
            case ITEM_GLASS: return "Glass";
            case ITEM_SAND: return "Sand";
            case ITEM_SNOW: return "Snow";
            case ITEM_STICK: return "Stick";
            case ITEM_STONE: return "Stone";
            case ITEM_WOODEN_PICKAXE: return "Wooden Pickaxe";
            case ITEM_WOODEN_AXE: return "Wooden Axe";
            case ITEM_WOODEN_SWORD: return "Wooden Sword";
            case ITEM_CRAFTING_TABLE: return "Crafting Table";
            case ITEM_LEAVES: return "Leaves";
            default: return "Unknown Item";
        }
    }
    
    /**
     * Get the texture coordinates for this item in the texture atlas.
     * Returns [u0, v0, u1, v1] for the item icon.
     */
    public float[] getTextureCoords(int tilesPerRow) {
        int tileX = 0;
        int tileY = 1; // Items are on the second row of the atlas
        
        switch (itemType) {
            case ITEM_DIRT: tileX = 0; break;
            case ITEM_WOOD: tileX = 1; break;
            case ITEM_GRASS: tileX = 2; break;
            case ITEM_LIGHT_SOURCE: tileX = 3; break;
            case ITEM_GLASS: tileX = 4; break;
            case ITEM_SAND: tileX = 5; break;
            case ITEM_SNOW: tileX = 6; break;
            case ITEM_STICK: tileX = 7; break;
            case ITEM_STONE: tileX = 8; break;
            case ITEM_WOODEN_PICKAXE: tileX = 9; break;
            case ITEM_WOODEN_AXE: tileX = 10; break;
            case ITEM_WOODEN_SWORD: tileX = 11; break;
            case ITEM_CRAFTING_TABLE: tileX = 12; break;
            // Leaves is transparent, might look odd on item texture row?
            // Reuse wood texture or specific leaves texture if available?
            // For now map to tileX=13 (hoping it exists or using placeholder)
            case ITEM_LEAVES: tileX = 11; tileY = 0; break; // Use BLOCK texture (row 0, col 11) for now
        }
        
        float tileSize = 1f / tilesPerRow;
        float u0 = tileX * tileSize;
        float u1 = u0 + tileSize;
        float v0 = tileY * tileSize;
        float v1 = v0 + tileSize;
        
        return new float[] {u0, v0, u1, v1};
    }
    
    /**
     * Check if this item can be used as a tool.
     */
    public boolean isTool() {
        return itemType == ITEM_WOODEN_PICKAXE || 
               itemType == ITEM_WOODEN_AXE || 
               itemType == ITEM_WOODEN_SWORD;
    }
    
    /**
     * Get the mining speed multiplier for this tool.
     */
    public float getMiningSpeed() {
        switch (itemType) {
            case ITEM_WOODEN_PICKAXE: return 2.0f;
            case ITEM_WOODEN_AXE: return 2.0f;
            default: return 1.0f;
        }
    }
    
    /**
     * Check if this item can place blocks.
     */
    public boolean canPlaceBlocks() {
        return itemType >= ITEM_DIRT && itemType <= ITEM_SNOW || itemType == ITEM_LEAVES;
    }
    
    /**
     * Get the corresponding block type for this item (if it can place blocks).
     */
    public int getBlockType() {
        if (!canPlaceBlocks()) return 0;
        
        // Map item types to block types (they're mostly the same)
        switch (itemType) {
            case ITEM_DIRT: return 1; // BLOCK_DIRT
            case ITEM_WOOD: return 2; // BLOCK_WOOD
            case ITEM_GRASS: return 5; // BLOCK_GRASS_TERRAIN
            case ITEM_LIGHT_SOURCE: return 4; // BLOCK_LIGHT_SOURCE
            case ITEM_GLASS: return 6; // BLOCK_GLASS
            case ITEM_SAND: return 7; // BLOCK_SAND
            case ITEM_SNOW: return 9; // BLOCK_SNOW
            case ITEM_LEAVES: return 3; // BLOCK_LEAVES
            default: return 0;
        }
    }
    
    /**
     * Create a copy of this item.
     */
    public Item copy() {
        return new Item(itemType, stackSize);
    }
    
    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        Item item = (Item) obj;
        return itemType == item.itemType && stackSize == item.stackSize;
    }
    
    @Override
    public int hashCode() {
        return 31 * itemType + stackSize;
    }
    
    @Override
    public String toString() {
        return getDisplayName() + " x" + stackSize;
    }
}
