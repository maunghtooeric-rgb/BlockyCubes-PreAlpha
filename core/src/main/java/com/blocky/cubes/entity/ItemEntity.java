package com.blocky.cubes.entity;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import java.util.HashMap;
import java.util.Map;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.blocky.cubes.inventory.Item;
import com.blocky.cubes.world.BlockWorld;
import com.blocky.cubes.world.ChunkManager;

/**
 * Entity representing a dropped item in the world.
 */
public class ItemEntity extends Entity {

    private static final float ITEM_SIZE = 0.25f;
    private static final float PICKUP_DISTANCE = 1.5f;
    private static final float MAGNET_DISTANCE = 0.5f;
    private static final float MAGNET_SPEED = 8f;
    private static final float LIFETIME_SECONDS = 5 * 60f; // 5 minutes

    private final Item item;
    private final float blockSize;
    private float lifetime;
    private float bounceHeight;
    private float bounceTime;
    private boolean canPickup;
    private int pickupDelay;

    public ItemEntity(
        ChunkManager world,
        float x,
        float y,
        float z,
        Item item,
        float blockSize
    ) {
        super(world, blockSize);
        this.item = item;
        this.blockSize = blockSize;
        this.position.set(x, y, z);
        this.lifetime = 0f;
        this.bounceHeight = 0.3f;
        this.bounceTime = 0f;
        this.canPickup = false;
        this.pickupDelay = 40; // 2 seconds at 20 FPS
        
        // Set physics properties for small items
        this.width = 0.25f;  // Small width for item
        this.height = 0.25f; // Small height for item
        this.depth = 0.25f;  // Small depth for item
        this.gravity = -20f; // Reduced gravity for gentler fall
        this.friction = 0.8f; // More friction to stop quickly
        this.maxFallSpeed = -40f; // Slower max fall speed
    }

    public Item getItem() {
        return item;
    }

    public boolean canPickup() {
        return canPickup && !item.isEmpty();
    }

    @Override
    public void updateLogic(float delta) {
        // Item entities don't have complex logic, just handle lifetime and pickup delay
        lifetime += delta;
        bounceTime += delta * 2f;

        if (pickupDelay > 0) {
            pickupDelay--;
            if (pickupDelay == 0) {
                canPickup = true;
            }
        }
    }

    @Override
    public void update(float deltaTime, Vector3 playerPos) {
        super.update(deltaTime, playerPos);

        // Magnet effect when player is close
        if (canPickup && playerPos != null) {
            float distance = position.dst(playerPos);
            if (distance < MAGNET_DISTANCE) {
                // Pull item towards player
                Vector3 direction = new Vector3();
                direction.set(playerPos).sub(position).nor();
                direction.scl(MAGNET_SPEED * deltaTime);
                position.add(direction);
            }
        }
    }

    /**
     * Check if this item entity should be picked up by the player.
     */
    public boolean shouldPickup(Vector3 playerPos) {
        if (!canPickup || playerPos == null) {
            return false;
        }

        float distance = position.dst(playerPos);
        return distance < PICKUP_DISTANCE;
    }

    /**
     * Check if this item entity has expired.
     */
    public boolean isExpired() {
        return lifetime >= LIFETIME_SECONDS;
    }

    /**
     * Get the remaining lifetime as a percentage (0-1).
     */
    public float getLifetimePercent() {
        return Math.min(1f, lifetime / LIFETIME_SECONDS);
    }

    public ModelInstance createModelInstance(Texture atlas, int tilesPerRow) {
        if (item.isEmpty()) {
            return null;
        }

        ModelBuilder builder = new ModelBuilder();
        com.badlogic.gdx.graphics.g3d.Material material =
            new com.badlogic.gdx.graphics.g3d.Material(
                TextureAttribute.createDiffuse(atlas),
                ColorAttribute.createDiffuse(Color.WHITE)
            );

        // Get texture coordinates for the item
        float[] uv = item.getTextureCoords(tilesPerRow);
        float tileSize = 1f / tilesPerRow;

        // Create a small cube for the item
        Model model = builder.createBox(
            ITEM_SIZE * blockSize,
            ITEM_SIZE * blockSize,
            ITEM_SIZE * blockSize,
            material,
            VertexAttributes.Usage.Position |
                VertexAttributes.Usage.Normal |
                VertexAttributes.Usage.TextureCoordinates
        );

        ModelInstance instance = new ModelInstance(model);
        instance.transform.setToTranslation(position);

        // Add floating animation
        float floatOffset =
            (float) Math.sin(bounceTime) * bounceHeight * blockSize;
        instance.transform.translate(0, floatOffset, 0);

        // Rotate the item
        instance.transform.rotate(0, 1, 0, bounceTime * 50f);

        return instance;
    }

