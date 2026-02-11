package com.blocky.cubes.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.blocky.cubes.network.LANDiscovery;
import com.blocky.cubes.network.NetworkPackets;

import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Simple multiplayer menu for hosting and joining games.
 * Press M to toggle menu.
 */
public class MultiplayerMenu {
    
    public enum State {
        HIDDEN,
        MAIN_MENU,
        HOST_MENU,
        JOIN_MENU,
        BROWSE_MENU, // Server browser
        CONNECTED
    }
    
    public interface MenuListener {
        void onHostGame(int port, String playerName, boolean enableUPnP);
        void onJoinGame(String host, int port, String playerName);
        void onDisconnect();
    }
    
    private State state = State.HIDDEN;
    private MenuListener listener;
    
    // Input fields
    private String playerName = "Player";
    private String hostAddress = "localhost";
    private int port = 5567;
    private boolean enableUPnP = true; // Default to enabled
    
    // Currently editing field
    private enum EditField { NONE, NAME, HOST, PORT }
    private EditField editingField = EditField.NONE;
    private StringBuilder editBuffer = new StringBuilder();
    
    // UPnP status
    private String upnpStatus = "";
    private String externalIP = "";
    
    // Server browser
    private LANDiscovery lanDiscovery;
    private final List<NetworkPackets.ServerInfo> serverList = new ArrayList<>();
    private int selectedServerIndex = -1;
    private boolean isSearching = false;
    
    // UI rendering
    private final ShapeRenderer shapeRenderer;
    private final BitmapFont font;
    private final GlyphLayout layout;
    
    // Colors
    private static final Color BG_COLOR = new Color(0.1f, 0.1f, 0.15f, 0.9f);
    private static final Color PANEL_COLOR = new Color(0.15f, 0.15f, 0.2f, 0.95f);
    private static final Color BUTTON_COLOR = new Color(0.2f, 0.4f, 0.6f, 1f);
    private static final Color BUTTON_HOVER_COLOR = new Color(0.3f, 0.5f, 0.7f, 1f);
    private static final Color TEXT_COLOR = new Color(0.9f, 0.9f, 0.95f, 1f);
    private static final Color INPUT_BG_COLOR = new Color(0.08f, 0.08f, 0.1f, 1f);
    private static final Color INPUT_ACTIVE_COLOR = new Color(0.12f, 0.12f, 0.15f, 1f);
    
    // Status message
    private String statusMessage = "";
    private String hostIpAddress = "";
    private Color statusColor = TEXT_COLOR;
    
    // Button tracking
    private int hoveredButton = -1;
    
    // Track if we're connected but menu hidden
    private boolean connectedButHidden = false;
    
    public MultiplayerMenu(BitmapFont font) {
        this.font = font;
        this.shapeRenderer = new ShapeRenderer();
        this.layout = new GlyphLayout();
        this.lanDiscovery = new LANDiscovery();
        
        // Setup discovery listener
        lanDiscovery.addListener(new LANDiscovery.DiscoveryListener() {
            @Override
            public void onServerFound(NetworkPackets.ServerInfo serverInfo) {
                serverList.add(serverInfo);
            }
            
            @Override
            public void onServerLost(String serverKey) {
                // Remove server from list
            }
            
            @Override
            public void onSearchComplete() {
                isSearching = false;
            }
        });
    }

    // Track time to prevent immediate input processing (fixes click-through from main menu)
    private long openTime = 0;
    private static final long INPUT_DELAY_MS = 200;

    public void show() {
        state = State.MAIN_MENU;
        openTime = System.currentTimeMillis(); // Record open time
        Gdx.input.setCursorCatched(false);
    }

    public boolean isOpen() {
        return state != State.HIDDEN;
    }
    
    public void setListener(MenuListener listener) {
        this.listener = listener;
    }
    
