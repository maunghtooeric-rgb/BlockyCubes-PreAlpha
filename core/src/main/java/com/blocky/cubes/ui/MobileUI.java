package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Touchpad;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;

/**
 * Handles the mobile UI overlay, including the movement joystick (Touchpad)
 * and the Jump button.
 */
public class MobileUI {

    private final Stage stage;
    private final Touchpad touchpad;
    private final TextButton jumpButton;
    private final Skin skin;

    public MobileUI(Skin skin) {
        this.skin = skin;
        this.stage = new Stage(new ScreenViewport());

        // Create a custom modern TouchpadStyle if the skin's one isn't premium enough
        Touchpad.TouchpadStyle touchpadStyle = createPremiumTouchpadStyle();

        touchpad = new Touchpad(10, touchpadStyle);
        // Position in bottom-left
        touchpad.setBounds(50, 50, 250, 250);
        stage.addActor(touchpad);

        // Jump Button in bottom-right
        jumpButton = new TextButton("JUMP", skin);
        jumpButton.setBounds(Gdx.graphics.getWidth() - 250, 50, 200, 100);
        // Make it rounder or larger if needed
        stage.addActor(jumpButton);
    }

    private Touchpad.TouchpadStyle createPremiumTouchpadStyle() {
        Touchpad.TouchpadStyle style = new Touchpad.TouchpadStyle();

        // Background: Semi-transparent circle
        Pixmap bgPixmap = new Pixmap(256, 256, Pixmap.Format.RGBA8888);
        bgPixmap.setColor(0.2f, 0.2f, 0.2f, 0.4f);
        bgPixmap.fillCircle(128, 128, 126);
        bgPixmap.setColor(0.4f, 0.4f, 0.4f, 0.6f);
        bgPixmap.drawCircle(128, 128, 126);
        Texture bgTexture = new Texture(bgPixmap);
        style.background = new TextureRegionDrawable(new TextureRegion(bgTexture));
        bgPixmap.dispose();

        // Knob: Smaller circle with glow-like effect
        Pixmap knobPixmap = new Pixmap(128, 128, Pixmap.Format.RGBA8888);
        knobPixmap.setColor(0.1f, 0.6f, 0.9f, 0.8f); // Cyan-ish
        knobPixmap.fillCircle(64, 64, 60);
        knobPixmap.setColor(1f, 1f, 1f, 0.9f);
        knobPixmap.drawCircle(64, 64, 60);
        Texture knobTexture = new Texture(knobPixmap);
        style.knob = new TextureRegionDrawable(new TextureRegion(knobTexture));
        knobPixmap.dispose();

        return style;
    }

    public void render() {
        stage.act(Gdx.graphics.getDeltaTime());
        stage.draw();
    }

    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
        jumpButton.setPosition(width - 250, 50);
    }

    public float getKnobX() {
        return touchpad.getKnobPercentX();
    }

    public float getKnobY() {
        return touchpad.getKnobPercentY();
    }

    public boolean isJumpPressed() {
        return jumpButton.isPressed();
    }

    public Stage getStage() {
        return stage;
    }

    public void dispose() {
        stage.dispose();
    }
}