    private static final Map<Integer, Model> cachedModels = new HashMap<>();
    private static Texture atlas;

    public static void setAtlas(Texture texture) {
        atlas = texture;
        cachedModels.clear(); // Clear cache when atlas is set/changed to ensure correct UVs
    }

    @Override
    public void render(ModelBatch batch, Environment environment) {
        if (item == null || item.isEmpty()) {
            return;
        }

        int type = item.getItemType();
        Model model = cachedModels.get(type);

        // Create model for this type if it doesn't exist
        if (model == null && atlas != null) {
            ModelBuilder builder = new ModelBuilder();
            builder.begin();

            com.badlogic.gdx.graphics.g3d.Material material =
                new com.badlogic.gdx.graphics.g3d.Material(
                    TextureAttribute.createDiffuse(atlas),
                    ColorAttribute.createDiffuse(Color.WHITE)
                );

            MeshPartBuilder mpb = builder.part(
                "item",
                GL20.GL_TRIANGLES,
                VertexAttributes.Usage.Position |
                    VertexAttributes.Usage.Normal |
                    VertexAttributes.Usage.TextureCoordinates,
                material
            );

            // Get texture coordinates for the item
            // Using 16 tiles per row as defined in Main.java
            float[] uv = getCorrectUV(type);
            mpb.setUVRange(uv[0], uv[1], uv[2], uv[3]);

            float s = ITEM_SIZE * blockSize;
            mpb.box(s, s, s);

            model = builder.end();
            cachedModels.put(type, model);
        }

        if (model != null) {
            ModelInstance instance = new ModelInstance(model);
            
            // Apply position and floating animation
            instance.transform.setToTranslation(position);
            float floatOffset = (float) Math.sin(bounceTime) * bounceHeight * 0.2f * blockSize;
            instance.transform.translate(0, floatOffset, 0);
            
            // Rotate the item for better visibility
            instance.transform.rotate(Vector3.Y, bounceTime * 45f);

            batch.render(instance, environment);
        }
    }

    /**
     * Get correct UV coordinates for item entities, matching the block atlas positions.
     * Block textures are on row 0, matching BlockWorld.getUVForBlock().
     * Tool/item icons are on row 1.
     */
    private float[] getCorrectUV(int itemType) {
        int tileX = 0;
        int tileY = 0; // Default to block row (row 0)

        // Mapping based on BlockWorld.getUVForBlock() for blocks
        switch (itemType) {
            case Item.ITEM_DIRT: 
                tileX = 0; // BLOCK_DIRT uses tileX = 0
                break;
            case Item.ITEM_WOOD: 
                tileX = 1; // BLOCK_WOOD uses tileX = 1
                break;
            case Item.ITEM_GRASS: 
                tileX = 3; // BLOCK_GRASS_TERRAIN uses tileX = 3
                break;
            case Item.ITEM_GLASS: 
                tileX = 4; // BLOCK_GLASS uses tileX = 4
                break;
            case Item.ITEM_SAND: 
                tileX = 5; // BLOCK_SAND uses tileX = 5
                break;
            case Item.ITEM_SNOW: 
                tileX = 10; // BLOCK_SNOW uses tileX = 10
                break;
            case Item.ITEM_LEAVES: 
                tileX = 11; // BLOCK_LEAVES uses tileX = 11
                break;
            case Item.ITEM_LIGHT_SOURCE:
                // Light sources are at (1,3) in this atlas
                tileX = 1; 
                tileY = 3;
                break;
            case Item.ITEM_CRAFTING_TABLE:
                tileX = 12; // Crafting table slot
                break;
            // Tool/item icons are on row 1
            case Item.ITEM_STICK: 
                tileX = 7; tileY = 1; 
                break;
            case Item.ITEM_STONE: 
                tileX = 8; tileY = 1; 
                break;
            case Item.ITEM_WOODEN_PICKAXE: 
                tileX = 9; tileY = 1; 
                break;
            case Item.ITEM_WOODEN_AXE: 
                tileX = 10; tileY = 1; 
                break;
            case Item.ITEM_WOODEN_SWORD: 
                tileX = 11; tileY = 1; 
                break;
            default:
                // Fallback: use the item's own texture coords
                return item.getTextureCoords(16);
        }

        float tileSize = 1f / 16f;
        float u0 = tileX * tileSize;
        float u1 = u0 + tileSize;
        float v0 = tileY * tileSize;
        float v1 = v0 + tileSize;

        return new float[] {u0, v0, u1, v1};
    }