    /**
     * Toggle menu visibility with M key.
     */
    public void handleInput() {
        // Prevent input if just opened
        if (System.currentTimeMillis() - openTime < INPUT_DELAY_MS) return;
        
        if (Gdx.input.isKeyJustPressed(Input.Keys.M)) {
            if (state == State.HIDDEN && connectedButHidden) {
                // Reopen the connected menu
                reopenConnectedMenu();
            } else if (state == State.HIDDEN) {
                state = State.MAIN_MENU;
                openTime = System.currentTimeMillis(); // Reset time on toggle
                Gdx.input.setCursorCatched(false);
            } else if (state == State.CONNECTED) {
                // When connected, M just hides the menu overlay but stays connected
                hideOverlay();
            } else {
                hide();
            }
        }
        
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            if (state == State.HOST_MENU || state == State.JOIN_MENU) {
                state = State.MAIN_MENU;
                editingField = EditField.NONE;
            } else if (state == State.MAIN_MENU) {
                hide();
            } else if (state == State.CONNECTED) {
                hideOverlay();
            }
        }
        
        // Handle text input when editing
        if (editingField != EditField.NONE) {
            handleTextInput();
        }
    }
    
    private void handleTextInput() {
        // Backspace
        if (Gdx.input.isKeyJustPressed(Input.Keys.BACKSPACE) && editBuffer.length() > 0) {
            editBuffer.deleteCharAt(editBuffer.length() - 1);
            applyEditBuffer();
        }
        
        // Enter to confirm
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) {
            editingField = EditField.NONE;
        }
        
        // Type characters
        for (int i = 0; i < 256; i++) {
            if (Gdx.input.isKeyJustPressed(i)) {
                char c = getCharFromKey(i);
                if (c != 0 && isValidChar(c)) {
                    editBuffer.append(c);
                    applyEditBuffer();
                }
            }
        }
    }
    
    private char getCharFromKey(int keycode) {
        boolean shift = Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) 
                     || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
        
        // Letters
        if (keycode >= Input.Keys.A && keycode <= Input.Keys.Z) {
            char c = (char) ('a' + (keycode - Input.Keys.A));
            return shift ? Character.toUpperCase(c) : c;
        }
        
        // Numbers
        if (keycode >= Input.Keys.NUM_0 && keycode <= Input.Keys.NUM_9) {
            return (char) ('0' + (keycode - Input.Keys.NUM_0));
        }
        
        // Special characters
        if (keycode == Input.Keys.PERIOD) return '.';
        if (keycode == Input.Keys.MINUS) return shift ? '_' : '-';
        if (keycode == Input.Keys.SPACE) return ' ';
        
        return 0;
    }
    
    private boolean isValidChar(char c) {
        if (editingField == EditField.PORT) {
            return Character.isDigit(c);
        }
        return Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_' || c == ' ';
    }
    
    private void applyEditBuffer() {
        String text = editBuffer.toString();
        switch (editingField) {
            case NAME:
                playerName = text.isEmpty() ? "Player" : text;
                break;
            case HOST:
                hostAddress = text.isEmpty() ? "localhost" : text;
                break;
            case PORT:
                try {
                    port = text.isEmpty() ? 5567 : Integer.parseInt(text);
                } catch (NumberFormatException e) {
                    port = 5567;
                }
                break;
        }
    }
    
    /**
     * Render the menu.
     */
    public void render(SpriteBatch batch) {
        if (state == State.HIDDEN) return;
        
        batch.end();
        
        float screenW = Gdx.graphics.getWidth();
        float screenH = Gdx.graphics.getHeight();
        float menuW = 400;
        float menuH = 350;
        float menuX = (screenW - menuW) / 2;
        float menuY = (screenH - menuH) / 2;
        
        // Update hover state
        float mx = Gdx.input.getX();
        float my = screenH - Gdx.input.getY();
        
        // Check if input should be processed
        boolean allowInput = System.currentTimeMillis() - openTime >= INPUT_DELAY_MS;
        
        // Draw background overlay
        // CRITICAL: Disable depth test to prevent text from being clipped by 3D depth buffer
        Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_DEPTH_TEST);
        Gdx.gl.glDisable(com.badlogic.gdx.graphics.GL20.GL_CULL_FACE);  // Disable cull face for SpriteBatch text rendering
        Gdx.gl.glEnable(com.badlogic.gdx.graphics.GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(com.badlogic.gdx.graphics.GL20.GL_SRC_ALPHA, com.badlogic.gdx.graphics.GL20.GL_ONE_MINUS_SRC_ALPHA);
        
        shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        shapeRenderer.setColor(BG_COLOR);
        shapeRenderer.rect(0, 0, screenW, screenH);
        
        // Draw menu panel
        shapeRenderer.setColor(PANEL_COLOR);
        shapeRenderer.rect(menuX, menuY, menuW, menuH);
        
        // Draw content based on state
        switch (state) {
            case MAIN_MENU:
                renderMainMenu(menuX, menuY, menuW, menuH, mx, my, allowInput);
                break;
            case HOST_MENU:
                renderHostMenu(menuX, menuY, menuW, menuH, mx, my, allowInput);
                break;
            case JOIN_MENU:
                renderJoinMenu(menuX, menuY, menuW, menuH, mx, my, allowInput);
                break;
            case BROWSE_MENU:
                renderBrowseMenu(menuX, menuY, menuW, menuH, mx, my, allowInput);
                break;
            case CONNECTED:
                renderConnectedMenu(menuX, menuY, menuW, menuH, mx, my, allowInput);
                break;
        }
        
        shapeRenderer.end();
        
        // Draw text
        batch.begin();
        renderText(batch, menuX, menuY, menuW, menuH);
    }
    
    private void renderMainMenu(float x, float y, float w, float h, float mx, float my, boolean allowInput) {
        float buttonW = 200;
        float buttonH = 45;
        float buttonX = x + (w - buttonW) / 2;
        float spacing = 55;
        
        // Host button
        float hostY = y + h - 100;
        boolean hostHover = mx >= buttonX && mx <= buttonX + buttonW && my >= hostY && my <= hostY + buttonH;
        shapeRenderer.setColor(hostHover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(buttonX, hostY, buttonW, buttonH);
        if (allowInput && hostHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            state = State.HOST_MENU;
            editBuffer.setLength(0);
            editBuffer.append(playerName);
        }
        
        // Browse LAN button
        float browseY = hostY - spacing;
        boolean browseHover = mx >= buttonX && mx <= buttonX + buttonW && my >= browseY && my <= browseY + buttonH;
        shapeRenderer.setColor(browseHover ? new Color(0.3f, 0.5f, 0.7f, 1f) : new Color(0.25f, 0.4f, 0.55f, 1f));
        shapeRenderer.rect(buttonX, browseY, buttonW, buttonH);
        if (allowInput && browseHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            state = State.BROWSE_MENU;
            serverList.clear();
            selectedServerIndex = -1;
            isSearching = true;
            lanDiscovery.startSearching();
        }
        
        // Direct Connect button (Join by IP)
        float joinY = browseY - spacing;
        boolean joinHover = mx >= buttonX && mx <= buttonX + buttonW && my >= joinY && my <= joinY + buttonH;
        shapeRenderer.setColor(joinHover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(buttonX, joinY, buttonW, buttonH);
        if (allowInput && joinHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            state = State.JOIN_MENU;
            editBuffer.setLength(0);
            editBuffer.append(playerName);
        }
        
        // Cancel button
        float cancelY = joinY - spacing;
        boolean cancelHover = mx >= buttonX && mx <= buttonX + buttonW && my >= cancelY && my <= cancelY + buttonH;
        shapeRenderer.setColor(cancelHover ? new Color(0.6f, 0.3f, 0.3f, 1f) : new Color(0.5f, 0.25f, 0.25f, 1f));
        shapeRenderer.rect(buttonX, cancelY, buttonW, buttonH);
        if (allowInput && cancelHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            hide();
        }
    }
    
    private void renderHostMenu(float x, float y, float w, float h, float mx, float my, boolean allowInput) {
        float fieldW = 280;
        float fieldH = 35;
        float fieldX = x + (w - fieldW) / 2;
        float labelOffset = 25;
        
        // Name field
        float nameY = y + h - 100;
        shapeRenderer.setColor(editingField == EditField.NAME ? INPUT_ACTIVE_COLOR : INPUT_BG_COLOR);
        shapeRenderer.rect(fieldX, nameY, fieldW, fieldH);
        if (allowInput && mx >= fieldX && mx <= fieldX + fieldW && my >= nameY && my <= nameY + fieldH 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            editingField = EditField.NAME;
            editBuffer.setLength(0);
            editBuffer.append(playerName);
        }
        
        // Port field
        float portY = nameY - 70;
        shapeRenderer.setColor(editingField == EditField.PORT ? INPUT_ACTIVE_COLOR : INPUT_BG_COLOR);
        shapeRenderer.rect(fieldX, portY, fieldW, fieldH);
        if (allowInput && mx >= fieldX && mx <= fieldX + fieldW && my >= portY && my <= portY + fieldH 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            editingField = EditField.PORT;
            editBuffer.setLength(0);
            editBuffer.append(String.valueOf(port));
        }
        
        // UPnP checkbox
        float checkboxY = portY - 50;
        float checkboxSize = 25;
        float checkboxX = fieldX;
        shapeRenderer.setColor(INPUT_BG_COLOR);
        shapeRenderer.rect(checkboxX, checkboxY, checkboxSize, checkboxSize);
        if (enableUPnP) {
            // Draw checkmark
            shapeRenderer.setColor(new Color(0.3f, 0.8f, 0.3f, 1f));
            shapeRenderer.rect(checkboxX + 4, checkboxY + 4, checkboxSize - 8, checkboxSize - 8);
        }
        if (allowInput && mx >= checkboxX && mx <= checkboxX + checkboxSize && my >= checkboxY && my <= checkboxY + checkboxSize 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            enableUPnP = !enableUPnP;
        }
        
        // Buttons
        float buttonW = 120;
        float buttonH = 40;
        float buttonY = y + 30;
        
        // Start button
        float startX = x + w/2 - buttonW - 10;
        boolean startHover = mx >= startX && mx <= startX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(startHover ? new Color(0.3f, 0.6f, 0.3f, 1f) : new Color(0.25f, 0.5f, 0.25f, 1f));
        shapeRenderer.rect(startX, buttonY, buttonW, buttonH);
        if (allowInput && startHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            if (listener != null) {
                listener.onHostGame(port, playerName, enableUPnP);
            }
        }
        
        // Back button
        float backX = x + w/2 + 10;
        boolean backHover = mx >= backX && mx <= backX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(backHover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(backX, buttonY, buttonW, buttonH);
        if (allowInput && backHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            state = State.MAIN_MENU;
            editingField = EditField.NONE;
        }
    }
    
    private void renderJoinMenu(float x, float y, float w, float h, float mx, float my, boolean allowInput) {
        float fieldW = 280;
        float fieldH = 35;
        float fieldX = x + (w - fieldW) / 2;
        
        // Name field
        float nameY = y + h - 100;
        shapeRenderer.setColor(editingField == EditField.NAME ? INPUT_ACTIVE_COLOR : INPUT_BG_COLOR);
        shapeRenderer.rect(fieldX, nameY, fieldW, fieldH);
        if (allowInput && mx >= fieldX && mx <= fieldX + fieldW && my >= nameY && my <= nameY + fieldH 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            editingField = EditField.NAME;
            editBuffer.setLength(0);
            editBuffer.append(playerName);
        }
        
        // Host field
        float hostY = nameY - 70;
        shapeRenderer.setColor(editingField == EditField.HOST ? INPUT_ACTIVE_COLOR : INPUT_BG_COLOR);
        shapeRenderer.rect(fieldX, hostY, fieldW, fieldH);
        if (allowInput && mx >= fieldX && mx <= fieldX + fieldW && my >= hostY && my <= hostY + fieldH 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            editingField = EditField.HOST;
            editBuffer.setLength(0);
            editBuffer.append(hostAddress);
        }
        
        // Port field
        float portY = hostY - 70;
        shapeRenderer.setColor(editingField == EditField.PORT ? INPUT_ACTIVE_COLOR : INPUT_BG_COLOR);
        shapeRenderer.rect(fieldX, portY, fieldW, fieldH);
        if (allowInput && mx >= fieldX && mx <= fieldX + fieldW && my >= portY && my <= portY + fieldH 
            && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            editingField = EditField.PORT;
            editBuffer.setLength(0);
            editBuffer.append(String.valueOf(port));
        }
        
        // Buttons
        float buttonW = 120;
        float buttonH = 40;
        float buttonY = y + 30;
        
        // Connect button
        float connectX = x + w/2 - buttonW - 10;
        boolean connectHover = mx >= connectX && mx <= connectX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(connectHover ? new Color(0.3f, 0.6f, 0.3f, 1f) : new Color(0.25f, 0.5f, 0.25f, 1f));
        shapeRenderer.rect(connectX, buttonY, buttonW, buttonH);
        if (allowInput && connectHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            if (listener != null) {
                listener.onJoinGame(hostAddress, port, playerName);
            }
        }
        
        // Back button
        float backX = x + w/2 + 10;
        boolean backHover = mx >= backX && mx <= backX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(backHover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(backX, buttonY, buttonW, buttonH);
        if (allowInput && backHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            state = State.MAIN_MENU;
            editingField = EditField.NONE;
        }
    }
    
    private void renderConnectedMenu(float x, float y, float w, float h, float mx, float my, boolean allowInput) {
        // Disconnect button at bottom
        float buttonW = 150;
        float buttonH = 40;
        float buttonX = x + (w - buttonW) / 2;
        float buttonY = y + 30;
        
        boolean disconnectHover = mx >= buttonX && mx <= buttonX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(disconnectHover ? new Color(0.7f, 0.3f, 0.3f, 1f) : new Color(0.6f, 0.25f, 0.25f, 1f));
        shapeRenderer.rect(buttonX, buttonY, buttonW, buttonH);
        if (allowInput && disconnectHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            if (listener != null) {
                listener.onDisconnect();
            }
        }
    }
    
    private void renderBrowseMenu(float x, float y, float w, float h, float mx, float my, boolean allowInput) {
        float listX = x + 20;
        float listY = y + h - 80;
        float listW = w - 40;
        float itemH = 35;
        float listH = itemH * 5; // Show up to 5 servers
        
        // Server list background
        shapeRenderer.setColor(INPUT_BG_COLOR);
        shapeRenderer.rect(listX, listY - listH, listW, listH);
        
        // Render server list items
        int maxDisplay = Math.min(5, serverList.size());
        for (int i = 0; i < maxDisplay; i++) {
            float itemY = listY - (i + 1) * itemH;
            
            // Highlight selected
            if (i == selectedServerIndex) {
                shapeRenderer.setColor(new Color(0.2f, 0.4f, 0.6f, 1f));
                shapeRenderer.rect(listX, itemY, listW, itemH);
            }
            
            // Hover effect
            if (mx >= listX && mx <= listX + listW && my >= itemY && my <= itemY + itemH) {
                if (i != selectedServerIndex) {
                    shapeRenderer.setColor(new Color(0.15f, 0.15f, 0.2f, 1f));
                    shapeRenderer.rect(listX, itemY, listW, itemH);
                }
                
                if (allowInput && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
                    selectedServerIndex = i;
                }
            }
        }
        
        // Buttons
        float buttonW = 100;
        float buttonH = 35;
        float buttonY = y + 20;
        
        // Refresh button
        float refreshX = x + 30;
        boolean refreshHover = mx >= refreshX && mx <= refreshX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(refreshHover ? new Color(0.3f, 0.5f, 0.7f, 1f) : new Color(0.25f, 0.4f, 0.55f, 1f));
        shapeRenderer.rect(refreshX, buttonY, buttonW, buttonH);
        if (allowInput && refreshHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            serverList.clear();
            selectedServerIndex = -1;
            isSearching = true;
            lanDiscovery.startSearching();
        }
        
        // Join button
        float joinX = x + w/2 - buttonW/2;
        boolean joinHover = mx >= joinX && mx <= joinX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        boolean canJoin = selectedServerIndex >= 0 && selectedServerIndex < serverList.size();
        if (canJoin) {
            shapeRenderer.setColor(joinHover ? new Color(0.3f, 0.6f, 0.3f, 1f) : new Color(0.25f, 0.5f, 0.25f, 1f));
        } else {
            shapeRenderer.setColor(new Color(0.3f, 0.3f, 0.3f, 1f));
        }
        shapeRenderer.rect(joinX, buttonY, buttonW, buttonH);
        if (allowInput && canJoin && joinHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            NetworkPackets.ServerInfo server = serverList.get(selectedServerIndex);
            if (listener != null) {
                listener.onJoinGame(server.hostAddress, server.port, playerName);
            }
        }
        
        // Back button
        float backX = x + w - 30 - buttonW;
        boolean backHover = mx >= backX && mx <= backX + buttonW && my >= buttonY && my <= buttonY + buttonH;
        shapeRenderer.setColor(backHover ? BUTTON_HOVER_COLOR : BUTTON_COLOR);
        shapeRenderer.rect(backX, buttonY, buttonW, buttonH);
        if (allowInput && backHover && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT)) {
            lanDiscovery.stopSearching();
            state = State.MAIN_MENU;
        }
    }
    
    private void renderText(SpriteBatch batch, float x, float y, float w, float h) {
        font.setColor(TEXT_COLOR);
        
        // Field dimensions (must match renderHostMenu/renderJoinMenu)
        float fieldW = 280;
        float fieldH = 35;
        float fieldX = x + (w - fieldW) / 2;
        float textPadding = 10; // Padding inside input box
        
        switch (state) {
            case MAIN_MENU:
                drawCenteredText(batch, "MULTIPLAYER", x + w/2, y + h - 40);
                drawCenteredText(batch, "Host Game", x + w/2, y + h - 73);
                drawCenteredText(batch, "Browse LAN", x + w/2, y + h - 128);
                drawCenteredText(batch, "Direct Connect", x + w/2, y + h - 183);
                drawCenteredText(batch, "Cancel", x + w/2, y + h - 238);
                break;
                
            case HOST_MENU: {
                drawCenteredText(batch, "HOST GAME", x + w/2, y + h - 40);
                
                // Name field - label above, text inside box
                float nameY = y + h - 100;
                font.draw(batch, "Player Name:", fieldX, nameY + fieldH + 18);
                font.draw(batch, playerName + (editingField == EditField.NAME ? "_" : ""), 
                         fieldX + textPadding, nameY + fieldH - 10);
                
                // Port field
                float portY = nameY - 70;
                font.draw(batch, "Port:", fieldX, portY + fieldH + 18);
                font.draw(batch, String.valueOf(port) + (editingField == EditField.PORT ? "_" : ""), 
                         fieldX + textPadding, portY + fieldH - 10);
                
                // UPnP checkbox label
                float checkboxY = portY - 50;
                font.draw(batch, "Enable UPnP (auto port forward)", fieldX + 35, checkboxY + 20);
                
                drawCenteredText(batch, "Start", x + w/2 - 65, y + 58);
                drawCenteredText(batch, "Back", x + w/2 + 70, y + 58);
                break;
            }
                
            case JOIN_MENU: {
                drawCenteredText(batch, "JOIN GAME", x + w/2, y + h - 40);
                
                // Name field
                float nameY = y + h - 100;
                font.draw(batch, "Player Name:", fieldX, nameY + fieldH + 18);
                font.draw(batch, playerName + (editingField == EditField.NAME ? "_" : ""), 
                         fieldX + textPadding, nameY + fieldH - 10);
                
                // Host field
                float hostY = nameY - 70;
                font.draw(batch, "Host Address:", fieldX, hostY + fieldH + 18);
                font.draw(batch, hostAddress + (editingField == EditField.HOST ? "_" : ""), 
                         fieldX + textPadding, hostY + fieldH - 10);
                
                // Port field
                float portY = hostY - 70;
                font.draw(batch, "Port:", fieldX, portY + fieldH + 18);
                font.draw(batch, String.valueOf(port) + (editingField == EditField.PORT ? "_" : ""), 
                         fieldX + textPadding, portY + fieldH - 10);
                
                drawCenteredText(batch, "Connect", x + w/2 - 65, y + 58);
                drawCenteredText(batch, "Back", x + w/2 + 70, y + 58);
                break;
            }
                
            case BROWSE_MENU: {
                drawCenteredText(batch, "LAN SERVERS", x + w/2, y + h - 40);
                
                float listX = x + 20;
                float listY = y + h - 80;
                float itemH = 35;
                
                if (isSearching) {
                    font.setColor(new Color(0.7f, 0.7f, 0.7f, 1f));
                    font.draw(batch, "Searching...", listX + 10, listY - 15);
                } else if (serverList.isEmpty()) {
                    font.setColor(new Color(0.7f, 0.7f, 0.7f, 1f));
                    font.draw(batch, "No servers found", listX + 10, listY - 15);
                } else {
                    int maxDisplay = Math.min(5, serverList.size());
                    for (int i = 0; i < maxDisplay; i++) {
                        NetworkPackets.ServerInfo server = serverList.get(i);
                        float itemY = listY - (i + 1) * itemH;
                        
                        font.setColor(i == selectedServerIndex ? new Color(1f, 1f, 1f, 1f) : TEXT_COLOR);
                        String serverText = server.serverName + " [" + server.playerCount + "/" + server.maxPlayers + "]";
                        font.draw(batch, serverText, listX + 10, itemY + itemH - 10);
                        
                        font.setColor(new Color(0.6f, 0.6f, 0.6f, 1f));
                        String addrText = server.hostAddress + ":" + server.port;
                        font.draw(batch, addrText, listX + 10, itemY + itemH - 25);
                    }
                }
                
                font.setColor(TEXT_COLOR);
                drawCenteredText(batch, "Refresh", x + 80, y + 45);
                drawCenteredText(batch, "Join", x + w/2, y + 45);
                drawCenteredText(batch, "Back", x + w - 80, y + 45);
                break;
            }
                
            case CONNECTED:
                drawCenteredText(batch, "CONNECTED", x + w/2, y + h - 40);
                font.setColor(statusColor);
                drawCenteredText(batch, statusMessage, x + w/2, y + h - 90);
                // Show IP addresses for host
                if (!hostIpAddress.isEmpty()) {
                    font.setColor(new Color(0.7f, 0.85f, 1f, 1f));
                    drawCenteredText(batch, "LAN IP: " + hostIpAddress, x + w/2, y + h - 120);
                    if (!externalIP.isEmpty()) {
                        font.setColor(new Color(0.5f, 1f, 0.5f, 1f));
                        drawCenteredText(batch, "Public IP: " + externalIP, x + w/2, y + h - 145);
                        font.setColor(new Color(0.8f, 0.8f, 0.8f, 1f));
                        drawCenteredText(batch, upnpStatus, x + w/2, y + h - 170);
                    } else {
                        font.setColor(new Color(1f, 0.8f, 0.4f, 1f));
                        drawCenteredText(batch, "LAN only - Allow Java in Firewall!", x + w/2, y + h - 145);
                    }
                }
                font.setColor(TEXT_COLOR);
                drawCenteredText(batch, "Press M or ESC to close", x + w/2, y + h - 210);
                drawCenteredText(batch, "Disconnect", x + w/2, y + 58);
                break;
        }
        
        // Status message at bottom (for non-connected states)
        if (!statusMessage.isEmpty() && state != State.CONNECTED) {
            font.setColor(statusColor);
            drawCenteredText(batch, statusMessage, x + w/2, y + 100);
            font.setColor(TEXT_COLOR);
        }
    }
    
    private void drawCenteredText(SpriteBatch batch, String text, float x, float y) {
        layout.setText(font, text);
        font.draw(batch, text, x - layout.width / 2, y);
    }
    
    public void hide() {
        state = State.HIDDEN;
        editingField = EditField.NONE;
        connectedButHidden = false;
        Gdx.input.setCursorCatched(true);
    }
    
    /**
     * Hide the menu overlay but remain in connected state.
     * Player can bring it back with M key.
     */
    public void hideOverlay() {
        if (state == State.CONNECTED) {
            connectedButHidden = true;
        }
        state = State.HIDDEN;
        editingField = EditField.NONE;
        Gdx.input.setCursorCatched(true);
    }
    
    /**
     * Show the connected screen with host IP address.
     */
    public void showConnected(String message) {
        state = State.CONNECTED;
        statusMessage = message;
        statusColor = new Color(0.3f, 0.8f, 0.3f, 1f);
        connectedButHidden = false;
        // Get local IP address
        hostIpAddress = getLocalIpAddress();
    }
    
    /**
     * Show connected screen for client (no IP display needed).
     */
    public void showConnectedClient(String message) {
        state = State.CONNECTED;
        statusMessage = message;
        statusColor = new Color(0.3f, 0.8f, 0.3f, 1f);
        connectedButHidden = false;
        hostIpAddress = ""; // Clients don't need to show IP
    }
    
    /**
     * Get the local IP address to share with other players.
     */
    private String getLocalIpAddress() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                // Skip loopback and down interfaces
                if (iface.isLoopback() || !iface.isUp()) continue;
                
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress addr = addresses.nextElement();
                    // Skip IPv6 and loopback
                    if (addr.isLoopbackAddress()) continue;
                    String ip = addr.getHostAddress();
                    // Prefer IPv4 addresses (no colons)
                    if (!ip.contains(":")) {
                        return ip;
                    }
                }
            }
        } catch (Exception e) {
            Gdx.app.error("MultiplayerMenu", "Failed to get local IP: " + e.getMessage());
        }
        return "Unknown";
    }
    
    public void setStatus(String message, boolean isError) {
        statusMessage = message;
        statusColor = isError ? new Color(0.9f, 0.3f, 0.3f, 1f) : new Color(0.3f, 0.8f, 0.3f, 1f);
    }
    
    /**
     * Set UPnP status info to display when connected.
     */
    public void setUPnPInfo(String externalIP, String status) {
        this.externalIP = externalIP != null ? externalIP : "";
        this.upnpStatus = status != null ? status : "";
    }
    
    /**
     * Start LAN discovery broadcasting (when hosting).
     */
    public void startLANBroadcasting(String serverName, int port, String hostName, long worldSeed) {
        lanDiscovery.startBroadcasting(serverName, port, hostName, worldSeed);
    }
    
    /**
     * Stop LAN discovery broadcasting.
     */
    public void stopLANBroadcasting() {
        lanDiscovery.stopBroadcasting();
    }
    
    /**
     * Update player count for LAN broadcasting.
     */
    public void updateLANPlayerCount(int count) {
        lanDiscovery.updatePlayerCount(count);
    }
    
    /**
     * Get the LAN discovery instance.
     */
    public LANDiscovery getLANDiscovery() {
        return lanDiscovery;
    }
    
    public void dispose() {
        shapeRenderer.dispose();
        if (lanDiscovery != null) {
            lanDiscovery.dispose();
        }
    }
    
    public State getState() { return state; }
    public boolean isVisible() { return state != State.HIDDEN; }
    public boolean isMenuOpen() { return state != State.HIDDEN && state != State.CONNECTED; }
    public boolean isConnectedButHidden() { return connectedButHidden; }
    
    /**
     * Reopen the connected menu (called when pressing M while connected).
     */
    public void reopenConnectedMenu() {
        if (connectedButHidden) {
            state = State.CONNECTED;
            connectedButHidden = false;
            Gdx.input.setCursorCatched(false);
        }
    }
}
