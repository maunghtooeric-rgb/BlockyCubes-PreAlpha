package com.blocky.cubes;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.input.GestureDetector;
import com.badlogic.gdx.input.GestureDetector.GestureAdapter;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttributes;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g3d.Environment;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelBatch;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute;
import com.badlogic.gdx.graphics.g3d.utils.AnimationController;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;
import com.badlogic.gdx.utils.Array;
import com.blocky.cubes.entity.ArcherEntity;
import com.blocky.cubes.entity.BedEntity;
import com.blocky.cubes.entity.Entity;
import com.blocky.cubes.entity.EntityManager;
import com.blocky.cubes.entity.ItemEntity;
import com.blocky.cubes.entity.ZombieEntity;
import com.blocky.cubes.inventory.Inventory;
import com.blocky.cubes.inventory.InventorySlot;
import com.blocky.cubes.inventory.Item;
import com.blocky.cubes.inventory.ItemDropManager;
import com.blocky.cubes.inventory.Hotbar;
import com.blocky.cubes.network.NetworkManager;
import com.blocky.cubes.network.RemotePlayer;
import com.blocky.cubes.network.UPnPManager;
import com.blocky.cubes.render.FastCloudRenderer;
import com.blocky.cubes.render.FoggedEntityShaderProvider;
import com.blocky.cubes.render.SkyRenderer;
import com.blocky.cubes.render.UnlitShaderProvider;
import com.blocky.cubes.ui.InventoryRenderer;
import com.blocky.cubes.ui.MainMenu;
import com.blocky.cubes.ui.MultiplayerMenu;
import com.blocky.cubes.ui.PauseMenu;
import com.blocky.cubes.ui.SeedResetMenu;
import com.blocky.cubes.ui.SplashScreen;
import com.blocky.cubes.ui.MobileUI;
import com.blocky.cubes.world.BedManager;
import com.blocky.cubes.world.Biome;
import com.blocky.cubes.world.BlockHit;
import com.blocky.cubes.world.BlockRaycaster;
import com.blocky.cubes.world.BlockWorld;
import com.blocky.cubes.world.ChunkManager;
import com.blocky.cubes.world.WeatherManager;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.blocky.cubes.world.WorldSaveManager;
import java.util.HashMap;
import java.util.Map;
import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.loaders.gltf.GLTFLoader;
import net.mgsx.gltf.scene3d.scene.SceneAsset;
import net.mgsx.gltf.scene3d.scene.SceneAsset;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class Main extends ApplicationAdapter {

    public PerspectiveCamera cam;
    private com.badlogic.gdx.graphics.OrthographicCamera hudCam;
    private com.badlogic.gdx.utils.viewport.Viewport hudViewport;
    public ModelBatch modelBatch;
    public ModelBatch entityBatch; // Separate batch for entities (no custom shader)
    public Array<ModelInstance> chunkInstances;
    public Environment environment;
    public ChunkManager world;
    public BlockRaycaster raycaster;
    public Texture atlas;
    private UnlitShaderProvider shaderProvider;
    private FoggedEntityShaderProvider entityShaderProvider;
    private SkyRenderer skyRenderer;
    private FastCloudRenderer cloudRenderer;
    private EntityManager entityManager;
    private BedManager bedManager;
    private ItemDropManager itemDropManager;
    private Hotbar hotbar;
    private SpriteBatch spriteBatch;
    private BitmapFont font;
    private Texture heartTexture;
    private Texture slotTexture; // For hotbar slots
    private int selectedBlockType = BlockWorld.BLOCK_DIRT;
    private float blockSize = 5f;
    private int chunkX = 16,
        chunkY = 256,
        chunkZ = 16; // 16x256x16 chunks (256 block height limit for placement)
    private long worldSeed = 123L; // World generation seed
    private float yaw = -45f; // horizontal angle in degrees
    private float pitch = -20f; // vertical angle in degrees
    private float moveSpeed = 20f; // units per second
    private float gravity = -100f;
    private float jumpStrength = 43.5f;
    private float playerWidth = 0.6f * blockSize;
    private float playerHeight = 1.8f * blockSize;
    private float playerDepth = 0.6f * blockSize;
    private float eyeHeight = 1.6f * blockSize;
    private float mouseSensitivity = 0.15f;
    private final Vector3 forward = new Vector3();
    private final Vector3 right = new Vector3();
    private final Vector3 playerPos = new Vector3();
    private final Vector3 velocity = new Vector3();
    private Color fogColor = new Color(0.7f, 0.7f, 0.75f, 1.0f); // Not final anymore
    private boolean onGround = false;
    private int renderDistance = 9; // Increased for better view
    private float timeOfDay = 0.001f; // 0..1, 0.25 ~= noon
    private float dayLengthSeconds = 508f;
    private float timeSyncTimer = 0f;
    private boolean vSyncEnabled = true;

    // Block Breaking
    private int breakingBlockX, breakingBlockY, breakingBlockZ;
    private float currentBreakTime = 0f;
    private float currentBlockHardness = 0f;
    private boolean isBreaking = false;
    private ShapeRenderer shapeRenderer;

    // Multiplayer
    private NetworkManager networkManager;
    private UPnPManager upnpManager;
    private MultiplayerMenu multiplayerMenu;
    private PauseMenu pauseMenu;
    private SeedResetMenu seedResetMenu;
    private final Map<Integer, RemotePlayer> remotePlayers = new HashMap<>();

    // Pause state
    private boolean gamePaused = false;

    // Inventory System
    private Texture inventoryImage;
    private boolean inventoryOpen = false;
    private Inventory playerInventory;
    private InventoryRenderer inventoryRenderer;
    private Item cursorItem; // Item currently held by mouse cursor

    /**
     * Pause the game and show pause menu.
     */
    private void pauseGame() {
        gamePaused = true;
        pauseMenu.open();
        Gdx.input.setCursorCatched(false); // Show cursor when paused
    }

    /**
     * Resume the game from pause.
     */
    private void resumeGame() {
        gamePaused = false;
        pauseMenu.close();
        Gdx.input.setCursorCatched(true); // Hide cursor when playing
    }

    // Save/Load
    private WorldSaveManager.WorldData pendingSaveData = null; // Save data to apply after world load

    private WeatherManager weatherManager;
    private SoundManager soundManager;
    private String currentWalkingSound = null;
    private int framesSinceStart = 0;
    private static final int FRAMES_BEFORE_LOAD = 10; // Wait for chunks to generate
    
    // Menu music volume control
    private float menuMusicVolume = 0.7f; // Default menu music volume (0.0 to 1.0)

    // First-Person Hand & Item Rendering
    private PerspectiveCamera handCam;
    private ModelBatch handBatch;
    private SceneAsset handAsset;
    private ModelInstance handInstance;
    private AnimationController handAnimation;
    private ModelInstance heldBlockInstance;
    private int lastHeldBlockType = -1;
    private float handBobTime = 0f;
    private boolean isHandMode = true; // True = Hand visible, False = Block visible

    // Debug variables
    private boolean debugFlyMode = false;
    private float archerSpawnCooldown = 0f;
    private static final float ARCHER_SPAWN_COOLDOWN_TIME = 1f; // 1 second cooldown

    // View Bobbing
    private float walkDistance = 0f;

    // Player Health
    private static final int PLAYER_MAX_HEALTH = 10;
    private int playerHealth = PLAYER_MAX_HEALTH;
    private float lastFallStartY = 0f;
    private boolean wasFalling = false;
    private static final float FALL_DAMAGE_THRESHOLD = 3f; // Blocks before taking damage

    // Game State
    private enum GameState {
        SPLASH,
        MENU,
        PLAYING,
    }

    private GameState gameState = GameState.SPLASH;
    private MainMenu mainMenu;
    private SplashScreen splashScreen;
    private MobileUI mobileUI;
    private InputMultiplexer inputMultiplexer;
    private Skin uiSkin;
    private boolean isMobile;
    private boolean forceMobileUI = false; // Debug variable to show mobile UI on desktop

    @Override
    public void create() {


        // Initialize hotbar system (create simple inventory for pickups)
        playerInventory = new Inventory(36); // 36 slot inventory
        hotbar = new Hotbar(playerInventory);

        // Populate hotbar with initial blocks (legacy behavior)
        hotbar.addItem(new Item(Item.ITEM_DIRT, 64));
        hotbar.addItem(new Item(Item.ITEM_WOOD, 64));
        hotbar.addItem(new Item(Item.ITEM_LEAVES, 64));
        hotbar.addItem(new Item(Item.ITEM_LIGHT_SOURCE, 64));
        hotbar.addItem(new Item(Item.ITEM_GLASS, 64));
        hotbar.addItem(new Item(Item.ITEM_GRASS, 64));
        hotbar.addItem(new Item(Item.ITEM_SAND, 64));
        hotbar.addItem(new Item(Item.ITEM_SNOW, 64));
        hotbar.addItem(new Item(Item.ITEM_CRAFTING_TABLE, 64));
        // Initialize Sound Manager
        soundManager = new SoundManager();

        // Initialize basic graphics resources first
        spriteBatch = new SpriteBatch();
        shapeRenderer = new ShapeRenderer();
        font = new BitmapFont();

        // Initialize HUD camera and viewport for consistent 2D rendering
        hudCam = new com.badlogic.gdx.graphics.OrthographicCamera();
        hudViewport = new com.badlogic.gdx.utils.viewport.ScreenViewport(hudCam);
        hudViewport.apply(true);

        // Initialize Splash Screen
        splashScreen = new SplashScreen(font);
        splashScreen.setListener(
            new SplashScreen.SplashListener() {
                @Override
                public void onSplashComplete() {
                    // Transition to main menu after splash completes
                    gameState = GameState.MENU;
                    mainMenu.setVisible(true);
                    // Start menu music when entering main menu
                    if (soundManager != null) {
                        soundManager.startLoop("menu1.wav", menuMusicVolume);
                    }
                }
            }
        );
        splashScreen.setVisible(true);

        // Initialize Main Menu (but keep it hidden initially)
        mainMenu = new MainMenu(font);
        mainMenu.setVisible(false);
        mainMenu.setListener(
            new MainMenu.MenuListener() {
                @Override
                public void onLoadWorld() {
                    // Generate or load singleplayer world
                    startSinglePlayer();
                }

                @Override
                public void onJoinFriends() {
                    // Show multiplayer menu. World will be initialized when hosting or joining.
                    multiplayerMenu.show();
                }

                @Override
                public void onSettings(float fov) {
                    if (cam != null) {
                        cam.fieldOfView = fov;
                        cam.update();
                    }
                }

                @Override
                public void onExit() {
                    Gdx.app.exit();
                }
            }
        );

        // Show cursor for menu
        Gdx.input.setCursorCatched(false);

        // Initialize other menus
        multiplayerMenu = new MultiplayerMenu(font);

        // Initialize networking EARLY so it's ready for menu
        networkManager = new NetworkManager();
        upnpManager = new UPnPManager();
        setupNetworkListeners();

        setupMultiplayerMenu();

        // Initialize pause menu
        pauseMenu = new PauseMenu(font);
        setupPauseMenu();

        // Initialize seed reset menu
        seedResetMenu = new SeedResetMenu(font);
        setupSeedResetMenu();

        isMobile = Gdx.app.getType() == Application.ApplicationType.Android || Gdx.app.getType() == Application.ApplicationType.iOS;
        
        // Load default skin for MobileUI
        try {
            uiSkin = new Skin(Gdx.files.internal("ui/uiskin.json"));
        } catch (Exception e) {
            Gdx.app.error("Main", "Failed to load uiskin.json: " + e.getMessage());
        }

        // Initialize mobile UI features (always initialized so they can be toggled on desktop)
        if (uiSkin != null) {
            mobileUI = new MobileUI(uiSkin);
        }

        inputMultiplexer = new InputMultiplexer();
        if (mobileUI != null) {
            inputMultiplexer.addProcessor(mobileUI.getStage());
        }
        
        inputMultiplexer.addProcessor(new GestureDetector(new GestureAdapter() {
            @Override
            public boolean pan(float x, float y, float deltaX, float deltaY) {
                if (!(isMobile || forceMobileUI)) return false;
                
                // Right side of screen for camera rotation
                if (x > Gdx.graphics.getWidth() / 2f) {
                    yaw = (yaw + deltaX * mouseSensitivity) % 360f;
                    pitch = MathUtils.clamp(pitch - deltaY * mouseSensitivity, -89f, 89f);
                    updateCameraDirectionFromAngles();
                    return true;
                }
                return false;
            }

            @Override
            public boolean tap(float x, float y, int count, int button) {
                if ((isMobile || forceMobileUI) && !gamePaused) {
                    handleTouchInteraction(x, y);
                    return true;
                }
                return false;
            }
        }));
        Gdx.input.setInputProcessor(inputMultiplexer);
    }

    /**
     * Start singleplayer game.
     */
    private void startSinglePlayer() {
        // Try to load from save file first
        WorldSaveManager tempSaveManager = new WorldSaveManager();
        WorldSaveManager.WorldData savedData = tempSaveManager.load();

        long seed;
        if (savedData != null) {
            seed = savedData.seed;
            Gdx.app.log("Main", "Loading world from save (seed: " + seed + ")");
        } else {
            seed = MathUtils.random(100000);
            Gdx.app.log("Main", "Generating new world (seed: " + seed + ")");
        }

        // Initialize world with seed
        initializeGameWorld(seed);

        // Post-initialization logic for singleplayer (spawn, camera)
        if (savedData != null) {
            // Load player position... (Moved to initializeGameWorld or separate helper?)
            // Let's keep specific loading logic here or in initializeGameWorld?
            // It's cleaner to have initializeGameWorld just build the systems.
            applySavedData(savedData);
        } else {
            setSpawnPosition();
            updateCameraDirectionFromAngles();
        }

        gameState = GameState.PLAYING;
        Gdx.input.setCursorCatched(true);
        mainMenu.setVisible(false);
        // Stop menu music when starting game
        if (soundManager != null) {
            soundManager.stopLoop("menu1.wav");
        }
    }

    /**
     * Initialize the game world, entities, and renderers with a specific seed.
     */
    private void initializeGameWorld(long seed) {
        worldSeed = seed;

        if (shaderProvider == null) shaderProvider = new UnlitShaderProvider();
        if (entityShaderProvider == null) entityShaderProvider =
            new FoggedEntityShaderProvider();
        if (modelBatch == null) modelBatch = new ModelBatch(shaderProvider);
        if (entityBatch == null) entityBatch = new ModelBatch(
            entityShaderProvider
        );
        if (environment == null) {
            environment = new Environment();
            environment.set(
                new ColorAttribute(ColorAttribute.AmbientLight, 1f, 1f, 1f, 1f)
            );
        }

        if (cam == null) {
            cam = new PerspectiveCamera(
                90,
                Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight()
            );
            cam.near = 0.5f;
            cam.far = 3000f;
        }

        // Create sky renderer for sun/moon with atmospheric fog support
        if (skyRenderer != null) skyRenderer.dispose();
        skyRenderer = new SkyRenderer(shaderProvider);

        if (atlas == null) {
            atlas = new Texture(Gdx.files.internal("texture_atlas.png"));
            atlas.setFilter(
                Texture.TextureFilter.Nearest,
                Texture.TextureFilter.Nearest
            );
            
            // Pass atlas to ItemEntity for correct texturing
            ItemEntity.setAtlas(atlas);
        }

        // Create ChunkManager
        if (world != null) world.dispose();
        world = new ChunkManager(
            chunkX,
            chunkY,
            chunkZ,
            blockSize,
            atlas,
            16,
            renderDistance,
            worldSeed
        );
        world.setCamera(cam);
        world.setCullFaces(true);
        world.setForceEmissive(false);
        world.setFlipV(false);
        world.setAmbientFloor(0.3f);
        raycaster = new BlockRaycaster();

        // Create entity manager
        if (entityManager != null) entityManager.dispose();
        entityManager = new EntityManager(
            world,
            blockSize,
            chunkX,
            chunkZ,
            renderDistance
        );

        // Initialize item drop manager (NOW that entityManager is ready)
        itemDropManager = new ItemDropManager(entityManager, blockSize);
        
        // Initialize bed manager
        bedManager = new BedManager();

        // Handle zombie damage
        entityManager.setPlayerDamageCallback(damage -> {
            if (!debugFlyMode && playerHealth > 0) {
                playerHealth = Math.max(0, playerHealth - damage);
                Gdx.app.log(
                    "Player",
                    "Took " +
                        damage +
                        " damage from zombie! Health: " +
                        playerHealth
                );
            }
        });

        // Load heart texture for health UI
        if (heartTexture == null) {
            heartTexture = new Texture(Gdx.files.internal("heart.png"));
            heartTexture.setFilter(
                Texture.TextureFilter.Nearest,
                Texture.TextureFilter.Nearest
            );
        }

        // Load slot texture for hotbar
        if (slotTexture == null) {
            slotTexture = new Texture(Gdx.files.internal("slot.png"));
            slotTexture.setFilter(
                Texture.TextureFilter.Nearest,
                Texture.TextureFilter.Nearest
            );
        }

        // Load bed model
        BedEntity.loadModel();

        // Load inventory image
        if (inventoryImage == null) {
            inventoryImage = new Texture(
                Gdx.files.internal("guis/inventory.png")
            );
            inventoryImage.setFilter(
                Texture.TextureFilter.Nearest,
                Texture.TextureFilter.Nearest
            );
        }

        // Initialize inventory system with 24 slots (3x8 grid)
        if (playerInventory == null) {
            playerInventory = new Inventory(24); // Just 24 inventory slots
        }

        if (inventoryRenderer == null) {
            inventoryRenderer = new InventoryRenderer(
                spriteBatch,
                shapeRenderer,
                font,
                atlas,
                16
            );
        }

        // Initialize cloud renderer
        if (cloudRenderer == null) {
            cloudRenderer = new FastCloudRenderer();
        }

        // Initialize weather manager
        if (weatherManager != null) weatherManager.dispose();
        weatherManager = new WeatherManager(world, cam, soundManager);

        // Initialize hand rendering
        if (handCam == null) {
            handCam = new PerspectiveCamera(
                45,
                Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight()
            );
            handCam.near = 0.1f;
            handCam.far = 100f;
        }
        if (handBatch == null) {
            handBatch = new ModelBatch();
        }
        if (handAsset == null) {
            try {
                GLTFLoader loader = new GLTFLoader();
                handAsset = loader.load(Gdx.files.internal("Hands.gltf"));
                handInstance = new ModelInstance(handAsset.scene.model);
                handAnimation = new AnimationController(handInstance);
            } catch (Exception e) {
                Gdx.app.error(
                    "Main",
                    "Failed to load Hands.gltf: " + e.getMessage()
                );
            }
        }

        // Initialize held block
        updateHeldBlockInstance();

        // Start with clean state
        world.update(playerPos);
    }

    private void updateHeldBlockInstance() {
        if (selectedBlockType == lastHeldBlockType) return;
        lastHeldBlockType = selectedBlockType;

        if (heldBlockInstance != null && heldBlockInstance.model != null) {
            heldBlockInstance.model.dispose();
        }

        ModelBuilder modelBuilder = new ModelBuilder();
        modelBuilder.begin();

        Material mat = new Material(TextureAttribute.createDiffuse(atlas));
        MeshPartBuilder mpb = modelBuilder.part(
            "box",
            GL20.GL_TRIANGLES,
            VertexAttributes.Usage.Position |
                VertexAttributes.Usage.Normal |
                VertexAttributes.Usage.TextureCoordinates,
            mat
        );

        float s = 0.5f; // Fixed size for held item, not dependent on world block size

        float[] uv = getUVForHeldBlock(selectedBlockType);
        mpb.setUVRange(uv[0], uv[1], uv[2], uv[3]);
        mpb.box(s, s, s);

        heldBlockInstance = new ModelInstance(modelBuilder.end());
    }

    private float[] getUVForHeldBlock(int blockType) {
        int tileX = 0,
            tileY = 0;

        // Use the same UV coordinates as the world rendering system
        if (blockType == BlockWorld.BLOCK_DIRT) {
            tileX = 0;
            tileY = 0;
        } else if (blockType == BlockWorld.BLOCK_WOOD) {
            tileX = 1;
        } else if (blockType == BlockWorld.BLOCK_LEAVES) {
            tileX = 11;
        }
        // Grayscale transparent leaves
        else if (blockType == BlockWorld.BLOCK_GRASS_TERRAIN) {
            tileX = 3;
        } else if (blockType == BlockWorld.BLOCK_GLASS) {
            tileX = 4;
        } else if (blockType == BlockWorld.BLOCK_SAND) {
            tileX = 5;
        } else if (blockType == BlockWorld.BLOCK_SNOW) {
            tileX = 10;
        } else if (blockType == BlockWorld.BLOCK_LIGHT_SOURCE) {
            tileX = 1;
            tileY = 3;
        }
        // Light source at (1,3)
        else if (
            blockType == BlockWorld.BLOCK_BED_HEAD ||
            blockType == BlockWorld.BLOCK_BED_FOOT
        ) {
            tileX = 12;
            tileY = 0;
        } // Bed at (12,0)

        float tileSize = 1f / 16f; // 16 tiles per row in the texture atlas
        float u0 = tileX * tileSize;
        float v0 = tileY * tileSize;
        float u1 = u0 + tileSize;
        float v1 = v0 + tileSize;

        return new float[] { u0, v0, u1, v1 };
    }

    private void applySavedData(WorldSaveManager.WorldData savedData) {
        playerPos.set(savedData.playerX, savedData.playerY, savedData.playerZ);
        yaw = savedData.playerYaw;
        pitch = savedData.playerPitch;
        timeOfDay = savedData.timeOfDay;

        world.getSaveManager().getBlockModifications().clear();
        for (WorldSaveManager.BlockChange change : savedData.blockChanges) {
            world
                .getSaveManager()
                .recordBlockChange(
                    change.x,
                    change.y,
                    change.z,
                    change.blockType
                );
        }

        Gdx.app.log(
            "Main",
            "Loaded player at: " + playerPos + ", time: " + timeOfDay
        );
        updateCameraDirectionFromAngles();

        if (!savedData.blockChanges.isEmpty()) {
            pendingSaveData = savedData; // Defer block updates
        }
    }

    private void setSpawnPosition() {
        int spawnBlockX = 0;
        int spawnBlockZ = 0;
        int spawnHeight = world
            .getTerrainGenerator()
            .getHeight(spawnBlockX, spawnBlockZ);
        float spawnX = spawnBlockX * blockSize + blockSize * 0.5f;
        float spawnZ = spawnBlockZ * blockSize + blockSize * 0.5f;
        float spawnY = 700f;
        playerPos.set(spawnX, spawnY, spawnZ);
        yaw = 45f;
        pitch = -10f;
        timeOfDay = 0.25f; // Noon default
    }

    // startGame replaced by startSinglePlayer/initializeGameWorld
    // KEEP OLD startGame SIGNATURE OR REPLACE logic?
    // I targeted startLine 183 (inside create listener)
    // I need to ensure startGame() is NOT called, but startSinglePlayer()

    /**
     * Placeholder method to match verify target
     */
    private void dummy() {
        // Just filler to avoid large deletion issues if any
    }

    @Override
    public void render() {
        if (gameState == GameState.SPLASH) {
            // Update splash screen
            float delta = Gdx.graphics.getDeltaTime();
            if (splashScreen != null) {
                splashScreen.update(delta);
            }

            // Render splash screen
            Gdx.gl.glViewport(
                0,
                0,
                Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight()
            );
            Gdx.gl.glClearColor(0.05f, 0.05f, 0.1f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

            if (spriteBatch != null && splashScreen != null) {
                spriteBatch.begin();
                splashScreen.render(spriteBatch);
                spriteBatch.end();
            }

            return;
        }

        if (gameState == GameState.MENU) {
            // Ensure cursor is visible in menu (ALWAYS!)
            if (Gdx.input.isCursorCatched()) {
                Gdx.input.setCursorCatched(false);
            }

            // Render menu background
            Gdx.gl.glViewport(
                0,
                0,
                Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight()
            );
            Gdx.gl.glClearColor(0.1f, 0.1f, 0.15f, 1f);
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

            // Set up 2D rendering state for menus
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
            Gdx.gl.glDisable(GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

            if (spriteBatch != null && mainMenu != null) {
                spriteBatch.setProjectionMatrix(hudCam.combined);
                
                // Reset SpriteBatch and Font state to prevent leaks from SplashScreen
                spriteBatch.setColor(Color.WHITE);
                font.setColor(Color.WHITE);
                font.getData().setScale(1f);

                spriteBatch.begin();
                if (mainMenu != null) {
                    boolean multiplayerOpen = (multiplayerMenu != null &&
                        multiplayerMenu.isOpen());
                    mainMenu.render(spriteBatch, !multiplayerOpen);
                }

                // Also render multiplayer menu if it's active
                if (multiplayerMenu != null && multiplayerMenu.isOpen()) {
                    // MultiplayerMenu expects an active batch (it ends it for shapes, then restarts for text)
                    multiplayerMenu.render(spriteBatch);

                    // Handle input for multiplayer menu while in MENU state
                    // We must do this here because we return early below
                    multiplayerMenu.handleInput();
                }

                spriteBatch.end();
            }

            return;
        }

        // Ensure world is initialized before running game loop
        if (world == null) return;

        float delta = Gdx.graphics.getDeltaTime();

        // Apply pending save data after chunks have loaded
        framesSinceStart++;
        if (pendingSaveData != null && framesSinceStart >= FRAMES_BEFORE_LOAD) {
            Gdx.app.log("Main", "Applying deferred block changes...");
            world.applyBlockChanges(pendingSaveData.blockChanges);
            pendingSaveData = null;
        }

        // Handle multiplayer menu input
        multiplayerMenu.handleInput();

        // Handle pause menu input
        pauseMenu.handleInput();

        // Handle seed reset menu input
        seedResetMenu.handleInput();

        // Critical: Check if menu interaction (Save & Quit) changed state or unloaded world
        if (gameState != GameState.PLAYING || world == null) return;

        // F11 to toggle fullscreen
        if (Gdx.input.isKeyJustPressed(Input.Keys.F11)) {
            toggleFullscreen();
        }

        // F key to toggle debug fly mode
        if (Gdx.input.isKeyJustPressed(Input.Keys.F)) {
            debugFlyMode = !debugFlyMode;
            Gdx.app.log("Debug", "Fly mode: " + (debugFlyMode ? "ON" : "OFF"));
        }

        // G key to spawn Archer entity (debug)
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.G) &&
            archerSpawnCooldown <= 0f
        ) {
            spawnArcherAtPlayer();
            archerSpawnCooldown = ARCHER_SPAWN_COOLDOWN_TIME;
            Gdx.app.log("Debug", "Spawned Archer entity at player position");
        }

        // Z key to spawn Zombie entity (debug comparison)
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.Z) &&
            archerSpawnCooldown <= 0f
        ) {
            spawnZombieAtPlayer();
            archerSpawnCooldown = ARCHER_SPAWN_COOLDOWN_TIME;
            Gdx.app.log("Debug", "Spawned Zombie entity at player position");
        }

        // M key to toggle forced mobile UI on desktop for debugging
        if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
            forceMobileUI = !forceMobileUI;
            Gdx.app.log("Debug", "Force Mobile UI: " + forceMobileUI);
        }

        // Update Archer spawn cooldown
        if (archerSpawnCooldown > 0f) {
            archerSpawnCooldown -= Gdx.graphics.getDeltaTime();
        }

        // R key to open seed reset menu
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.R) &&
            !seedResetMenu.isOpen() &&
            !multiplayerMenu.isMenuOpen() &&
            !pauseMenu.isOpen()
        ) {
            seedResetMenu.open();
            pauseGame();
        }

        // E to toggle inventory
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.E) &&
            !multiplayerMenu.isMenuOpen() &&
            !pauseMenu.isOpen() &&
            !seedResetMenu.isOpen()
        ) {
            inventoryOpen = !inventoryOpen;
            if (inventoryRenderer != null) {
                inventoryRenderer.setInventoryVisible(inventoryOpen);
            }
            
            // Release cursor when inventory opens, capture when inventory closes
            if (inventoryOpen) {
                Gdx.input.setCursorCatched(false); // Show cursor
            } else {
                Gdx.input.setCursorCatched(true); // Hide cursor
                
                // Return cursor item to inventory if any
                if (cursorItem != null && !cursorItem.isEmpty()) {
                    playerInventory.addItem(cursorItem);
                    cursorItem = null;
                }
            }
        }

        // ESC to pause/unpause game (when not in other menus)
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) &&
            !multiplayerMenu.isMenuOpen() &&
            !pauseMenu.isOpen() &&
            !seedResetMenu.isOpen()
        ) {
            pauseGame();
            return;
        }

        // Only process game input if menus are not blocking and game is not paused
        if (
            !multiplayerMenu.isMenuOpen() &&
            !pauseMenu.isOpen() &&
            !seedResetMenu.isOpen() &&
            !gamePaused
        ) {
            if (networkManager.isConnected() && networkManager.isClient()) {
                applyDayNightVisuals();
            } else {
                updateDayNightCycle(delta);
                if (networkManager.isConnected() && networkManager.isServer()) {
                    networkManager.setAuthoritativeTimeOfDay(timeOfDay);
                    timeSyncTimer += delta;
                    if (timeSyncTimer >= 0.25f) {
                        timeSyncTimer = 0f;
                        networkManager.sendTimeOfDay(timeOfDay);
                    }
                }
            }
            handleMouseLook();
            handleMovement(delta);
            updatePlayer(delta);
            handleBlockSelection();
            handleBlockInteractions();
        }

        // Update network (send position updates, interpolate remote players)
        if (networkManager.isConnected()) {
            networkManager.update(delta, playerPos, yaw, pitch);
            updateRemotePlayers();
        }

        // Update entities (pass timeOfDay for night spawning)
        entityManager.update(delta, playerPos, timeOfDay);

        // Check for item pickups
        if (itemDropManager != null) {
            itemDropManager.checkPickups(hotbar, playerPos);
            itemDropManager.removeExpiredItems();
        }

        // Update sky (sun/moon positions)
        skyRenderer.update(timeOfDay, cam, weatherManager.getCurrentWeather());

        // Clear screen
        Gdx.gl.glViewport(
            0,
            0,
            Gdx.graphics.getWidth(),
            Gdx.graphics.getHeight()
        );
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT | GL20.GL_DEPTH_BUFFER_BIT);

        // Render sun/moon FIRST (with depth test disabled so they appear in background)
        skyRenderer.render(cam, timeOfDay);

        // Now render the world with depth test and back-face culling enabled
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glEnable(GL20.GL_CULL_FACE);
        Gdx.gl.glCullFace(GL20.GL_BACK);

        // Update shaders with camera position
        shaderProvider.setCameraPos(
            cam.position.x,
            cam.position.y,
            cam.position.z
        );
        entityShaderProvider.setCameraPos(
            cam.position.x,
            cam.position.y,
            cam.position.z
        );
        entityShaderProvider.setCameraPos(
            cam.position.x,
            cam.position.y,
            cam.position.z
        );

        // Render world chunks with custom shader
        modelBatch.begin(cam);
        chunkInstances = world.getVisibleInstances();
        for (ModelInstance instance : chunkInstances) {
            modelBatch.render(instance, environment);
        }
        modelBatch.end();

        // Render transparent chunks (water, glass) with alpha blending
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        modelBatch.begin(cam);
        Array<ModelInstance> transparentInstances =
            world.getTransparentInstances();
        for (ModelInstance instance : transparentInstances) {
            modelBatch.render(instance, environment);
        }
        modelBatch.end();

        Gdx.gl.glDisable(GL20.GL_BLEND);

        // Update entities
        entityManager.update(Gdx.graphics.getDeltaTime(), playerPos, timeOfDay);

        // Render entities (all world-space models go here)
        entityBatch.begin(cam);

        // Render remote players
        for (RemotePlayer player : remotePlayers.values()) {
            player.render(entityBatch, environment);
        }

        // Render actual entities (pigs, zombies, archers)
        if (entityManager != null) {
            entityManager.render(entityBatch, environment);
            entityManager.renderArrows(entityBatch, environment);
        }

        // Render bed models
        for (ModelInstance bedInstance : bedManager.getBedInstances()) {
            entityBatch.render(bedInstance, environment);
        }

        entityBatch.end();

        // Update weather
        if (weatherManager != null) {
            weatherManager.update(delta, playerPos);
        }
         // Render clouds
        if (cloudRenderer != null) {
            cloudRenderer.update(playerPos, delta);
            cloudRenderer.render(cam);
        }

        // Render weather (snow particles)
        if (weatherManager != null) {
            weatherManager.render();
        }

        // --- Hand and Held Item Render Pass ---
        if (
            gameState == GameState.PLAYING &&
            !gamePaused &&
            handCam != null &&
            handBatch != null
        ) {
            // Clear depth for the hand pass so it stays on top of the world
            Gdx.gl.glClear(GL20.GL_DEPTH_BUFFER_BIT);

            // Lock camera rotation (Identity rotation)
            handCam.direction.set(0, 0, -5);
            handCam.up.set(0, 1, 0);
            handCam.update();

            // Update animations
            if (handAnimation != null) {
                handAnimation.update(delta);
            }

            // Basic view bobbing for the hand
            float horizontalSpeed = (float) Math.sqrt(
                velocity.x * velocity.x + velocity.z * velocity.z
            );
            if (onGround && horizontalSpeed > 0.1f) {
                handBobTime += delta * 12f;
            } else {
                handBobTime = MathUtils.lerp(handBobTime, 0, delta * 5f);
            }
            float bobY = (float) Math.sin(handBobTime) * 0.01f;
            float bobX = (float) Math.cos(handBobTime * 0.5f) * 0.005f;

            // Enable blending for transparent blocks (glass, leaves) in hand
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

            handBatch.begin(handCam);

            if (handInstance != null && isHandMode) {
                // Position the hand model in view space
                handInstance.transform.setToTranslation(
                    0.6f + bobX,
                    -0.6f + bobY,
                    -0.8f
                );
                handInstance.transform.rotate(Vector3.Y, -15f);
                handInstance.transform.rotate(Vector3.X, 10f);
                handInstance.calculateTransforms();
                handBatch.render(handInstance, environment);
            }

            // Render the held block
            updateHeldBlockInstance();
            if (heldBlockInstance != null && !isHandMode) {
                // Position the block relative to the camera
                heldBlockInstance.transform.setToTranslation(
                    0.5f + bobX,
                    -0.45f + bobY,
                    -0.7f
                );
                heldBlockInstance.transform.rotate(Vector3.Y, 30f);
                heldBlockInstance.transform.rotate(Vector3.X, 15f);
                heldBlockInstance.calculateTransforms();
                handBatch.render(heldBlockInstance, environment);
            }

            handBatch.end();
        }

     // Draw block breaking overlay
        if (isBreaking && currentBlockHardness > 0) {
            drawBreakOverlay(
                breakingBlockX,
                breakingBlockY,
                breakingBlockZ,
                currentBreakTime / currentBlockHardness
            );
        }

        // --- 2D UI Render Pass ---
        // Explicitly set 2D rendering state: disable depth test, cull face, and enable alpha blending
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // Reset SpriteBatch and Font state to prevent leaks from SplashScreen/other parts
        spriteBatch.setColor(Color.WHITE);
        font.setColor(Color.WHITE);
        font.getData().setScale(1f);

        // Render debug text (2D overlay)
        renderDebugText();

        // Render multiplayer menu (on top of everything)
        spriteBatch.setProjectionMatrix(hudCam.combined);
        spriteBatch.begin();
        drawHealthUI();
        drawHotbar();
        drawCrosshair();

        // Render inventory UI - show inventory.png image with slots overlay
        if (inventoryOpen && inventoryImage != null) {
            int screenWidth = Gdx.graphics.getWidth();
            int screenHeight = Gdx.graphics.getHeight();
            int imgWidth = inventoryImage.getWidth();
            int imgHeight = inventoryImage.getHeight();

            // Scale up the image (e.g., 3.5x larger)
            float scale = 3.5f;
            float scaledWidth = imgWidth * scale;
            float scaledHeight = imgHeight * scale;

            // Center the image
            float x = (screenWidth - scaledWidth) / 2f;
            float y = (screenHeight - scaledHeight) / 2f;

            // Draw the inventory.png background
            spriteBatch.draw(inventoryImage, x, y, scaledWidth, scaledHeight);

            // Draw inventory slots on top of the image
            if (inventoryRenderer != null && playerInventory != null) {
                inventoryRenderer.renderInventory(playerInventory, x, y);
            
                // Handle inventory input (clicks)
                handleInventoryInput(x, y);

                // Draw item held by cursor
                if (cursorItem != null && !cursorItem.isEmpty()) {
                    float mouseX = Gdx.input.getX();
                    float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();
                    
                    // Draw slightly offset from cursor
                    inventoryRenderer.drawItemInSlot(cursorItem, mouseX - 24, mouseY - 24, 48);
                }
            }
        }

        // Render crafting UI
        /* Disabled for now as requested
        if (craftingUI != null) {
            craftingUI.render();
        }
        */

        multiplayerMenu.render(spriteBatch);
        pauseMenu.render(spriteBatch);
        seedResetMenu.render(spriteBatch);
        spriteBatch.end();

        // Render Mobile UI
        if ((isMobile || forceMobileUI) && mobileUI != null && gameState == GameState.PLAYING && !gamePaused) {
            mobileUI.render();
        }

        // Update sounds
        updateSounds(delta);
    }

    private void updateSounds(float delta) {
        if (gameState != GameState.PLAYING || gamePaused) {
            if (currentWalkingSound != null) {
                soundManager.stopLoop(currentWalkingSound);
                currentWalkingSound = null;
            }
            return;
        }

        soundManager.updateListener(playerPos, yaw);

        // --- Walking Sounds ---
        if (onGround && !debugFlyMode) {
            float horizontalSpeed = (float) Math.sqrt(
                velocity.x * velocity.x + velocity.z * velocity.z
            );
            if (horizontalSpeed > 0.1f) {
                // Determine block below player
                int bx = (int) Math.floor(playerPos.x / blockSize);
                int by = (int) Math.floor((playerPos.y - 0.1f) / blockSize); // Slightly below feet
                int bz = (int) Math.floor(playerPos.z / blockSize);
                int blockType = world.getBlock(bx, by, bz);

                String neededSound = "walking_on_grass.mp3";
                if (blockType == BlockWorld.BLOCK_SAND) {
                    neededSound = "walking_on_sand.mp3";
                } else if (blockType == BlockWorld.BLOCK_WOOD) {
                    neededSound = "walking_on_wood.mp3";
                } else if (
                    blockType == BlockWorld.BLOCK_DIRT ||
                    blockType == BlockWorld.BLOCK_GRASS_TERRAIN ||
                    blockType == BlockWorld.BLOCK_LEAVES
                ) {
                    neededSound = "walking_on_grass.mp3";
                }

                if (!neededSound.equals(currentWalkingSound)) {
                    if (currentWalkingSound != null) soundManager.stopLoop(
                        currentWalkingSound
                    );
                    soundManager.startLoop(neededSound, 1.0f);
                    currentWalkingSound = neededSound;
                }
            } else {
                if (currentWalkingSound != null) {
                    soundManager.stopLoop(currentWalkingSound);
                    currentWalkingSound = null;
                }
            }
        } else {
            if (currentWalkingSound != null) {
                soundManager.stopLoop(currentWalkingSound);
                currentWalkingSound = null;
            }
        }

        // --- Ambient Sounds (Crickets at night) ---
        // crickets.mp3 fade in/out between day (0.25) and night (0.75)
        // Night is roughly 0.7 to 0.3. Peak night is 0.0/1.0
        // Let's fade in from 0.65 to 0.75 and fade out from 0.25 to 0.35
        float ambientVolume = 0f;
        if (timeOfDay > 0.65f || timeOfDay < 0.35f) {
            if (timeOfDay > 0.75f || timeOfDay < 0.25f) {
                ambientVolume = 0.5f; // Full night volume
            } else if (timeOfDay > 0.65f) {
                ambientVolume = ((timeOfDay - 0.65f) / 0.1f) * 0.5f; // Fade in
            } else {
                ambientVolume = (1f - (timeOfDay - 0.25f) / 0.1f) * 0.5f; // Fade out
            }
        }

        if (ambientVolume > 0) {
            if (!soundManager.isLooping("crickets.mp3")) {
                soundManager.startLoop("crickets.mp3", ambientVolume);
            } else {
                soundManager.setLoopVolume("crickets.mp3", ambientVolume);
            }
        } else if (soundManager.isLooping("crickets.mp3")) {
            soundManager.stopLoop("crickets.mp3");
        }
    }

    private void renderDebugText() {
        spriteBatch.setProjectionMatrix(hudCam.combined);
        spriteBatch.begin();

        int y = Gdx.graphics.getHeight() - 10;
        int lineHeight = 18;

        // FPS
        font.draw(
            spriteBatch,
            "FPS: " + Gdx.graphics.getFramesPerSecond(),
            10,
            y
        );
        y -= lineHeight;

        // Player position
        font.draw(
            spriteBatch,
            String.format(
                "Pos: %.1f, %.1f, %.1f",
                playerPos.x,
                playerPos.y,
                playerPos.z
            ),
            10,
            y
        );
        y -= lineHeight;

        // Block position
        int bx = (int) Math.floor(playerPos.x / blockSize);
        int by = (int) Math.floor(playerPos.y / blockSize);
        int bz = (int) Math.floor(playerPos.z / blockSize);
        font.draw(
            spriteBatch,
            String.format("Block: %d, %d, %d", bx, by, bz),
            10,
            y
        );
        y -= lineHeight;

        // Time of day
        int hours = (int) (timeOfDay * 24);
        int minutes = (int) ((timeOfDay * 24 - hours) * 60);
        font.draw(
            spriteBatch,
            String.format(
                "Time: %02d:%02d (%.0f%%)",
                hours,
                minutes,
                timeOfDay * 100
            ),
            10,
            y
        );
        y -= lineHeight;

        // Entity count (visible / total)
        font.draw(
            spriteBatch,
            "Entities: " +
                entityManager.getVisibleEntityCount() +
                "/" +
                entityManager.getEntityCount(),
            10,
            y
        );
        y -= lineHeight;

        // Chunk rendering stats
        font.draw(
            spriteBatch,
            String.format(
                "Chunks: %d/%d rendered (culled: %d, occluded: %d, building: %d)",
                world.getChunksRendered(),
                world.getTotalChunks(),
                world.getChunksCulled(),
                world.getOccludedChunksCount(),
                world.getChunksBuilding()
            ),
            10,
            y
        );
        y -= lineHeight;

        // Threading stats
        font.draw(
            spriteBatch,
            String.format(
                "Threads: %d workers, avg build: %.1fms",
                world.getThreadCount(),
                world.getAvgBuildTimeMs()
            ),
            10,
            y
        );
        y -= lineHeight;

        // Network status
        if (networkManager.isConnected()) {
            String netStatus = networkManager.isServer()
                ? "Hosting"
                : "Connected";
            font.draw(
                spriteBatch,
                String.format(
                    "Network: %s (Players: %d)",
                    netStatus,
                    networkManager.getPlayerCount()
                ),
                10,
                y
            );
        } else {
            font.draw(
                spriteBatch,
                "Network: Offline [M] for Multiplayer",
                10,
                y
            );
        }
        y -= lineHeight;

        // Resolution and fullscreen
        String fullscreenStr = Gdx.graphics.isFullscreen()
            ? "Fullscreen"
            : "Windowed";
        font.draw(
            spriteBatch,
            String.format(
                "Display: %dx%d %s [F11]",
                Gdx.graphics.getWidth(),
                Gdx.graphics.getHeight(),
                fullscreenStr
            ),
            10,
            y
        );
        y -= lineHeight;

        // Save info
        int blockChanges = world.getSaveManager().getModificationCount();
        font.draw(
            spriteBatch,
            String.format(
                "Block changes: %d [ESC to save & quit]",
                blockChanges
            ),
            10,
            y
        );
        y -= lineHeight;

        font.draw(
            spriteBatch,
            String.format("F to enable/disable fly. [DEBUG]"),
            10,
            y
        );
        y -= lineHeight;

        font.draw(
            spriteBatch,
            String.format("Blocky Cubes v0.3.0. Pre-Alpha"),
            10,
            y
        );

        spriteBatch.end();
    }

    private void drawCrosshair() {
        if (gamePaused) return;

        float w = Gdx.graphics.getWidth();
        float h = Gdx.graphics.getHeight();
        float centerX = w / 2;
        float centerY = h / 2;

        font.setColor(Color.WHITE);
        // Draw + sign
        font.draw(spriteBatch, "+", centerX - 4, centerY + 4);
    }

    /**
     * Draw the player health UI (hearts) at bottom center of screen.
     */
    private void drawHealthUI() {
        if (gamePaused) return;

        float screenWidth = Gdx.graphics.getWidth();
        float heartSize = 24f; // Size of each heart
        float heartSpacing = 2f; // Space between hearts
        float totalWidth =
            PLAYER_MAX_HEALTH * (heartSize + heartSpacing) - heartSpacing;
        float startX = (screenWidth - totalWidth) / 2f;
        float y = 200f; // Distance from bottom

        for (int i = 0; i < PLAYER_MAX_HEALTH; i++) {
            float x = startX + i * (heartSize + heartSpacing);

            if (i < playerHealth) {
                // Draw filled heart
                spriteBatch.setColor(1f, 1f, 1f, 1f);
            } else {
                // Draw empty/dark heart (semi-transparent)
                spriteBatch.setColor(0.3f, 0.3f, 0.3f, 0.5f);
            }

            spriteBatch.draw(heartTexture, x, y, heartSize, heartSize);
        }

        // Reset color
        spriteBatch.setColor(1f, 1f, 1f, 1f);
    }

    /**
     * Draw the hotbar UI below the health UI.
     */
    private void drawHotbar() {
        if (gamePaused) return;

        float screenWidth = Gdx.graphics.getWidth();
        float slotSize = 48f; // Size of each slot (16x16 scaled up 3x for bigger display)
        float slotSpacing = 4f; // Space between slots
        int hotbarSize = 9; // 9 slots in hotbar (0-8)

        // Calculate total width and center position
        float totalWidth = hotbarSize * (slotSize + slotSpacing) - slotSpacing;
        float startX = (screenWidth - totalWidth) / 2f;
        float y = 60f; // Position below health UI (which is at y=100f)

        // Draw each slot
        for (int i = 0; i < hotbarSize; i++) {
            float x = startX + i * (slotSize + slotSpacing);

            // Draw slot background
            spriteBatch.setColor(1f, 1f, 1f, 1f);
            spriteBatch.draw(slotTexture, x, y, slotSize, slotSize);

            // Get item from hotbar
            Item hotbarItem = hotbar.getHotbarItem(i);

            // Draw item icon if slot contains an item
            if (hotbarItem != null && !hotbarItem.isEmpty()) {
                // Get texture coordinates for the item
                float[] uv = hotbarItem.getTextureCoords(16);

                TextureRegion region = new TextureRegion(atlas);
                region.setRegion(uv[0], uv[1], uv[2], uv[3]);

                spriteBatch.setColor(1f, 1f, 1f, 1f);

                // Draw the region
                spriteBatch.draw(
                    region, 
                    x + (slotSize * 0.15f), 
                    y + (slotSize * 0.15f), 
                    slotSize * 0.7f, 
                    slotSize * 0.7f
                );

                // Draw quantity number in top-left corner
                if (hotbarItem.getStackSize() > 1) {
                    font.setColor(1f, 1f, 1f, 1f);
                    font.getData().setScale(0.8f);
                    String quantityText = String.valueOf(hotbarItem.getStackSize());
                    float textX = x + 2f;
                    float textY = y + slotSize - 8f;
                    font.draw(spriteBatch, quantityText, textX, textY);
                    font.getData().setScale(1f); // Reset scale
                }
            }

            // Highlight selected slot
            if (i == hotbar.getSelectedSlot() && !isHandMode) {
                // Draw selection highlight (slightly larger than slot)
                spriteBatch.setColor(1f, 1f, 1f, 0.8f);
                spriteBatch.draw(
                    slotTexture,
                    x - 3,
                    y - 3,
                    slotSize + 6,
                    slotSize + 6
                );
            }
        }

        // Reset color
        spriteBatch.setColor(1f, 1f, 1f, 1f);
    }

    /**
     * Consume one item from the currently selected hotbar slot.
     */
    private void consumeSelectedItem() {
        if (isHandMode) return;
        
        int slot = hotbar.getSelectedSlot();
        InventorySlot invSlot = hotbar.getInventorySlot(slot);
        
        if (!invSlot.isEmpty()) {
            invSlot.removeItem(1);
            
            // Re-sync selectedBlockType for held block rendering
            Item current = invSlot.getItem();
            if (current != null && !current.isEmpty()) {
                selectedBlockType = current.getBlockType();
            } else {
                selectedBlockType = -1;
                isHandMode = true; // Auto-switch to hand if slot becomes empty
            }
        }
    }

    private String getBlockName(int blockType) {
        switch (blockType) {
            case BlockWorld.BLOCK_DIRT:
                return "Dirt";
            case BlockWorld.BLOCK_WOOD:
                return "Wood";
            case BlockWorld.BLOCK_LEAVES:
                return "Leaves";
            case BlockWorld.BLOCK_LIGHT_SOURCE:
                return "Light Source";
            case BlockWorld.BLOCK_GLASS:
                return "Glass";
            default:
                return "Unknown";
        }
    }

    /**
     * Toggle between fullscreen and windowed mode.
     */
    private void toggleFullscreen() {
        if (Gdx.graphics.isFullscreen()) {
            // Switch to windowed mode (1280x720)
            Gdx.graphics.setWindowedMode(1280, 720);
        } else {
            // Switch to fullscreen at native resolution
            Gdx.graphics.setFullscreenMode(Gdx.graphics.getDisplayMode());
        }
    }

    /**
     * Save the world and quit the game.
     */
    private void saveAndQuit() {
        Gdx.app.log("Main", "Saving world...");
        saveWorld();
        Gdx.app.log("Main", "Exiting game...");

        // Exit the application
        Gdx.app.exit();
    }

    @Override
    public void resize(int width, int height) {
        if (cam != null) {
            cam.viewportWidth = width;
            cam.viewportHeight = height;
            cam.update();
        }
        if (hudViewport != null) {
            hudViewport.update(width, height, true);
        }
        if (isMobile && mobileUI != null) {
            mobileUI.resize(width, height);
        }
    }

    @Override
    public void dispose() {
        if (modelBatch != null) modelBatch.dispose();
        if (entityBatch != null) entityBatch.dispose();
        if (world != null) world.dispose();
        if (atlas != null) atlas.dispose();
        if (skyRenderer != null) skyRenderer.dispose();
        if (cloudRenderer != null) cloudRenderer.dispose();
        if (entityManager != null) entityManager.dispose();
        if (spriteBatch != null) spriteBatch.dispose();
        if (shapeRenderer != null) shapeRenderer.dispose();
        if (font != null) font.dispose();
        if (networkManager != null) networkManager.dispose();
        if (mainMenu != null) mainMenu.dispose();
        if (multiplayerMenu != null) multiplayerMenu.dispose();
        if (pauseMenu != null) pauseMenu.dispose();
        if (inventoryRenderer != null) inventoryRenderer.dispose();
        if (mobileUI != null) mobileUI.dispose();
        if (weatherManager != null) weatherManager.dispose();
        if (splashScreen != null) splashScreen.dispose();
        if (heartTexture != null) heartTexture.dispose();
        if (slotTexture != null) slotTexture.dispose();
        if (inventoryImage != null) inventoryImage.dispose();
        if (soundManager != null) soundManager.dispose();
        if (handBatch != null) handBatch.dispose();
        if (handAsset != null) handAsset.dispose();
        if (
            heldBlockInstance != null && heldBlockInstance.model != null
        ) heldBlockInstance.model.dispose();
        for (RemotePlayer player : remotePlayers.values()) {
            player.dispose();
        }
        remotePlayers.clear();
    }

    /**
     * Setup network event listeners for multiplayer.
     */
    private void setupNetworkListeners() {
        networkManager.addListener(
            new NetworkManager.NetworkListener() {
                @Override
                public void onPlayerJoined(int playerId, String playerName) {
                    Gdx.app.log(
                        "Multiplayer",
                        "Player joined: " +
                            playerName +
                            " (ID: " +
                            playerId +
                            ")"
                    );
                    // Create remote player model
                    Gdx.app.postRunnable(() -> {
                        RemotePlayer player = new RemotePlayer(
                            playerId,
                            playerName,
                            blockSize
                        );
                        remotePlayers.put(playerId, player);

                        // If we're the host, send all existing entities to the new player
                        if (networkManager.isServer()) {
                            entityManager.sendAllEntitiesToPlayer(playerId);
                        }
                    });
                }

                @Override
                public void onPlayerLeft(int playerId) {
                    Gdx.app.log("Multiplayer", "Player left: " + playerId);
                    Gdx.app.postRunnable(() -> {
                        RemotePlayer player = remotePlayers.remove(playerId);
                        if (player != null) {
                            player.dispose();
                        }
                    });
                }

                @Override
                public void onBlockPlaced(
                    int playerId,
                    int x,
                    int y,
                    int z,
                    int blockType
                ) {
                    // Apply block change from other players
                    if (playerId != networkManager.getLocalPlayerId()) {
                        Gdx.app.postRunnable(() -> {
                            world.setBlock(x, y, z, blockType);
                            soundManager.playSound3D(
                                "place.mp3",
                                new Vector3(
                                    x * blockSize,
                                    y * blockSize,
                                    z * blockSize
                                )
                            );
                        });
                    }
                }

                @Override
                public void onBlockBroken(int playerId, int x, int y, int z) {
                    // Apply block change from other players
                    if (playerId != networkManager.getLocalPlayerId()) {
                        Gdx.app.postRunnable(() -> {
                            world.setBlock(x, y, z, BlockWorld.BLOCK_AIR);
                            soundManager.playSound3D(
                                "break.mp3",
                                new Vector3(
                                    x * blockSize,
                                    y * blockSize,
                                    z * blockSize
                                )
                            );
                        });
                    }
                }

                @Override
                public void onConnected(int playerId, long receivedSeed) {
                    Gdx.app.log(
                        "Multiplayer",
                        "Connected with ID: " +
                            playerId +
                            ", seed: " +
                            receivedSeed
                    );
                    // If joining as client, we need to regenerate the world with the server's seed
                    if (
                        networkManager.isClient() && receivedSeed != worldSeed
                    ) {
                        Gdx.app.postRunnable(() -> {
                            worldSeed = receivedSeed;
                            recreateWorldWithSeed(receivedSeed);
                            // Set entity manager to client mode (receive entities from host)
                            entityManager.setNetworkManager(networkManager);
                            entityManager.setNetworkMode(false, true);
                            multiplayerMenu.showConnectedClient(
                                "Connected to server!"
                            );
                        });
                    } else {
                        // This shouldn't happen for clients, but just in case
                        Gdx.app.postRunnable(() -> {
                            multiplayerMenu.showConnectedClient("Connected!");
                        });
                    }
                }

                // Entity sync events (for clients)
                @Override
                public void onEntitySpawn(
                    int entityId,
                    int entityType,
                    float x,
                    float y,
                    float z,
                    float yaw
                ) {
                    Gdx.app.postRunnable(() -> {
                        entityManager.onNetworkEntitySpawn(
                            entityId,
                            entityType,
                            x,
                            y,
                            z,
                            yaw
                        );
                    });
                }

                @Override
                public void onEntityDespawn(int entityId) {
                    Gdx.app.postRunnable(() -> {
                        entityManager.onNetworkEntityDespawn(entityId);
                    });
                }

                @Override
                public void onTimeOfDay(float syncedTimeOfDay) {
                    Gdx.app.postRunnable(() -> {
                        timeOfDay = syncedTimeOfDay;
                    });
                }

                @Override
                public void onEntityPosition(
                    int entityId,
                    float x,
                    float y,
                    float z,
                    float yaw,
                    float vx,
                    float vy,
                    float vz,
                    boolean onGround
                ) {
                    Gdx.app.postRunnable(() -> {
                        entityManager.onNetworkEntityPosition(
                            entityId,
                            x,
                            y,
                            z,
                            yaw,
                            vx,
                            vy,
                            vz,
                            onGround
                        );
                    });
                }

                @Override
                public void onDisconnected(String reason) {
                    Gdx.app.log("Multiplayer", "Disconnected: " + reason);
                    Gdx.app.postRunnable(() -> {
                        // Clean up remote players
                        for (RemotePlayer player : remotePlayers.values()) {
                            player.dispose();
                        }
                        remotePlayers.clear();
                        // Reset entity manager to single player mode
                        entityManager.resetNetworkMode();
                        multiplayerMenu.setStatus(
                            "Disconnected: " + reason,
                            true
                        );
                    });
                }

                @Override
                public void onConnectionFailed(String reason) {
                    Gdx.app.log("Multiplayer", "Connection failed: " + reason);
                    Gdx.app.postRunnable(() -> {
                        multiplayerMenu.setStatus("Failed: " + reason, true);
                    });
                }
            }
        );
    }

    /**
     * Setup multiplayer menu callbacks.
     */
    private void setupMultiplayerMenu() {
        multiplayerMenu.setListener(
            new MultiplayerMenu.MenuListener() {
                @Override
                public void onHostGame(
                    int port,
                    String playerName,
                    boolean enableUPnP
                ) {
                    Gdx.app.log(
                        "Multiplayer",
                        "Hosting game on port " +
                            port +
                            " (UPnP: " +
                            enableUPnP +
                            ")"
                    );

                    // Initialize game world with random seed for hosting
                    long seed =
                        com.badlogic.gdx.math.MathUtils.random.nextLong();
                    initializeGameWorld(seed);
                    gameState = GameState.PLAYING; // Switch to playing state (though menu might still be overlay)

                    if (networkManager.hostGame(port, worldSeed, playerName)) {
                        // Set entity manager to host mode (simulate and broadcast)
                        entityManager.setNetworkManager(networkManager);
                        entityManager.setNetworkMode(true, false);
                        multiplayerMenu.showConnected(
                            "Hosting on port " + port
                        );

                        // Start LAN discovery broadcasting
                        multiplayerMenu.startLANBroadcasting(
                            "Blocky Cubes - " + playerName,
                            port,
                            playerName,
                            worldSeed
                        );

                        // Try UPnP port forwarding if enabled
                        if (enableUPnP) {
                            multiplayerMenu.setUPnPInfo(
                                "",
                                "Discovering UPnP..."
                            );
                            upnpManager.discoverAsync(
                                new UPnPManager.UPnPListener() {
                                    @Override
                                    public void onDiscoveryComplete(
                                        boolean success,
                                        String externalIP
                                    ) {
                                        if (success) {
                                            Gdx.app.log(
                                                "UPnP",
                                                "Found gateway, opening port " +
                                                    port
                                            );
                                            upnpManager.openPortAsync(
                                                port,
                                                this
                                            );
                                        } else {
                                            multiplayerMenu.setUPnPInfo(
                                                "",
                                                "UPnP not available (LAN only)"
                                            );
                                        }
                                    }

                                    @Override
                                    public void onPortMapped(
                                        boolean success,
                                        int mappedPort,
                                        String message
                                    ) {
                                        if (success) {
                                            String extIP =
                                                upnpManager.getExternalIPAddress();
                                            multiplayerMenu.setUPnPInfo(
                                                extIP,
                                                "Port " +
                                                    mappedPort +
                                                    " forwarded via UPnP"
                                            );
                                            Gdx.app.log(
                                                "UPnP",
                                                "Public hosting enabled! External IP: " +
                                                    extIP
                                            );
                                        } else {
                                            multiplayerMenu.setUPnPInfo(
                                                "",
                                                "UPnP port forward failed"
                                            );
                                        }
                                    }

                                    @Override
                                    public void onPortUnmapped(
                                        boolean success,
                                        int unmappedPort
                                    ) {}
                                }
                            );
                        }
                    } else {
                        multiplayerMenu.setStatus("Failed to host", true);
                    }
                }

                @Override
                public void onJoinGame(
                    String host,
                    int port,
                    String playerName
                ) {
                    Gdx.app.log("Multiplayer", "Joining " + host + ":" + port);
                    multiplayerMenu.setStatus("Connecting...", false);
                    if (!networkManager.joinGame(host, port, playerName)) {
                        multiplayerMenu.setStatus("Failed to connect", true);
                    }
                }

                @Override
                public void onDisconnect() {
                    Gdx.app.log("Multiplayer", "Disconnecting");
                    // Stop LAN broadcasting
                    multiplayerMenu.stopLANBroadcasting();
                    // Close UPnP ports if they were opened
                    upnpManager.closePortsAsync(null);
                    networkManager.disconnect();
                    for (RemotePlayer player : remotePlayers.values()) {
                        player.dispose();
                    }
                    remotePlayers.clear();
                    // Reset entity manager to single player mode
                    entityManager.resetNetworkMode();
                    multiplayerMenu.hide();
                }
            }
        );
    }

    /**
     * Setup pause menu callbacks.
     */
    private void setupPauseMenu() {
        pauseMenu.setListener(
            new PauseMenu.PauseMenuListener() {
                @Override
                public void onContinue() {
                    resumeGame();
                }

                @Override
                public void onSave() {
                    saveWorld();
                    // Don't close the pause menu, player can continue or save again
                    Gdx.app.log("Game", "World saved!");
                }

                @Override
                public void onSaveAndExit() {
                    saveWorld();
                    Gdx.app.log("Game", "World saved, returning to menu...");

                    // Return to main menu
                    unloadWorld();
                    gameState = GameState.MENU;
                    mainMenu.setVisible(true);
                    pauseMenu.close();
                    Gdx.input.setCursorCatched(false);
                    // Restart menu music when returning to main menu
                    if (soundManager != null) {
                        soundManager.startLoop("menu1.wav", menuMusicVolume);
                    }
                }
            }
        );
    }

    /**
     * Unload world resources and reset game state.
     */
    private void unloadWorld() {
        if (world != null) world.dispose();
        world = null;

        if (entityManager != null) entityManager.dispose();
        entityManager = null;

        if (skyRenderer != null) skyRenderer.dispose();
        skyRenderer = null;

        if (networkManager != null) {
            // Disconnect if needed
            if (networkManager.isConnected()) {
                networkManager.disconnect();
            }
            // Dispose remote players
            for (RemotePlayer player : remotePlayers.values()) {
                player.dispose();
            }
            remotePlayers.clear();
        }

        // Reset player health for next game
        playerHealth = PLAYER_MAX_HEALTH;

        // Clean up other disposables if they are recreated in startGame()
        if (modelBatch != null) modelBatch.dispose();
        if (entityBatch != null) entityBatch.dispose();
        // shaderProvider and entityShaderProvider are also recreated in startGame

        // Note: We keep mainMenu, font, spriteBatch, etc. alive.
    }

    /**
     * Setup seed reset menu callbacks.
     */
    private void setupSeedResetMenu() {
        seedResetMenu.setListener(
            new SeedResetMenu.SeedResetListener() {
                @Override
                public void onConfirmReset() {
                    resetWorld();
                }

                @Override
                public void onCancel() {
                    resumeGame();
                }
            }
        );
    }

    /**
     * Save the current world state.
     */
    private void saveWorld() {
        if (world == null) {
            Gdx.app.error("Save", "Cannot save: world is null");
            return;
        }

        try {
            WorldSaveManager saveManager = world.getSaveManager();
            int blockChangeCount = saveManager.getModificationCount();

            // Save world data including player position, rotation, and time
            saveManager.save(worldSeed, playerPos, yaw, pitch, timeOfDay);

            Gdx.app.log(
                "Save",
                "World saved successfully with " +
                    blockChangeCount +
                    " block changes"
            );
        } catch (Exception e) {
            Gdx.app.error("Save", "Failed to save world: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Reset the world with a new random seed.
     */
    private void resetWorld() {
        try {
            // Generate new random seed
            worldSeed = com.badlogic.gdx.math.MathUtils.random.nextLong();
            Gdx.app.log("Reset", "New seed: " + worldSeed);

            // Delete the save file
            WorldSaveManager saveManager = world.getSaveManager();
            saveManager.deleteSave();
            Gdx.app.log("Reset", "Deleted level.dat");

            // Restart the application to generate new world
            Gdx.app.log("Reset", "Restarting with new seed...");
            Gdx.app.exit();
        } catch (Exception e) {
            Gdx.app.error("Reset", "Failed to reset world: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Update remote player positions from network data.
     */
    private void updateRemotePlayers() {
        for (Map.Entry<
            Integer,
            NetworkManager.RemotePlayerData
        > entry : networkManager.getRemotePlayers().entrySet()) {
            RemotePlayer player = remotePlayers.get(entry.getKey());
            if (player != null) {
                player.updateFromNetworkData(entry.getValue());
            }
        }
    }

    /**
     * Recreate the world with a new seed (when joining as client).
     */
    private void recreateWorldWithSeed(long newSeed) {
        Gdx.app.log("Multiplayer", "Recreating world with seed: " + newSeed);

        // Initialize everything with the new seed
        initializeGameWorld(newSeed);

        // Set update remote entities flag or network mode?
        // initializeGameWorld resets entityManager.
        // We need to re-apply network mode for client
        // This is done in onConnected callback already?
        // onConnected calls recreateWorldWithSeed THEN sets network mode.
        // So just initializeGameWorld is enough.

        // Ensure game state is PLAYING
        gameState = GameState.PLAYING;
    }

    private void handleMouseLook() {
        if (!Gdx.input.isCursorCatched()) return;

        float deltaX = Gdx.input.getDeltaX() * mouseSensitivity;
        // Invert Y so moving mouse up looks up (screen Y increases downward).
        float deltaY = -Gdx.input.getDeltaY() * mouseSensitivity;

        yaw = (yaw + deltaX) % 360f;
        pitch = MathUtils.clamp(pitch + deltaY, -89f, 89f);
        updateCameraDirectionFromAngles();
    }

    private void handleMovement(float delta) {
        float speed = moveSpeed;
        if (debugFlyMode) speed *= 2f; // Fly mode is faster

        // Forward movement ignores pitch to mimic Minecraft-like ground movement.
        forward.set(cam.direction.x, 0f, cam.direction.z).nor();
        right.set(forward).crs(Vector3.Y).nor();

        float moveX = 0f;
        float moveZ = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.W)) {
            moveX += forward.x;
            moveZ += forward.z;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S)) {
            moveX -= forward.x;
            moveZ -= forward.z;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D)) {
            moveX += right.x;
            moveZ += right.z;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.A)) {
            moveX -= right.x;
            moveZ -= right.z;
        }

        // Mobile Movement
        if ((isMobile || forceMobileUI) && mobileUI != null) {
            float knobX = mobileUI.getKnobX();
            float knobY = mobileUI.getKnobY();
            moveX += forward.x * knobY + right.x * knobX;
            moveZ += forward.z * knobY + right.z * knobX;
        }

        float moveY = 0f;
        if (debugFlyMode) {
            if (Gdx.input.isKeyPressed(Input.Keys.SPACE) || ((isMobile || forceMobileUI) && mobileUI != null && mobileUI.isJumpPressed())) moveY += speed;
            if (
                Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) ||
                Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT)
            ) moveY -= speed;
        } else if (onGround && (Gdx.input.isKeyPressed(Input.Keys.SPACE) || ((isMobile || forceMobileUI) && mobileUI != null && mobileUI.isJumpPressed()))) {
            velocity.y = jumpStrength;
            onGround = false;
        }

        Vector3 moveDir = new Vector3(moveX, moveY, moveZ);
        if (moveDir.len2() > 0f) {
            moveDir.nor();
            velocity.x = moveDir.x * speed;
            velocity.z = moveDir.z * speed;
            if (debugFlyMode) velocity.y = moveDir.y * speed;
        } else {
            velocity.x = 0f;
            velocity.z = 0f;
            if (debugFlyMode) velocity.y = 0f;
        }
    }

    private void updateCameraDirectionFromAngles() {
        float cosPitch = MathUtils.cosDeg(pitch);
        cam.direction
            .set(
                MathUtils.cosDeg(yaw) * cosPitch,
                MathUtils.sinDeg(pitch),
                MathUtils.sinDeg(yaw) * cosPitch
            )
            .nor();
        cam.up.set(Vector3.Y);
        cam.update(true);
    }

    private void updateDayNightCycle(float delta) {
        timeOfDay = (timeOfDay + delta / dayLengthSeconds) % 1f;
        applyDayNightVisuals();
    }

    private void applyDayNightVisuals() {
        // Use sun height from sky renderer for more accurate lighting
        float sunHeight = skyRenderer.getSunHeight(timeOfDay);

        // Day factor based on sun height
        // sunHeight ranges from -1 (below horizon) to 1 (zenith)
        // We want dayFactor to be 1 when sun is high, 0 when below horizon
        float dayFactor = MathUtils.clamp((sunHeight + 0.3f) / 1.3f, 0f, 1f);

        float skyLight = 0.2f + 0.8f * dayFactor;
        shaderProvider.setGlobalLight(skyLight);
        if (world != null) world.setGlobalSkyLight(skyLight);

        // Sky colors based on sun position
        float r, g, b;

        if (sunHeight > 0.1f) {
            // Day sky - bright blue
            float dayR = 0.55f,
                dayG = 0.7f,
                dayB = 0.9f;
            r = dayR;
            g = dayG;
            b = dayB;
        } else if (sunHeight > -0.1f) {
            // Sunrise/sunset - orange/pink gradient
            float t = (sunHeight + 0.1f) / 0.2f; // 0 at -0.1, 1 at 0.1

            // Blend from night -> sunset -> day
            float sunsetR = 0.9f,
                sunsetG = 0.5f,
                sunsetB = 0.3f;
            float dayR = 0.55f,
                dayG = 0.7f,
                dayB = 0.9f;
            float nightR = 0.05f,
                nightG = 0.07f,
                nightB = 0.15f;

            if (t < 0.5f) {
                // Night to sunset
                float t2 = t * 2f;
                r = nightR + (sunsetR - nightR) * t2;
                g = nightG + (sunsetG - nightG) * t2;
                b = nightB + (sunsetB - nightB) * t2;
            } else {
                // Sunset to day
                float t2 = (t - 0.5f) * 2f;
                r = sunsetR + (dayR - sunsetR) * t2;
                g = sunsetG + (dayG - sunsetG) * t2;
                b = sunsetB + (dayB - sunsetB) * t2;
            }
        } else {
            // Night sky - dark blue
            float nightR = 0.05f,
                nightG = 0.07f,
                nightB = 0.15f;
            r = nightR;
            g = nightG;
            b = nightB;
        }

        // Apply subtle biome tinting to the sky during daytime
        if (sunHeight > 0f) {
            Color biomeTint = world.getBiomeTintAt(playerPos.x, playerPos.z);
            float biomeInfluence = 0.15f * dayFactor; // Subtle influence, stronger during day
            r = r * (1f - biomeInfluence) + (r * biomeTint.r) * biomeInfluence;
            g = g * (1f - biomeInfluence) + (g * biomeTint.g) * biomeInfluence;
            b = b * (1f - biomeInfluence) + (b * biomeTint.b) * biomeInfluence;
        }

        // Pass sky color and ambient light to shader for advanced lighting
        shaderProvider.setSkyColor(r, g, b);
        shaderProvider.setAmbientLight(skyLight);

        // Update main fog color to match sky
        fogColor.set(r, g, b, 1.0f);

        // Set up fog based on render distance (Minecraft-style depth fog)
        // renderDistance is in chunks, each chunk is 16 blocks, each block is blockSize units
        float renderDistanceUnits = renderDistance * 16f * blockSize;
        float fogStart = renderDistanceUnits * 0.5f; // Start fog at 50% for better coverage
        float fogEnd = renderDistanceUnits * 0.98f; // End fog just before render distance edge
        
        // Update shader fog
        shaderProvider.setFogDistance(fogStart, fogEnd);
        shaderProvider.setFogColor(r, g, b);

        // Apply same fog settings to entities
        entityShaderProvider.setFogDistance(fogStart, fogEnd);
        entityShaderProvider.setFogColor(r, g, b);

        // Clouds: smooth day/night color (white at day, dark blue at night); fog = fade into sky
        if (cloudRenderer != null) {
            cloudRenderer.setFog(100f, 1000f, fogColor);
            float cloudR = r * (1f - dayFactor) + 1f * dayFactor;
            float cloudG = g * (1f - dayFactor) + 1f * dayFactor;
            float cloudB = b * (1f - dayFactor) + 1f * dayFactor;
            cloudRenderer.setCloudColor(cloudR, cloudG, cloudB);
        }

        // Update sky renderer with atmospheric fog parameters that start closer
        // This creates layered fog: atmospheric fog covers distant terrain fog
        if (skyRenderer != null) {
            float atmosphericFogStart = renderDistanceUnits * 0.25f; // Start much closer for better coverage
            float atmosphericFogEnd = renderDistanceUnits * 0.85f; // End before terrain fog fully opaque
            skyRenderer.setFogParameters(
                atmosphericFogStart,
                atmosphericFogEnd,
                r,
                g,
                b
            );
        }

        Gdx.gl.glClearColor(r, g, b, 1f);
    }

    /** Returns the current look direction (useful for future raycasting). */
    public Vector3 getLookDirection() {
        return cam.direction.cpy();
    }
    
    /** Get the current menu music volume (0.0 to 1.0). */
    public float getMenuMusicVolume() {
        return menuMusicVolume;
    }
    
    /** Set the menu music volume (0.0 to 1.0). */
    public void setMenuMusicVolume(float volume) {
        this.menuMusicVolume = Math.max(0.0f, Math.min(1.0f, volume));
        // Update the volume if menu music is currently playing
        if (gameState == GameState.MENU && soundManager != null) {
            soundManager.setLoopVolume("menu1.wav", this.menuMusicVolume);
        }
    }

    /**
     * Handle block interaction from a touch/tap on mobile.
     */
    private void handleTouchInteraction(float screenX, float screenY) {
        if (gamePaused) return;

        Ray ray = cam.getPickRay(screenX, screenY);
        BlockHit hit = raycaster.cast(ray, world, 7f * blockSize);
        
        if (hit != null) {
            if (selectedBlockType != BlockWorld.BLOCK_AIR) {
                // Try to place block
                if (hit.hasLastEmpty) {
                    int tx = hit.lastEmptyX;
                    int ty = hit.lastEmptyY;
                    int tz = hit.lastEmptyZ;
                    
                    // Don't place inside player
                    if (!isPlayerInside(tx, ty, tz)) {
                        world.setBlock(tx, ty, tz, selectedBlockType);
                        consumeSelectedItem();
                        soundManager.playSound3D("place.mp3", new Vector3(tx * blockSize, ty * blockSize, tz * blockSize));
                        if (networkManager.isConnected()) {
                            networkManager.sendBlockPlace(tx, ty, tz, selectedBlockType);
                        }
                    }
                }
            } else {
                // Break block
                world.setBlock(hit.hitX, hit.hitY, hit.hitZ, BlockWorld.BLOCK_AIR);
                soundManager.playSound3D("break.mp3", new Vector3(hit.hitX * blockSize, hit.hitY * blockSize, hit.hitZ * blockSize));
                if (networkManager.isConnected()) {
                    networkManager.sendBlockBreak(hit.hitX, hit.hitY, hit.hitZ);
                }
            }
        }
    }

    private boolean isPlayerInside(int x, int y, int z) {
        float bX = x * blockSize;
        float bY = y * blockSize;
        float bZ = z * blockSize;

        // Player AABB
        float pMinX = playerPos.x - playerWidth / 2f;
        float pMaxX = playerPos.x + playerWidth / 2f;
        float pMinY = playerPos.y - eyeHeight; // Bottom of feet
        float pMaxY = playerPos.y + (playerHeight - eyeHeight);
        float pMinZ = playerPos.z - playerDepth / 2f;
        float pMaxZ = playerPos.z + playerDepth / 2f;

        // Block AABB
        float bMinX = bX;
        float bMaxX = bX + blockSize;
        float bMinY = bY;
        float bMaxY = bY + blockSize;
        float bMinZ = bZ;
        float bMaxZ = bZ + blockSize;

        return pMaxX > bMinX && pMinX < bMaxX &&
               pMaxY > bMinY && pMinY < bMaxY &&
               pMaxZ > bMinZ && pMinZ < bMaxZ;
    }

    private void handleBlockInteractions() {
        boolean left = Gdx.input.isButtonPressed(Input.Buttons.LEFT); // Held down for breaking
        boolean right = Gdx.input.isButtonJustPressed(Input.Buttons.RIGHT); // Click for placing

        // Reset breaking if not holding left click
        if (!left) {
            isBreaking = false;
            currentBreakTime = 0f;
            // Ensure animation stops when button is released
            if (
                handAnimation != null &&
                handAnimation.current != null &&
                handAnimation.current.animation.id.equals("punch") &&
                handAnimation.current.loopCount == -1
            ) {
                handAnimation.setAnimation(null);
            }
        }

        if (!left && !right) return;

        Ray ray = cam.getPickRay(
            Gdx.graphics.getWidth() * 0.5f,
            Gdx.graphics.getHeight() * 0.5f
        );
        BlockHit hit = raycaster.cast(ray, world, 7f * blockSize);
        if (hit == null) {
            // Stop animation if we're not hitting anything
            if (
                handAnimation != null &&
                handAnimation.current != null &&
                handAnimation.current.animation.id.equals("punch")
            ) {
                handAnimation.setAnimation(null);
            }
            return;
        }

        if (left) {
            // Check if we hit an entity first
            if (handleEntityHit(ray)) {
                // Stop animation if we hit an entity
                if (
                    handAnimation != null &&
                    handAnimation.current != null &&
                    handAnimation.current.animation.id.equals("punch")
                ) {
                    handAnimation.setAnimation(null);
                }
                return; // Entity was hit, don't break blocks
            }

            // Start or continue breaking block
            boolean breakingNewBlock =
                !isBreaking ||
                breakingBlockX != hit.hitX ||
                breakingBlockY != hit.hitY ||
                breakingBlockZ != hit.hitZ;

            if (breakingNewBlock) {
                // Started breaking a new block
                isBreaking = true;
                breakingBlockX = hit.hitX;
                breakingBlockY = hit.hitY;
                breakingBlockZ = hit.hitZ;
                currentBreakTime = 0f;
                int type = world.getBlock(hit.hitX, hit.hitY, hit.hitZ);
                currentBlockHardness = getBlockHardness(type);
            }

            // Trigger punch animation for breaking (looping) if we are in breaking state
            if (isBreaking && handAnimation != null) {
                if (
                    handAnimation.current == null ||
                    !handAnimation.current.animation.id.equals("punch")
                ) {
                    handAnimation.setAnimation("punch", -1);
                }
            }

            // Advance breaking progress
            currentBreakTime += Gdx.graphics.getDeltaTime();

            // Allow creative breaking for debugging (optional, but good for testing)
            // if (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)) currentBreakTime += 10f;

            if (currentBreakTime >= currentBlockHardness) {
                // Break the block!
                int blockType = world.getBlock(hit.hitX, hit.hitY, hit.hitZ);
                if (blockType != BlockWorld.BLOCK_WATER) {
                    // Handle bed breaking (break both halves)
                    if (BlockWorld.isBed(blockType)) {
                        breakBed(hit.hitX, hit.hitY, hit.hitZ, blockType);
                    } else {
                        // Regular block breaking
                        world.setBlock(
                            hit.hitX,
                            hit.hitY,
                            hit.hitZ,
                            BlockWorld.BLOCK_AIR
                        );
                        
                        // Drop item entity
                        if (itemDropManager != null) {
                            System.out.println("DEBUG: Breaking block at " + hit.hitX + "," + hit.hitY + "," + hit.hitZ + " Type: " + blockType);
                            itemDropManager.dropBlockBreak(blockType, hit.hitX, hit.hitY, hit.hitZ);
                        }
                        
                        // Send to network
                        if (networkManager.isConnected()) {
                            networkManager.sendBlockBreak(
                                hit.hitX,
                                hit.hitY,
                                hit.hitZ
                            );
                        }
                        soundManager.playSound3D(
                            "break.mp3",
                            new Vector3(
                                hit.hitX * blockSize,
                                hit.hitY * blockSize,
                                hit.hitZ * blockSize
                            )
                        );
                    }
                }
                // Reset breaking state and stop animation
                isBreaking = false;
                currentBreakTime = 0f;
                if (handAnimation != null) {
                    handAnimation.setAnimation(null);
                }
            }
        } else {
            // Not holding left click - state already reset at top
        }

        // Handle right click placement (separate logic block)
        if (right && hit.hasLastEmpty) {
            // Trigger punch animation for placing (once)
            if (handAnimation != null) {
                handAnimation.setAnimation("punch", 1);
            }

            // Check if placing a bed
            if (BlockWorld.isBed(selectedBlockType)) {
                placeBed(hit.lastEmptyX, hit.lastEmptyY, hit.lastEmptyZ);
            } else {
                // Regular block placement
                int blockType = selectedBlockType;
                world.setBlock(
                    hit.lastEmptyX,
                    hit.lastEmptyY,
                    hit.lastEmptyZ,
                    blockType
                );

                // Reduce quantity from hotbar
                consumeSelectedItem();

                // Send to network
                if (networkManager.isConnected()) {
                    networkManager.sendBlockPlace(
                        hit.lastEmptyX,
                        hit.lastEmptyY,
                        hit.lastEmptyZ,
                        blockType
                    );
                }
                soundManager.playSound3D(
                    "place.mp3",
                    new Vector3(
                        hit.lastEmptyX * blockSize,
                        hit.lastEmptyY * blockSize,
                        hit.lastEmptyZ * blockSize
                    )
                );
            }
        }
    }

    /**
     * Place a bed with two-block validation.
     * Head block goes at the clicked position, foot block extends in the facing direction.
     */
    private void placeBed(int headX, int headY, int headZ) {
        // Determine facing direction from camera
        BedEntity.Facing facing = getFacingFromCamera();

        // Calculate foot position based on facing
        int footX = headX + facing.offsetX;
        int footY = headY;
        int footZ = headZ + facing.offsetZ;

        // Validate placement conditions
        if (!canPlaceBed(headX, headY, headZ, footX, footY, footZ)) {
            Gdx.app.log(
                "Bed",
                "Cannot place bed - insufficient space or invalid location"
            );
            return;
        }

        // Create bed block types with facing information
        int headBlockType = BedEntity.createBlockType(true, facing); // true = head
        int footBlockType = BedEntity.createBlockType(false, facing); // false = foot

        // Place both bed blocks
        world.setBlock(headX, headY, headZ, headBlockType);
        world.setBlock(footX, footY, footZ, footBlockType);

        // Add bed model instances to renderer
        bedManager.addBed(headX, headY, headZ, headBlockType);
        bedManager.addBed(footX, footY, footZ, footBlockType);

        // Reduce quantity from hotbar
        consumeSelectedItem();

        // Send to network
        if (networkManager.isConnected()) {
            networkManager.sendBlockPlace(headX, headY, headZ, headBlockType);
            networkManager.sendBlockPlace(footX, footY, footZ, footBlockType);
        }

        // Play placement sound
        soundManager.playSound3D(
            "place.mp3",
            new Vector3(headX * blockSize, headY * blockSize, headZ * blockSize)
        );

        Gdx.app.log(
            "Bed",
            "Placed bed facing " +
                facing +
                " at (" +
                headX +
                "," +
                headY +
                "," +
                headZ +
                ")"
        );
    }

    /**
     * Break a bed and remove both halves.
     */
    private void breakBed(int x, int y, int z, int blockType) {
        // Get facing direction from the bed block type
        BedEntity.Facing facing = BedEntity.getFacing(blockType);

        // Determine which half we're breaking and find the other half
        int otherX = x,
            otherY = y,
            otherZ = z;

        if (BedEntity.isHead(blockType)) {
            // Breaking head, find foot
            otherX = x - facing.offsetX;
            otherZ = z - facing.offsetZ;
        } else {
            // Breaking foot, find head
            otherX = x + facing.offsetX;
            otherZ = z + facing.offsetZ;
        }

        // Break both halves
        world.setBlock(x, y, z, BlockWorld.BLOCK_AIR);

        // Drop bed item
        if (itemDropManager != null) {
            itemDropManager.dropBlockBreak(BlockWorld.BLOCK_BED_HEAD, x, y, z);
        }

        // Remove bed model instances
        bedManager.removeBed(x, y, z);

        // Check if the other half exists and is a bed
        int otherBlockType = world.getBlock(otherX, otherY, otherZ);
        if (BlockWorld.isBed(otherBlockType)) {
            world.setBlock(otherX, otherY, otherZ, BlockWorld.BLOCK_AIR);
            bedManager.removeBed(otherX, otherY, otherZ);
        }

        // Send to network for both blocks
        if (networkManager.isConnected()) {
            networkManager.sendBlockBreak(x, y, z);
            if (BlockWorld.isBed(otherBlockType)) {
                networkManager.sendBlockBreak(otherX, otherY, otherZ);
            }
        }

        // Play break sound
        soundManager.playSound3D(
            "break.mp3",
            new Vector3(x * blockSize, y * blockSize, z * blockSize)
        );

        Gdx.app.log("Bed", "Broke bed at (" + x + "," + y + "," + z + ")");
    }

    /**
     * Get facing direction from camera orientation.
     */
    private BedEntity.Facing getFacingFromCamera() {
        // Get camera direction and determine closest cardinal direction
        Vector3 dir = cam.direction.cpy();
        dir.y = 0; // Ignore vertical component

        float angle =
            MathUtils.atan2(dir.x, dir.z) * MathUtils.radiansToDegrees;

        // Normalize angle to 0-360
        angle = (angle + 360) % 360;

        // Determine cardinal direction (45-degree sectors)
        if (angle >= 315 || angle < 45) return BedEntity.Facing.SOUTH;
        else if (angle >= 45 && angle < 135) return BedEntity.Facing.WEST;
        else if (angle >= 135 && angle < 225) return BedEntity.Facing.NORTH;
        else return BedEntity.Facing.EAST;
    }

    /**
     * Check if bed can be placed at the given positions.
     */
    private boolean canPlaceBed(
        int headX,
        int headY,
        int headZ,
        int footX,
        int footY,
        int footZ
    ) {
        // Check if both positions are within world bounds
        if (headY < 0 || headY >= 256 || footY < 0 || footY >= 256) {
            return false;
        }

        // Check if both positions are empty
        if (world.getBlock(headX, headY, headZ) != BlockWorld.BLOCK_AIR) {
            return false;
        }
        if (world.getBlock(footX, footY, footZ) != BlockWorld.BLOCK_AIR) {
            return false;
        }

        // Check if blocks below are solid (beds need solid support)
        if (
            headY > 0 &&
            world.getBlock(headX, headY - 1, headZ) == BlockWorld.BLOCK_AIR
        ) {
            return false;
        }
        if (
            footY > 0 &&
            world.getBlock(footX, footY - 1, footZ) == BlockWorld.BLOCK_AIR
        ) {
            return false;
        }

        return true;
    }

    private float getBlockHardness(int blockType) {
        switch (blockType) {
            case BlockWorld.BLOCK_DIRT:
                return 2.5f;
            case BlockWorld.BLOCK_WOOD:
                return 6f;
            case BlockWorld.BLOCK_LEAVES:
                return 0.5f; // Leaves/foliage
            case BlockWorld.BLOCK_GRASS_TERRAIN:
                return 0.6f; // Grassy ground surface
            case BlockWorld.BLOCK_LIGHT_SOURCE:
                return 1f;
            case BlockWorld.BLOCK_GLASS:
                return 0.3f;
            case BlockWorld.BLOCK_SAND:
                return 0.8f;
            default:
                return 1.0f; // Default hardness (air, water, etc.)
        }
    }

    private void drawBreakOverlay(int x, int y, int z, float progress) {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        shapeRenderer.setProjectionMatrix(cam.combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);

        // Draw black box with increasing opacity
        // Max opacity 0.7 so we can still see the block
        float alpha = MathUtils.clamp(progress * 0.7f, 0f, 0.7f);
        shapeRenderer.setColor(0f, 0f, 0f, alpha);

        // Small offset to render slightly outside the block to prevent z-fighting
        float epsilon = 0.05f;
        float bx = x * blockSize - epsilon;
        float by = y * blockSize - epsilon;
        float bz = z * blockSize - epsilon;
        float size = blockSize + epsilon * 2f;

        // LibGDX ShapeRenderer.box(x, y, z, width, height, depth)
        // draws a box from (x,y,z) extending in positive directions
        shapeRenderer.box(bx, by, bz + size, size, size, size);

        shapeRenderer.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /**
     * Check if the player's ray hits an entity and handle the hit.
     * @param ray The player's view ray
     * @return true if an entity was hit, false otherwise
     */
    private boolean handleEntityHit(Ray ray) {
        // Get player position (eye level)
        Vector3 playerEyePos = new Vector3(
            playerPos.x,
            playerPos.y + eyeHeight,
            playerPos.z
        );
        Vector3 rayDir = ray.direction.cpy().nor();

        // Check all entities for hit using proper raycasting
        for (com.blocky.cubes.entity.Entity entity : entityManager.getEntities()) {
            if (entity.isEntityDead()) continue;

            // Check if entity is within hit distance (5 blocks)
            float maxHitDistance = 5f * blockSize;
            if (entity.checkHit(playerEyePos, rayDir, maxHitDistance)) {
                // Entity was hit! Apply knockback
                Vector3 hitDirection = entity
                    .getPosition()
                    .cpy()
                    .sub(playerEyePos);
                float knockbackStrength = 50f; // MUCH stronger knockback force
                int damage = 1; // Each punch deals 1 damage

                entity.onHit(hitDirection, knockbackStrength, damage);

                // Send hit to network if connected (host mode only)
                if (networkManager.isConnected() && networkManager.isServer()) {
                    // For now, just log the hit. Entity hit sync would need additional network packets.
                    Gdx.app.log(
                        "Network",
                        "Entity hit by player (not synced to clients yet)"
                    );
                }

                Gdx.app.log(
                    "Entity",
                    "Hit entity at " +
                        entity.getPosition() +
                        " with knockback " +
                        knockbackStrength +
                        " and damage " +
                        damage
                );
                return true;
            }
        }

        // Check remote players too
        for (RemotePlayer remotePlayer : remotePlayers.values()) {
            // Check if remote player is within hit distance using proper raycasting
            float maxHitDistance = 5f * blockSize;
            Vector3 remotePos = remotePlayer.getPosition();
            float distance = remotePos.dst(playerEyePos);

            if (distance <= maxHitDistance) {
                // Proper ray-sphere intersection check
                Vector3 toPlayer = remotePos.cpy().sub(playerEyePos);
                float dot = rayDir.dot(toPlayer.nor());

                if (dot > 0) {
                    // Player is in front of us
                    float perpendicularDistance =
                        toPlayer.len() * (float) Math.sqrt(1 - dot * dot);
                    float playerRadius = 0.3f * blockSize; // Approximate player radius

                    if (perpendicularDistance <= playerRadius) {
                        // Remote player was hit! Apply knockback
                        Vector3 hitDirection = remotePlayer
                            .getPosition()
                            .cpy()
                            .sub(playerEyePos);
                        float knockbackStrength = 25f; // Increased knockback force
                        int damage = 1; // Each punch deals 1 damage

                        // For remote players, we can't directly modify them, but we can send a hit message
                        if (networkManager.isConnected()) {
                            // Send a message to the remote player (would need additional network packet)
                            Gdx.app.log(
                                "Network",
                                "Player hit remote player " +
                                    remotePlayer.getPlayerName() +
                                    " with knockback " +
                                    knockbackStrength +
                                    " and damage " +
                                    damage
                            );
                        }

                        Gdx.app.log(
                            "RemotePlayer",
                            "Hit remote player " +
                                remotePlayer.getPlayerName() +
                                " with knockback " +
                                knockbackStrength +
                                " and damage " +
                                damage
                        );
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void handleBlockSelection() {
        if (
            Gdx.input.isKeyJustPressed(Input.Keys.NUM_0) ||
            Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_0)
        ) {
            isHandMode = true;
            selectedBlockType = -1;
        } else {
            // Check keys 1-9
            for (int i = 0; i < 9; i++) {
                if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1 + i) || 
                    Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_1 + i)) {
                    
                    hotbar.setSelectedSlot(i);
                    Item selected = hotbar.getSelectedItem();
                    
                    if (selected != null && !selected.isEmpty()) {
                        selectedBlockType = selected.getBlockType();
                        isHandMode = false;
                    } else {
                        // Slot is empty, maybe switch to hand mode?
                        // Or just select the empty slot but stay in hand mode
                        selectedBlockType = -1;
                        isHandMode = true;
                    }
                    break;
                }
            }
        }

        // Mouse wheel for hotbar selection
        // (This behavior might be partially handled in hotbar.handleInput() 
        // but we need to sync selectedBlockType here too if we use that)

        // VSync Toggle
        if (Gdx.input.isKeyJustPressed(Input.Keys.V)) {
            vSyncEnabled = !vSyncEnabled;
            Gdx.graphics.setVSync(vSyncEnabled);
            Gdx.app.log("Settings", "VSync: " + (vSyncEnabled ? "ON" : "OFF"));
        }
    }

    /**
     * Handle mouse clicks within the inventory UI to move items.
     */
    private void handleInventoryInput(float guiLeft, float guiTop) {
        if (!Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) return;

        float mouseX = Gdx.input.getX();
        float mouseY = Gdx.graphics.getHeight() - Gdx.input.getY();

        // Get slot at mouse position
        int slotIndex = inventoryRenderer.getInventorySlotAt(mouseX, mouseY, guiLeft, guiTop);
        
        if (slotIndex != -1) {
            InventorySlot slot = playerInventory.getSlot(slotIndex);
            
            if (cursorItem == null || cursorItem.isEmpty()) {
                // Pick up item from slot
                if (!slot.isEmpty()) {
                    cursorItem = slot.getItem();
                    slot.setItem(new Item(Item.ITEM_NONE));
                }
            } else {
                // Place cursor item into slot
                Item slotItem = slot.getItem();
                
                if (slotItem.isEmpty()) {
                    // Place into empty slot
                    slot.setItem(cursorItem);
                    cursorItem = null;
                } else if (slotItem.getItemType() == cursorItem.getItemType()) {
                    // Try to stack
                    int remaining = slot.addItem(cursorItem);
                    if (remaining == 0) {
                        cursorItem = null;
                    } else {
                        cursorItem.setStackSize(remaining);
                    }
                } else {
                    // Swap items
                    slot.setItem(cursorItem);
                    cursorItem = slotItem;
                }
            }
            
            // Sync selected hotbar item if we modified the hotbar area
            // (Hotbar uses the same inventory object, slots 0-8 are hotbar)
            if (slotIndex < 9 && !isHandMode && hotbar.getSelectedSlot() == slotIndex) {
                Item selected = hotbar.getSelectedItem();
                if (selected != null && !selected.isEmpty()) {
                    selectedBlockType = selected.getBlockType();
                } else {
                    selectedBlockType = -1;
                    isHandMode = true;
                }
            }
        }
    }

    private void updatePlayer(float delta) {
        if (!debugFlyMode) {
            // Gravity
            velocity.y += gravity * delta;
        }

        // Jump
        if (
            !debugFlyMode &&
            onGround &&
            Gdx.input.isKeyJustPressed(Input.Keys.SPACE)
        ) {
            velocity.y = jumpStrength;
            onGround = false;
        }

        if (debugFlyMode) {
            // No collision, move freely
            playerPos.x += velocity.x * delta;
            playerPos.y += velocity.y * delta;
            playerPos.z += velocity.z * delta;
        } else {
            // Move and collide per axis
            AxisResult moveX = resolveAxis(
                playerPos,
                velocity.x * delta,
                Axis.X
            );
            playerPos.x = moveX.value;
            AxisResult moveZ = resolveAxis(
                playerPos,
                velocity.z * delta,
                Axis.Z
            );
            playerPos.z = moveZ.value;
            AxisResult moveY = resolveAxis(
                playerPos,
                velocity.y * delta,
                Axis.Y
            );
            if (velocity.y < 0f && moveY.collided) {
                // Calculate fall damage
                if (wasFalling && !debugFlyMode) {
                    float fallDistance =
                        (lastFallStartY - playerPos.y) / blockSize;
                    if (fallDistance > FALL_DAMAGE_THRESHOLD) {
                        int damage = (int) (fallDistance -
                            FALL_DAMAGE_THRESHOLD);
                        playerHealth = Math.max(0, playerHealth - damage);
                        Gdx.app.log(
                            "Player",
                            "Fall damage: " +
                                damage +
                                " hearts (fell " +
                                fallDistance +
                                " blocks)"
                        );
                    }
                }
                wasFalling = false;
                onGround = true;
                velocity.y = 0f;
            } else if (velocity.y > 0f && moveY.collided) {
                velocity.y = 0f;
                onGround = false;
            } else {
                // Player is in the air
                if (velocity.y < 0f && !wasFalling) {
                    // Started falling
                    wasFalling = true;
                    lastFallStartY = playerPos.y;
                }
                onGround = false;
            }
            playerPos.y = moveY.value;
        }

        // --- View Bobbing ---
        float bobY = 0;
        float bobRoll = 0;
        float bobPitch = 0;

        if (onGround && !debugFlyMode) {
            // Only bob if moving horizontally
            float horizontalSpeed = (float) Math.sqrt(
                velocity.x * velocity.x + velocity.z * velocity.z
            );
            if (horizontalSpeed > 0.1f) {
                walkDistance += horizontalSpeed * delta;

                float freq = 0.4f; // Much slower frequency (was 6.0)
                float ampY = 0.015f * blockSize; // Subtler Y bob (was 0.04)
                float ampRoll = 0.6f; // Subtler sway (was 1.5)
                float ampPitch = 0.8f; // Subtler pitch (was 2.0)

                bobY = (float) Math.sin(walkDistance * freq) * ampY;
                bobRoll = (float) Math.sin(walkDistance * freq) * ampRoll;
                bobPitch =
                    Math.abs((float) Math.cos(walkDistance * freq)) * ampPitch;
            } else {
                // Slower reset to 0 when standing still if needed, but for now just snap
                // walkDistance = 0; // Keeping walkDistance cumulative for smoother waves
            }
        }

        cam.position.set(
            playerPos.x,
            playerPos.y + eyeHeight + bobY,
            playerPos.z
        );
        cam.update(true); // Update initial position and direction

        // Apply sway rotations (Roll and Pitch)
        if (bobRoll != 0 || bobPitch != 0) {
            // Sway Side-to-Side (Roll)
            cam.rotate(cam.direction, bobRoll);

            // Sway Up-Down (Pitch)
            // Need the right vector for pitch rotation
            right.set(cam.direction).crs(cam.up).nor();
            cam.rotate(right, bobPitch);

            cam.update(true);
        }
        world.update(playerPos);
    }

    private enum Axis {
        X,
        Y,
        Z,
    }

    private static class AxisResult {

        final float value;
        final boolean collided;

        AxisResult(float value, boolean collided) {
            this.value = value;
            this.collided = collided;
        }
    }

    private AxisResult resolveAxis(Vector3 pos, float delta, Axis axis) {
        if (delta == 0f) {
            float value =
                axis == Axis.X ? pos.x : axis == Axis.Y ? pos.y : pos.z;
            return new AxisResult(value, false);
        }

        float halfW = playerWidth * 0.5f;
        float halfD = playerDepth * 0.5f;
        float newX = pos.x;
        float newY = pos.y;
        float newZ = pos.z;
        if (axis == Axis.X) newX += delta;
        if (axis == Axis.Y) newY += delta;
        if (axis == Axis.Z) newZ += delta;

        float minX = newX - halfW;
        float maxX = newX + halfW;
        float minY = newY;
        float maxY = newY + playerHeight;
        float minZ = newZ - halfD;
        float maxZ = newZ + halfD;

        float blockSize = world.getBlockSize();
        int minBX = (int) Math.floor(minX / blockSize);
        int maxBX = (int) Math.floor(maxX / blockSize);
        int minBY = (int) Math.floor(minY / blockSize);
        int maxBY = (int) Math.floor(maxY / blockSize);
        int minBZ = (int) Math.floor(minZ / blockSize);
        int maxBZ = (int) Math.floor(maxZ / blockSize);

        float resolved = axis == Axis.X ? newX : axis == Axis.Y ? newY : newZ;
        boolean collided = false;

        for (int bx = minBX; bx <= maxBX; bx++) {
            for (int by = minBY; by <= maxBY; by++) {
                for (int bz = minBZ; bz <= maxBZ; bz++) {
                    if (!world.isSolid(bx, by, bz)) continue;
                    float blockMinX = bx * blockSize;
                    float blockMaxX = blockMinX + blockSize;
                    float blockMinY = by * blockSize;
                    float blockMaxY = blockMinY + blockSize;
                    float blockMinZ = bz * blockSize;
                    float blockMaxZ = blockMinZ + blockSize;

                    boolean overlap =
                        maxX > blockMinX &&
                        minX < blockMaxX &&
                        maxY > blockMinY &&
                        minY < blockMaxY &&
                        maxZ > blockMinZ &&
                        minZ < blockMaxZ;
                    if (!overlap) continue;

                    collided = true;
                    if (axis == Axis.X) {
                        if (delta > 0f) resolved = Math.min(
                            resolved,
                            blockMinX - halfW
                        );
                        else resolved = Math.max(resolved, blockMaxX + halfW);
                    } else if (axis == Axis.Y) {
                        if (delta > 0f) resolved = Math.min(
                            resolved,
                            blockMinY - playerHeight
                        );
                        else resolved = Math.max(resolved, blockMaxY);
                    } else {
                        if (delta > 0f) resolved = Math.min(
                            resolved,
                            blockMinZ - halfD
                        );
                        else resolved = Math.max(resolved, blockMaxZ + halfD);
                    }
                }
            }
        }

        float value = collided
            ? resolved
            : (axis == Axis.X ? newX : axis == Axis.Y ? newY : newZ);
        return new AxisResult(value, collided);
    }

    /**
     * Spawn an Archer entity at the player's position for debugging.
     */
    private void spawnArcherAtPlayer() {
        if (entityManager == null || playerPos == null) {
            Gdx.app.error(
                "Debug",
                "Cannot spawn Archer - entityManager or playerPos is null"
            );
            return;
        }

        Gdx.app.log(
            "Debug",
            "Spawning Archer at exact player position: " + playerPos
        );

        // Spawn Archer exactly at player's position for debugging
        Vector3 spawnPos = new Vector3(playerPos);

        Gdx.app.log("Debug", "Using exact player position: " + spawnPos);

        // Create Archer entity
        ArcherEntity archer = new ArcherEntity(
            entityManager.getWorld(),
            spawnPos.x,
            spawnPos.y,
            spawnPos.z,
            blockSize
        );

        Gdx.app.log(
            "Debug",
            "ArcherEntity created, model loaded: " + archer.isModelLoaded()
        );

        // Set up player damage callback
        archer.setPlayerDamageCallback(
            new ArcherEntity.PlayerDamageCallback() {
                @Override
                public void onPlayerDamaged(float damage) {
                    playerHealth -= (int) damage;
                    if (playerHealth <= 0) {
                        playerHealth = 0;
                        Gdx.app.log(
                            "Player",
                            "Player died from Archer damage!"
                        );
                        // Respawn logic could be added here
                    }
                    Gdx.app.log(
                        "Player",
                        "Player health: " +
                            playerHealth +
                            "/" +
                            PLAYER_MAX_HEALTH
                    );
                }
            }
        );

        // Add to entity manager
        entityManager.addEntity(archer);

        Gdx.app.log(
            "Debug",
            "Archer added to EntityManager. Total entities: " +
                entityManager.getEntityCount()
        );
    }

    /**
     * Spawn a Zombie entity at the player's position for debugging comparison.
     */
    private void spawnZombieAtPlayer() {
        if (entityManager == null || playerPos == null) {
            Gdx.app.error(
                "Debug",
                "Cannot spawn Zombie - entityManager or playerPos is null"
            );
            return;
        }

        Gdx.app.log(
            "Debug",
            "Spawning Zombie at player position: " + playerPos
        );

        // Spawn Zombie slightly in front of player
        Vector3 spawnPos = new Vector3(playerPos);
        float spawnDistance = 3f * blockSize;

        // Calculate spawn position in front of player
        spawnPos.x += Math.sin(Math.toRadians(yaw)) * spawnDistance;
        spawnPos.z -= Math.cos(Math.toRadians(yaw)) * spawnDistance;

        Gdx.app.log("Debug", "Calculated Zombie spawn position: " + spawnPos);

        // Find ground level at spawn position
        int groundY = findGroundLevel(spawnPos.x, spawnPos.z);
        if (groundY >= 0) {
            spawnPos.y = groundY + blockSize; // Spawn on ground

            Gdx.app.log("Debug", "Final Zombie spawn position: " + spawnPos);

            // Create Zombie entity using existing method
            ZombieEntity zombie = entityManager.spawnZombie(
                spawnPos.x,
                spawnPos.y,
                spawnPos.z
            );

            Gdx.app.log("Debug", "ZombieEntity created");
            Gdx.app.log(
                "Debug",
                "Zombie added to EntityManager. Total entities: " +
                    entityManager.getEntityCount()
            );
        } else {
            Gdx.app.error(
                "Debug",
                "Could not find valid ground position for Zombie spawn"
            );
        }
    }

    /**
     * Find the ground level at the given X,Z position.
     */
    private int findGroundLevel(float x, float z) {
        int blockX = (int) Math.floor(x / blockSize);
        int blockZ = (int) Math.floor(z / blockSize);

        // Scan from top down to find solid ground
        for (int y = 127; y >= 0; y--) {
            if (
                world.isSolid(blockX, y, blockZ) &&
                !world.isSolid(blockX, y + 1, blockZ)
            ) {
                return y + 1; // Return position above ground
            }
        }
        return 64; // Default height if no ground found
    }
}
