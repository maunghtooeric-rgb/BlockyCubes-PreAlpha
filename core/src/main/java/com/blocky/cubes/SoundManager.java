package com.blocky.cubes;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Manages game sounds, including loading, 3D positioning, and looping logic.
 */
public class SoundManager implements Disposable {

    private final ObjectMap<String, Sound> sounds = new ObjectMap<>();
    private final ObjectMap<String, Long> loopingSoundIds = new ObjectMap<>();
    private final ObjectMap<String, Float> volumes = new ObjectMap<>();
    private final Vector3 listenerPos = new Vector3();
    private float listenerYaw = 0f;

    public SoundManager() {
        loadSounds();
    }

    private void loadSounds() {
        String[] soundFiles = {
            "walking_on_grass.mp3",
            "walking_on_sand.mp3",
            "walking_on_wood.mp3",
            "break.mp3",
            "place.mp3",
            "crickets.mp3",
            "raining.mp3",
            "menu1.wav",
        };

        for (String file : soundFiles) {
            try {
                Sound sound = Gdx.audio.newSound(
                    Gdx.files.internal("sounds/" + file)
                );
                sounds.put(file, sound);
                volumes.put(file, 1.0f); // Default volume
            } catch (Exception e) {
                Gdx.app.error(
                    "SoundManager",
                    "Failed to load sound: " + file,
                    e
                );
            }
        }

        // Tweak individual volumes here:
        volumes.put("walking_on_grass.mp3", 1.0f);
        volumes.put("walking_on_sand.mp3", 1.0f);
        volumes.put("walking_on_wood.mp3", 1.0f);
        volumes.put("break.mp3", 0.8f);
        volumes.put("place.mp3", 0.8f);
        volumes.put("crickets.mp3", 0.0001f);
        volumes.put("raining.mp3", 0.4f);
        volumes.put("menu1.wav", 0.7f); // Menu music volume
    }

    public void updateListener(Vector3 position, float yaw) {
        this.listenerPos.set(position);
        this.listenerYaw = yaw;
    }

    /**
     * Play a sound with 3D positioning.
     * @param soundName Name of the sound file
     * @param position 3D position of the sound source
     */
    public void playSound3D(String soundName, Vector3 position) {
        playSound3D(soundName, position, 1.0f, 1.0f);
    }

    public void playSound3D(
        String soundName,
        Vector3 position,
        float volumeScale,
        float pitch
    ) {
        Sound sound = sounds.get(soundName);
        if (sound == null) return;
        if (position == null) return;

        float baseVolume = volumes.get(soundName, 1.0f);
        float distance = position.dst(listenerPos);
        float maxDistance = 32f; // Distance at which sound becomes inaudible
        if (distance > maxDistance) return;

        // Clamp volume and pitch to valid ranges
        float volume =
            (1.0f - (distance / maxDistance)) * volumeScale * baseVolume;
        volume = MathUtils.clamp(volume, 0f, 1f);
        pitch = MathUtils.clamp(pitch, 0.5f, 2.0f); // Valid pitch range for libGDX

        // Calculate panning
        // Sound vector relative to listener
        float dx = position.x - listenerPos.x;
        float dz = position.z - listenerPos.z;

        // Angle to sound source in world space
        float angleToSound = MathUtils.atan2(dz, dx) * MathUtils.radDeg;

        // Relative angle to listener's yaw
        float relativeAngle = (angleToSound + listenerYaw) % 360f;
        if (relativeAngle < 0) relativeAngle += 360f;

        // Pan: -1 (left) to 1 (right)
        // LibGDX Sound.play(volume, pitch, pan)
        // Simple panning based on relative angle (0 front, 90 right, 180 back, 270 left)
        float pan = MathUtils.clamp(MathUtils.sinDeg(relativeAngle), -1f, 1f);

        try {
            sound.play(volume, pitch, pan);
        } catch (Exception e) {
            Gdx.app.error(
                "SoundManager",
                "Error playing sound: " + soundName,
                e
            );
        }
    }

    /**
     * Start a looping sound.
     */
    public void startLoop(String soundName, float volumeScale) {
        if (soundName == null) return;
        if (loopingSoundIds.containsKey(soundName)) return;

        Sound sound = sounds.get(soundName);
        if (sound != null) {
            try {
                float baseVolume = volumes.get(soundName, 1.0f);
                float volume = MathUtils.clamp(
                    baseVolume * volumeScale,
                    0f,
                    1f
                );
                long id = sound.loop(volume);
                loopingSoundIds.put(soundName, id);
            } catch (Exception e) {
                Gdx.app.error(
                    "SoundManager",
                    "Error looping sound: " + soundName,
                    e
                );
            }
        }
    }

    /**
     * Stop a looping sound.
     */
    public void stopLoop(String soundName) {
        if (soundName == null) return;
        try {
            Long id = loopingSoundIds.remove(soundName);
            Sound sound = sounds.get(soundName);
            if (sound != null && id != null) {
                sound.stop(id);
            }
        } catch (Exception e) {
            Gdx.app.error(
                "SoundManager",
                "Error stopping sound: " + soundName,
                e
            );
        }
    }

    /**
     * Update volume of a looping sound (e.g. for fading).
     */
    public void setLoopVolume(String soundName, float volumeScale) {
        if (soundName == null) return;
        try {
            Long id = loopingSoundIds.get(soundName);
            Sound sound = sounds.get(soundName);
            if (sound != null && id != null) {
                float baseVolume = volumes.get(soundName, 1.0f);
                float volume = MathUtils.clamp(
                    baseVolume * volumeScale,
                    0f,
                    1f
                );
                sound.setVolume(id, volume);
            }
        } catch (Exception e) {
            Gdx.app.error(
                "SoundManager",
                "Error setting loop volume: " + soundName,
                e
            );
        }
    }

    public boolean isLooping(String soundName) {
        if (soundName == null) return false;
        return loopingSoundIds.containsKey(soundName);
    }

    @Override
    public void dispose() {
        for (Sound sound : sounds.values()) {
            sound.dispose();
        }
        sounds.clear();
        loopingSoundIds.clear();
    }
}
