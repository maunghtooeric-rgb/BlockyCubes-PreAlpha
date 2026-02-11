package com.blocky.cubes.inventory;

import java.util.Arrays;

/**
 * Represents a crafting recipe that can be crafted in the crafting system.
 */
public class CraftingRecipe {
    private final int[][] pattern;
    private final Item result;
    private final int resultCount;
    private final boolean shapeless;
    
    public CraftingRecipe(int[][] pattern, int resultItemType, int resultCount) {
        this(pattern, resultItemType, resultCount, false);
    }
    
    public CraftingRecipe(int[][] pattern, int resultItemType, int resultCount, boolean shapeless) {
        this.pattern = pattern;
        this.result = new Item(resultItemType, resultCount);
        this.resultCount = resultCount;
        this.shapeless = shapeless;
    }
    
    /**
     * Get the crafting pattern (3x3 grid, 0 = empty, other = item type).
     */
    public int[][] getPattern() {
        return pattern;
    }
    
    /**
     * Get the result item.
     */
    public Item getResult() {
        return result;
    }
    
    /**
     * Get the result count.
     */
    public int getResultCount() {
        return resultCount;
    }
    
    /**
     * Check if this recipe is shapeless (order doesn't matter).
     */
    public boolean isShapeless() {
        return shapeless;
    }
    
    /**
     * Check if the given crafting grid matches this recipe.
     */
    public boolean matches(Item[][] grid) {
        if (grid == null || grid.length != 3 || grid[0].length != 3) {
            return false;
        }
        
        if (shapeless) {
            return matchesShapeless(grid);
        } else {
            return matchesShaped(grid);
        }
    }
    
    /**
     * Check if the grid matches this shaped recipe.
     */
    private boolean matchesShaped(Item[][] grid) {
        // Try all possible positions of the pattern in the grid
        for (int offsetY = 0; offsetY <= 3 - pattern.length; offsetY++) {
            for (int offsetX = 0; offsetX <= 3 - pattern[0].length; offsetX++) {
                if (matchesAtPosition(grid, offsetX, offsetY)) {
                    return true;
                }
            }
        }
        return false;
    }
    
    /**
     * Check if the pattern matches at the given position in the grid.
     */
    private boolean matchesAtPosition(Item[][] grid, int offsetX, int offsetY) {
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                int patternY = y - offsetY;
                int patternX = x - offsetX;
                
                boolean patternHasItem = patternY >= 0 && patternY < pattern.length && 
                                       patternX >= 0 && patternX < pattern[0].length && 
                                       pattern[patternY][patternX] != 0;
                
                boolean gridHasItem = !grid[y][x].isEmpty();
                
                if (patternHasItem && !gridHasItem) {
                    return false; // Pattern expects item but grid is empty
                }
                
                if (!patternHasItem && gridHasItem) {
                    return false; // Pattern expects empty but grid has item
                }
                
                if (patternHasItem && gridHasItem) {
                    if (pattern[patternY][patternX] != grid[y][x].getItemType()) {
                        return false; // Different item types
                    }
                }
            }
        }
        return true;
    }
    
    /**
     * Check if the grid matches this shapeless recipe.
     */
    private boolean matchesShapeless(Item[][] grid) {
        // Count items in pattern
        java.util.Map<Integer, Integer> patternItems = new java.util.HashMap<>();
        for (int[] row : pattern) {
            for (int item : row) {
                if (item != 0) {
                    patternItems.put(item, patternItems.getOrDefault(item, 0) + 1);
                }
            }
        }
        
        // Count items in grid
        java.util.Map<Integer, Integer> gridItems = new java.util.HashMap<>();
        for (Item[] row : grid) {
            for (Item item : row) {
                if (!item.isEmpty()) {
                    gridItems.put(item.getItemType(), gridItems.getOrDefault(item.getItemType(), 0) + 1);
                }
            }
        }
        
        // Compare the counts
        return patternItems.equals(gridItems);
    }
    
    /**
     * Calculate the cost of crafting this recipe from the given grid.
     * Returns an array of item types and amounts that will be consumed.
     */
    public java.util.Map<Integer, Integer> calculateCost(Item[][] grid) {
        if (!matches(grid)) {
            return new java.util.HashMap<>();
        }
        
        java.util.Map<Integer, Integer> cost = new java.util.HashMap<>();
        
        if (shapeless) {
            // For shapeless recipes, consume one of each required item
            for (int[] row : pattern) {
                for (int item : row) {
                    if (item != 0) {
                        cost.put(item, cost.getOrDefault(item, 0) + 1);
                    }
                }
            }
        } else {
            // For shaped recipes, consume items from the matching position
            for (int offsetY = 0; offsetY <= 3 - pattern.length; offsetY++) {
                for (int offsetX = 0; offsetX <= 3 - pattern[0].length; offsetX++) {
                    if (matchesAtPosition(grid, offsetX, offsetY)) {
                        for (int y = 0; y < 3; y++) {
                            for (int x = 0; x < 3; x++) {
                                int patternY = y - offsetY;
                                int patternX = x - offsetX;
                                
                                if (patternY >= 0 && patternY < pattern.length && 
                                    patternX >= 0 && patternX < pattern[0].length && 
                                    pattern[patternY][patternX] != 0) {
                                    cost.put(grid[y][x].getItemType(), cost.getOrDefault(grid[y][x].getItemType(), 0) + 1);
                                }
                            }
                        }
                        return cost;
                    }
                }
            }
        }
        
        return cost;
    }
    
    @Override
    public String toString() {
        return "CraftingRecipe{" +
                "result=" + result +
                ", shapeless=" + shapeless +
                '}';
    }
}
