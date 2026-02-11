package com.blocky.cubes.objects;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.PerspectiveCamera;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;

public class Camera {
	
	private float yaw = -45f;          // horizontal angle in degrees
    private float pitch = -20f;        // vertical angle in degrees
    private float moveSpeed = 10f;     // units per second
    private float mouseSensitivity = 0.15f;
    private final Vector3 forward = new Vector3();
    private final Vector3 right = new Vector3();
    public PerspectiveCamera cam = new PerspectiveCamera();
    
    public void Camera(PerspectiveCamera cam) {
    	this.cam = cam;
    }
    
    public PerspectiveCamera Setup_Camera() {
    	cam = new PerspectiveCamera(67, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        cam.position.set(10f, 10f, 10f);
        cam.near = 0.5f;
        cam.far = 3000f;
        
        return cam;
    }
	
	public void handleMouseLook() {
        if (!Gdx.input.isCursorCatched()) return;

        float deltaX = Gdx.input.getDeltaX() * mouseSensitivity;
        // Invert Y so moving mouse up looks up (screen Y increases downward).
        float deltaY = -Gdx.input.getDeltaY() * mouseSensitivity;

        yaw = (yaw + deltaX) % 360f;
        pitch = MathUtils.clamp(pitch + deltaY, -89f, 89f);
        updateCameraDirectionFromAngles();
    }
	public void handleMovement(float delta) {
        float speed = moveSpeed * delta;

        // Forward movement ignores pitch to mimic Minecraft-like ground movement.
        forward.set(cam.direction.x, 0f, cam.direction.z).nor();
        right.set(forward).crs(Vector3.Y).nor();

        if (Gdx.input.isKeyPressed(Input.Keys.W)) cam.position.mulAdd(forward, speed);
        if (Gdx.input.isKeyPressed(Input.Keys.S)) cam.position.mulAdd(forward, -speed);
        if (Gdx.input.isKeyPressed(Input.Keys.D)) cam.position.mulAdd(right, speed);
        if (Gdx.input.isKeyPressed(Input.Keys.A)) cam.position.mulAdd(right, -speed);
        if (Gdx.input.isKeyPressed(Input.Keys.SPACE)) cam.position.y += speed;
        if (Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT)) cam.position.y -= speed;

        cam.update(true);
    }

    public void updateCameraDirectionFromAngles() {
        float cosPitch = MathUtils.cosDeg(pitch);
        cam.direction.set(
                MathUtils.cosDeg(yaw) * cosPitch,
                MathUtils.sinDeg(pitch),
                MathUtils.sinDeg(yaw) * cosPitch
        ).nor();
        cam.up.set(Vector3.Y);
        cam.update(true);
    }

    /** Returns the current look direction (useful for future raycasting). */
    public Vector3 getLookDirection() {
        return cam.direction.cpy();
    }
}
