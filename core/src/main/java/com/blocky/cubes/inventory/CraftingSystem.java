package com.blocky.cubes.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Crafting system that manages recipes and crafting operations.
 */
public class CraftingSystem {
    private final List<CraftingRecipe> recipes;
    
    public CraftingSystem() {
        this.recipes = new ArrayList<>();
        initializeDefaultRecipes();
    }
    
    /**
     * Initialize the default crafting recipes.
     */
    private void initializeDefaultRecipes() {
        // Wooden tools
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_WOOD, Item.ITEM_WOOD},
            {Item.ITEM_WOOD, 0},
            {0, Item.ITEM_STICK}
        }, Item.ITEM_WOODEN_PICKAXE, 1));
        
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_WOOD, 0},
            {Item.ITEM_WOOD, Item.ITEM_STICK},
            {0, Item.ITEM_STICK}
        }, Item.ITEM_WOODEN_AXE, 1));
        
        addRecipe(new CraftingRecipe(new int[][]{
            {0, Item.ITEM_WOOD},
            {0, Item.ITEM_STICK},
            {0, Item.ITEM_STICK}
        }, Item.ITEM_WOODEN_SWORD, 1));
        
        // Sticks
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_WOOD},
            {Item.ITEM_WOOD}
        }, Item.ITEM_STICK, 2));
        
        // Crafting table
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_WOOD, Item.ITEM_WOOD},
            {Item.ITEM_WOOD, Item.ITEM_WOOD}
        }, Item.ITEM_CRAFTING_TABLE, 1));
        
        // Stone blocks (from cobblestone - using stone as placeholder)
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_STONE}
        }, Item.ITEM_STONE, 1));
        
        // Wood planks (from wood - using wood as both log and planks for simplicity)
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_WOOD}
        }, Item.ITEM_WOOD, 4));
        
        // Glass (from sand - smelting would be needed in real Minecraft)
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_SAND}
        }, Item.ITEM_GLASS, 1));
        
        // Snow blocks
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_SNOW, Item.ITEM_SNOW},
            {Item.ITEM_SNOW, Item.ITEM_SNOW}
        }, Item.ITEM_SNOW, 1));
        
        // Sandstone (from sand)
        addRecipe(new CraftingRecipe(new int[][]{
            {Item.ITEM_SAND, Item.ITEM_SAND},
            {Item.ITEM_SAND, Item.ITEM_SAND}
        }, Item.ITEM_SAND, 1));
    }
    
    /**
     * Add a new recipe to the crafting system.
     */
    public void addRecipe(CraftingRecipe recipe) {
        if (recipe != null) {
            recipes.add(recipe);
        }
    }
    
    /**
     * Get all available recipes.
     */
    public List<CraftingRecipe> getAllRecipes() {
        return new ArrayList<>(recipes);
    }
    
    /**
     * Find a recipe that matches the given crafting grid.
     */
    public CraftingRecipe findMatchingRecipe(Item[][] grid) {
        for (CraftingRecipe recipe : recipes) {
            if (recipe.matches(grid)) {
                return recipe;
            }
        }
        return null;
    }
    
    /**
     * Check if any recipe matches the given crafting grid.
     */
    public boolean hasMatchingRecipe(Item[][] grid) {
        return findMatchingRecipe(grid) != null;
    }
    
    /**
     * Get the result of crafting with the given grid.
     * Returns null if no recipe matches.
     */
    public Item getCraftingResult(Item[][] grid) {
        CraftingRecipe recipe = findMatchingRecipe(grid);
        return recipe != null ? recipe.getResult() : null;
    }
    
    /**
     * Craft an item from the given grid and return the result.
     * Also returns the items that should be consumed from the grid.
     */
    public CraftingResult craft(Item[][] grid) {
        CraftingRecipe recipe = findMatchingRecipe(grid);
        if (recipe == null) {
            return new CraftingResult(null, new java.util.HashMap<>());
        }
        
        Map<Integer, Integer> cost = recipe.calculateCost(grid);
        return new CraftingResult(recipe.getResult(), cost);
    }
    
    /**
     * Represents the result of a crafting operation.
     */
    public static class CraftingResult {
        private final Item result;
        private final Map<Integer, Integer> consumedItems;
        
        public CraftingResult(Item result, Map<Integer, Integer> consumedItems) {
            this.result = result;
            this.consumedItems = consumedItems != null ? consumedItems : new java.util.HashMap<>();
        }
        
        public Item getResult() {
            return result;
        }
        
        public Map<Integer, Integer> getConsumedItems() {
            return consumedItems;
        }
        
        public boolean isSuccess() {
            return result != null && !result.isEmpty();
        }
    }
    
    /**
     * Create a 3x3 crafting grid from inventory slots.
     */
    public static Item[][] createCraftingGrid(Inventory inventory, int[] slotIndices) {
        if (slotIndices.length != 9) {
            throw new IllegalArgumentException("Crafting grid requires exactly 9 slot indices");
        }
        
        Item[][] grid = new Item[3][3];
        for (int i = 0; i < 9; i++) {
            int row = i / 3;
            int col = i % 3;
            grid[row][col] = inventory.getItem(slotIndices[i]);
        }
        return grid;
    }
    
    /**
     * Apply crafting cost to inventory slots.
     */
    public static boolean applyCraftingCost(Inventory inventory, int[] slotIndices, Map<Integer, Integer> consumedItems) {
        if (slotIndices.length != 9) {
            return false;
        }
        
        // First check if we have enough items
        for (Map.Entry<Integer, Integer> entry : consumedItems.entrySet()) {
            int itemType = entry.getKey();
            int required = entry.getValue();
            
            int available = 0;
            for (int slotIndex : slotIndices) {
                Item item = inventory.getItem(slotIndex);
                if (!item.isEmpty() && item.getItemType() == itemType) {
                    available += item.getStackSize();
                }
            }
            
            if (available < required) {
                return false; // Not enough items
            }
        }
        
        // Apply the cost
        for (Map.Entry<Integer, Integer> entry : consumedItems.entrySet()) {
            int itemType = entry.getKey();
            int remaining = entry.getValue();
            
            for (int slotIndex : slotIndices) {
                if (remaining <= 0) break;
                
                Item item = inventory.getItem(slotIndex);
                if (!item.isEmpty() && item.getItemType() == itemType) {
                    int toRemove = Math.min(remaining, item.getStackSize());
                    inventory.getSlot(slotIndex).removeItem(toRemove);
                    remaining -= toRemove;
                }
            }
        }
        
        return true;
    }
}
