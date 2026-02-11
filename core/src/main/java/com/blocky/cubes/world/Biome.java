package com.blocky.cubes.world;

/**
 * Biome types for world generation.
 * Each biome has different terrain characteristics and block distributions.
 */
public enum Biome {
    DESERT("Desert", 1.5f, 0.1f, 0.8f), // Hot, dry, continental
    FOREST("Forest", 0.7f, 0.7f, 0.5f), // Temperate, humid, forested
    TAIGA("Taiga", -0.5f, 0.6f, 0.4f), // Cold, moderate humidity, coniferous
    PLAINS("Plains", 0.8f, 0.5f, 0.6f), // Warm, moderate, open
    TUNDRA("Tundra", -1.5f, 0.3f, 0.2f), // Very cold, dry, sparse
    MOUNTAINS("Mountains", 0.2f, 0.4f, 0.9f), // High elevation, varied temps
    OCEAN("Ocean", 0.5f, 0.6f, 0.0f); // Water-based biome

    public final String displayName;
    public final float tempTarget; // Target temperature (-2 to 2)
    public final float humidTarget; // Target humidity (0 to 1)
    public final float elevTarget; // Target elevation/continentalness (0 to 1)

    Biome(
        String displayName,
        float tempTarget,
        float humidTarget,
        float elevTarget
    ) {
        this.displayName = displayName;
        this.tempTarget = tempTarget;
        this.humidTarget = humidTarget;
        this.elevTarget = elevTarget;
    }
}
