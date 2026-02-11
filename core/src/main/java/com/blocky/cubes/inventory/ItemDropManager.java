package com.blocky.cubes.inventory;

import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.entity.ItemEntity;
import com.blocky.cubes.entity.EntityManager;
import com.blocky.cubes.world.BlockWorld;

import java.util.ArrayList;
import java.util.List;

/**
 * Manages item drops and pickups in the game world.
 */
public class ItemDropManager {
    private final EntityManager entityManager;
    private final float blockSize;
    
    public ItemDropManager(EntityManager entityManager, float blockSize) {
        this.entityManager = entityManager;
        this.blockSize = blockSize;
    }
    
    /**
     * Drop an item at the specified world position.
     */
    public void dropItem(Item item, float x, float y, float z) {
        if (item == null || item.isEmpty()) {
            return;
        }
        
        // Drop the item with some random offset to prevent stacking
        float offsetX = (float) (Math.random() - 0.5f) * blockSize * 0.5f;
        float offsetZ = (float) (Math.random() - 0.5f) * blockSize * 0.5f;
        
        ItemEntity itemEntity = new ItemEntity(entityManager.getWorld(), 
            x + offsetX, 
            y + blockSize * 0.5f, 
            z + offsetZ, 
            item, 
            blockSize
        );
        
        entityManager.addItemEntity(itemEntity);
    }
    
    /**
     * Drop an item at the specified block position.
     */
    public void dropItemAtBlock(Item item, int blockX, int blockY, int blockZ) {
        float worldX = blockX * blockSize + blockSize * 0.5f;
        float worldY = blockY * blockSize + blockSize * 0.5f;
        float worldZ = blockZ * blockSize + blockSize * 0.5f;
        
        dropItem(item, worldX, worldY, worldZ);
    }
    
    /**
     * Drop items when a block is broken.
     */
    public void dropBlockBreak(int blockType, int blockX, int blockY, int blockZ) {
        // Create item entity from block
        ItemEntity itemEntity = ItemEntity.fromBlock(entityManager.getWorld(), blockType, 
            blockX * blockSize + blockSize * 0.5f,
            blockY * blockSize + blockSize * 0.5f,
            blockZ * blockSize + blockSize * 0.5f,
            blockSize
        );
        
        if (itemEntity != null) {
            System.out.println("DEBUG: Spawning item entity at (" + 
                (blockX * blockSize + blockSize * 0.5f) + ", " + 
                (blockY * blockSize + blockSize * 0.5f) + ", " + 
                (blockZ * blockSize + blockSize * 0.5f) + ") for block type " + blockType);
            entityManager.addItemEntity(itemEntity);
        } else {
            System.out.println("DEBUG: No item entity created for block type " + blockType);
        }
    }
    
    /**
     * Drop multiple items (split into stacks if necessary).
     */
    public void dropItems(List<Item> items, float x, float y, float z) {
        for (Item item : items) {
            if (item != null && !item.isEmpty()) {
                // Split large stacks into multiple drops
                int remaining = item.getStackSize();
                int maxStackSize = item.getMaxStackSize();
                
                while (remaining > 0) {
                    int stackSize = Math.min(remaining, maxStackSize);
                    Item dropItem = new Item(item.getItemType(), stackSize);
                    dropItem(dropItem, x, y, z);
                    remaining -= stackSize;
                }
            }
        }
    }
    
    /**
     * Drop the player's current selected item.
     */
    public void dropSelectedItem(Item selectedItem, Vector3 playerPos) {
        if (selectedItem == null || selectedItem.isEmpty()) {
            return;
        }
        
        // Drop one item from the stack
        Item dropItem = new Item(selectedItem.getItemType(), 1);
        dropItem(dropItem, playerPos.x, playerPos.y, playerPos.z);
    }
    