    /**
     * Override onHit to make items immune to damage and physics impulses.
     */
    @Override
    public void onHit(Vector3 hitDirection, float knockbackStrength, int damage) {
        // Items are immune to damage and knockback
    }

    /**
     * Get a color for the item based on its type (temporary solution for visibility).
     */
    private Color getItemColor() {
        if (item == null) return Color.WHITE;
        
        switch (item.getItemType()) {
            case Item.ITEM_DIRT: return new Color(0.6f, 0.4f, 0.2f, 1f); // Brown
            case Item.ITEM_WOOD: return new Color(0.5f, 0.3f, 0.1f, 1f); // Dark brown
            case Item.ITEM_GLASS: return new Color(0.8f, 0.9f, 1.0f, 0.7f); // Light blue
            case Item.ITEM_SAND: return new Color(0.9f, 0.8f, 0.6f, 1f); // Tan
            case Item.ITEM_SNOW: return Color.WHITE; // White
            case Item.ITEM_LIGHT_SOURCE: return new Color(1.0f, 1.0f, 0.0f, 1f); // Yellow
            case Item.ITEM_GRASS: return new Color(0.2f, 0.6f, 0.2f, 1f); // Green
            case Item.ITEM_LEAVES: return new Color(0.1f, 0.5f, 0.1f, 1f); // Dark Green
            case Item.ITEM_CRAFTING_TABLE: return new Color(0.4f, 0.3f, 0.2f, 1f); // Dark brown
            default: return Color.MAGENTA; // Magenta for unknown items
        }
    }

    public BoundingBox getBoundingBox() {
        float halfSize = ITEM_SIZE * blockSize * 0.5f;
        return new BoundingBox(
            new Vector3(
                position.x - halfSize,
                position.y - halfSize,
                position.z - halfSize
            ),
            new Vector3(
                position.x + halfSize,
                position.y + halfSize,
                position.z + halfSize
            )
        );
    }

    /**
     * Create an item entity from a block type.
     */
    public static ItemEntity fromBlock(
        ChunkManager world,
        int blockType,
        float x,
        float y,
        float z,
        float blockSize
    ) {
        int itemType = blockTypeToItemType(blockType);
        if (itemType == Item.ITEM_NONE) {
            return null;
        }

        Item item = new Item(itemType);
        return new ItemEntity(world, x, y, z, item, blockSize);
    }

    /**
     * Convert block type to item type.
     */
    private static int blockTypeToItemType(int blockType) {
        switch (blockType) {
            case BlockWorld.BLOCK_DIRT:
                return Item.ITEM_DIRT;
            case BlockWorld.BLOCK_WOOD:
                return Item.ITEM_WOOD;
            case BlockWorld.BLOCK_GLASS:
                return Item.ITEM_GLASS;
            case BlockWorld.BLOCK_SAND:
                return Item.ITEM_SAND;
            case BlockWorld.BLOCK_SNOW:
                return Item.ITEM_SNOW;
            case BlockWorld.BLOCK_LIGHT_SOURCE:
                return Item.ITEM_LIGHT_SOURCE;
            case BlockWorld.BLOCK_GRASS_TERRAIN:
                return Item.ITEM_GRASS;
            case BlockWorld.BLOCK_LEAVES:
                return Item.ITEM_LEAVES;
            case BlockWorld.BLOCK_BED_HEAD:
            case BlockWorld.BLOCK_BED_FOOT:
                return Item.ITEM_CRAFTING_TABLE; // Use crafting table as placeholder for bed
            default:
                return Item.ITEM_NONE;
        }
    }

    @Override
    public String toString() {
        return (
            "ItemEntity{" +
            "item=" +
            item +
            ", position=" +
            position +
            ", lifetime=" +
            lifetime +
            '}'
        );
    }
}