    /**
     * Drop the entire stack of the selected item.
     */
    public void dropSelectedStack(Item selectedItem, Vector3 playerPos) {
        if (selectedItem == null || selectedItem.isEmpty()) {
            return;
        }
        
        dropItem(selectedItem, playerPos.x, playerPos.y, playerPos.z);
    }
    
    /**
     * Check for item pickups and add them to the inventory.
     * Returns a list of items that were picked up.
     */
    public List<Item> checkPickups(Inventory inventory, Vector3 playerPos) {
        List<Item> pickedUpItems = new ArrayList<>();
        List<ItemEntity> itemEntities = entityManager.getItemEntities();
        
        for (int i = itemEntities.size() - 1; i >= 0; i--) {
            ItemEntity itemEntity = itemEntities.get(i);
            
            // Check if item can be picked up and is close enough
            if (itemEntity.shouldPickup(playerPos)) {
                Item item = itemEntity.getItem();
                
                // Try to add to inventory
                int remaining = inventory.addItem(item);
                
                if (remaining == 0) {
                    // Successfully picked up all items
                    pickedUpItems.add(item);
                    entityManager.removeItemEntity(itemEntity);
                } else if (remaining < item.getStackSize()) {
                    // Partially picked up
                    int pickedUp = item.getStackSize() - remaining;
                    Item pickedUpItem = new Item(item.getItemType(), pickedUp);
                    pickedUpItems.add(pickedUpItem);
                    
                    // Update the item entity with remaining items
                    itemEntity.getItem().removeStack(pickedUp);
                    
                    // Remove if empty
                    if (itemEntity.getItem().isEmpty()) {
                        entityManager.removeItemEntity(itemEntity);
                    }
                }
                // If remaining == item.getStackSize(), couldn't pick up any items
            }
        }
        
        return pickedUpItems;
    }
    
    /**
     * Check for item pickups specifically for the hotbar.
     */
    public List<Item> checkPickups(Hotbar hotbar, Vector3 playerPos) {
        List<Item> pickedUpItems = new ArrayList<>();
        List<ItemEntity> itemEntities = entityManager.getItemEntities();
        
        for (int i = itemEntities.size() - 1; i >= 0; i--) {
            ItemEntity itemEntity = itemEntities.get(i);
            
            if (itemEntity.shouldPickup(playerPos)) {
                Item item = itemEntity.getItem();
                
                // Try to add to hotbar first
                int remaining = hotbar.addItem(item);
                
                if (remaining == 0) {
                    pickedUpItems.add(item);
                    entityManager.removeItemEntity(itemEntity);
                } else if (remaining < item.getStackSize()) {
                    int pickedUp = item.getStackSize() - remaining;
                    Item pickedUpItem = new Item(item.getItemType(), pickedUp);
                    pickedUpItems.add(pickedUpItem);
                    
                    itemEntity.getItem().removeStack(pickedUp);
                    if (itemEntity.getItem().isEmpty()) {
                        entityManager.removeItemEntity(itemEntity);
                    }
                }
            }
        }
        
        return pickedUpItems;
    }
    
    /**
     * Remove expired item entities.
     */
    public void removeExpiredItems() {
        List<ItemEntity> itemEntities = entityManager.getItemEntities();
        
        for (int i = itemEntities.size() - 1; i >= 0; i--) {
            ItemEntity itemEntity = itemEntities.get(i);
            if (itemEntity.isExpired()) {
                entityManager.removeItemEntity(itemEntity);
            }
        }
    }
    
    /**
     * Get all item entities in range of the player.
     */
    public List<ItemEntity> getNearbyItems(Vector3 playerPos, float range) {
        List<ItemEntity> nearbyItems = new ArrayList<>();
        List<ItemEntity> itemEntities = entityManager.getItemEntities();
        
        for (ItemEntity itemEntity : itemEntities) {
            Vector3 entityPos = itemEntity.getPosition();
            if (entityPos.dst(playerPos) <= range) {
                nearbyItems.add(itemEntity);
            }
        }
        
        return nearbyItems;
    }
}
