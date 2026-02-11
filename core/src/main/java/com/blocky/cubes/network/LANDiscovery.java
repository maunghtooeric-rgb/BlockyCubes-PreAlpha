package com.blocky.cubes.network;

import com.badlogic.gdx.Gdx;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryonet.Client;
import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.FrameworkMessage;
import com.esotericsoftware.kryonet.Listener;
import com.esotericsoftware.kryonet.Server;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * LAN server discovery using UDP broadcasts.
 * Allows finding games on the local network without typing IP addresses.
 */
public class LANDiscovery {
    private static final String TAG = "LANDiscovery";
    private static final int DISCOVERY_PORT = 5568; // Different from game port
    private static final int DISCOVERY_TIMEOUT = 3000; // 3 seconds
    private static final String GAME_IDENTIFIER = "BLOCKY_CUBES_V1";
    
    // Discovery server (runs when hosting)
    private DatagramSocket discoveryServer;
    private Thread serverThread;
    private volatile boolean serverRunning = false;
    
    // Discovery client (runs when searching)
    private DatagramSocket discoveryClient;
    private Thread clientThread;
    private volatile boolean searching = false;
    
    // Server info for broadcasting
    private String serverName = "Blocky Cubes Server";
    private int gamePort = 5567;
    private int playerCount = 0;
    private int maxPlayers = 8;
    private String hostName = "Host";
    private long worldSeed = 0;
    private String gameVersion = "1.0";
    
    // Discovered servers
    private final Map<String, NetworkPackets.ServerInfo> discoveredServers = new ConcurrentHashMap<>();
    private final List<DiscoveryListener> listeners = new CopyOnWriteArrayList<>();
    
    /**
     * Listener for discovery events.
     */
    public interface DiscoveryListener {
        void onServerFound(NetworkPackets.ServerInfo serverInfo);
        void onServerLost(String serverKey);
        void onSearchComplete();
    }
    
    /**
     * Start broadcasting this server's presence on the LAN.
     */
    public void startBroadcasting(String serverName, int gamePort, String hostName, long worldSeed) {
        if (serverRunning) return;
        
        this.serverName = serverName;
        this.gamePort = gamePort;
        this.hostName = hostName;
        this.worldSeed = worldSeed;
        
        serverThread = new Thread(this::runDiscoveryServer, "LANDiscoveryServer");
        serverThread.setDaemon(true);
        serverThread.start();
    }
    
    /**
     * Stop broadcasting.
     */
    public void stopBroadcasting() {
        serverRunning = false;
        if (discoveryServer != null) {
            discoveryServer.close();
            discoveryServer = null;
        }
    }
    
    /**
     * Start searching for LAN servers.
     */
    public void startSearching() {
        if (searching) return;
        
        discoveredServers.clear();
        searching = true;
        
        clientThread = new Thread(this::runDiscoveryClient, "LANDiscoveryClient");
        clientThread.setDaemon(true);
        clientThread.start();
    }
    
    /**
     * Stop searching.
     */
    public void stopSearching() {
        searching = false;
        if (discoveryClient != null) {
            discoveryClient.close();
            discoveryClient = null;
        }
    }
    
    /**
     * Discovery server loop - listens for discovery requests and responds.
     */
    private void runDiscoveryServer() {
        try {
            discoveryServer = new DatagramSocket(DISCOVERY_PORT);
            discoveryServer.setBroadcast(true);
            discoveryServer.setSoTimeout(1000); // Check running flag every second
            serverRunning = true;
            
            Gdx.app.log(TAG, "Discovery server started on port " + DISCOVERY_PORT);
            
            byte[] receiveBuffer = new byte[256];
            
            while (serverRunning) {
                try {
                    DatagramPacket packet = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                    discoveryServer.receive(packet);
                    
                    String message = new String(packet.getData(), 0, packet.getLength()).trim();
                    
                    if (message.startsWith(GAME_IDENTIFIER + ":DISCOVER")) {
                        // Send response with server info
                        String response = String.format("%s:RESPONSE:%s|%d|%d|%d|%s|%d|%s",
                            GAME_IDENTIFIER, serverName, gamePort, playerCount, maxPlayers, 
                            hostName, worldSeed, gameVersion);
                        
                        byte[] responseData = response.getBytes();
                        DatagramPacket responsePacket = new DatagramPacket(
                            responseData, responseData.length, 
                            packet.getAddress(), packet.getPort()
                        );
                        discoveryServer.send(responsePacket);
                        
                        Gdx.app.debug(TAG, "Responded to discovery from " + packet.getAddress());
                    }
                } catch (java.net.SocketTimeoutException e) {
                    // Timeout - check if still running
                }
            }
            
        } catch (IOException e) {
            if (serverRunning) {
                Gdx.app.error(TAG, "Discovery server error: " + e.getMessage());
            }
        } finally {
            serverRunning = false;
            if (discoveryServer != null) {
                discoveryServer.close();
            }
        }
    }
    
    /**
     * Discovery client loop - sends broadcast and listens for responses.
     */
    private void runDiscoveryClient() {
        try {
            discoveryClient = new DatagramSocket();
            discoveryClient.setBroadcast(true);
            discoveryClient.setSoTimeout(500); // Short timeout for responsive searching
            
            Gdx.app.log(TAG, "Starting LAN server search...");
            
            // Send discovery broadcast to 255.255.255.255
            String discoveryMessage = GAME_IDENTIFIER + ":DISCOVER:" + gameVersion;
            byte[] sendData = discoveryMessage.getBytes();
            
            // Send to broadcast address
            InetAddress broadcastAddr = InetAddress.getByName("255.255.255.255");
            DatagramPacket sendPacket = new DatagramPacket(sendData, sendData.length, 
                broadcastAddr, DISCOVERY_PORT);
            discoveryClient.send(sendPacket);
            
            // Also try common subnet broadcasts
            try {
                // Try 192.168.x.255
                discoveryClient.send(new DatagramPacket(sendData, sendData.length,
                    InetAddress.getByName("192.168.1.255"), DISCOVERY_PORT));
                discoveryClient.send(new DatagramPacket(sendData, sendData.length,
                    InetAddress.getByName("192.168.0.255"), DISCOVERY_PORT));
                // Try 10.0.x.255
                discoveryClient.send(new DatagramPacket(sendData, sendData.length,
                    InetAddress.getByName("10.0.0.255"), DISCOVERY_PORT));
            } catch (Exception e) {
                // Ignore - some broadcasts may fail
            }
            
            // Listen for responses
            byte[] receiveBuffer = new byte[512];
            long startTime = System.currentTimeMillis();
            
            while (searching && (System.currentTimeMillis() - startTime) < DISCOVERY_TIMEOUT) {
                try {
                    DatagramPacket responsePacket = new DatagramPacket(receiveBuffer, receiveBuffer.length);
                    discoveryClient.receive(responsePacket);
                    
                    String response = new String(responsePacket.getData(), 0, responsePacket.getLength()).trim();
                    
                    if (response.startsWith(GAME_IDENTIFIER + ":RESPONSE:")) {
                        parseServerResponse(response, responsePacket.getAddress().getHostAddress());
                    }
                } catch (java.net.SocketTimeoutException e) {
                    // Timeout - continue waiting
                }
            }
            
            Gdx.app.log(TAG, "Search complete, found " + discoveredServers.size() + " servers");
            
            // Notify listeners
            Gdx.app.postRunnable(() -> {
                for (DiscoveryListener listener : listeners) {
                    listener.onSearchComplete();
                }
            });
            
        } catch (IOException e) {
            Gdx.app.error(TAG, "Discovery client error: " + e.getMessage());
        } finally {
            searching = false;
            if (discoveryClient != null) {
                discoveryClient.close();
            }
        }
    }
    
    /**
     * Parse a server response and add it to discovered servers.
     */
    private void parseServerResponse(String response, String hostAddress) {
        try {
            // Format: BLOCKY_CUBES_V1:RESPONSE:name|port|players|maxPlayers|hostName|seed|version
            String data = response.substring((GAME_IDENTIFIER + ":RESPONSE:").length());
            String[] parts = data.split("\\|");
            
            if (parts.length >= 6) {
                NetworkPackets.ServerInfo info = new NetworkPackets.ServerInfo(
                    parts[0],                    // serverName
                    hostAddress,                 // hostAddress
                    Integer.parseInt(parts[1]),  // port
                    Integer.parseInt(parts[2]),  // playerCount
                    Integer.parseInt(parts[3]),  // maxPlayers
                    parts[4]                     // hostName
                );
                
                String serverKey = hostAddress + ":" + info.port;
                
                if (!discoveredServers.containsKey(serverKey)) {
                    discoveredServers.put(serverKey, info);
                    
                    Gdx.app.log(TAG, "Found server: " + info.serverName + " at " + serverKey);
                    
                    // Notify listeners on main thread
                    Gdx.app.postRunnable(() -> {
                        for (DiscoveryListener listener : listeners) {
                            listener.onServerFound(info);
                        }
                    });
                }
            }
        } catch (Exception e) {
            Gdx.app.error(TAG, "Failed to parse server response: " + e.getMessage());
        }
    }
    
    /**
     * Update player count (for broadcasting).
     */
    public void updatePlayerCount(int count) {
        this.playerCount = count;
    }
    
    /**
     * Get list of discovered servers.
     */
    public List<NetworkPackets.ServerInfo> getDiscoveredServers() {
        return new ArrayList<>(discoveredServers.values());
    }
    
    /**
     * Clear discovered servers list.
     */
    public void clearDiscoveredServers() {
        discoveredServers.clear();
    }
    
    /**
     * Add discovery listener.
     */
    public void addListener(DiscoveryListener listener) {
        listeners.add(listener);
    }
    
    /**
     * Remove discovery listener.
     */
    public void removeListener(DiscoveryListener listener) {
        listeners.remove(listener);
    }
    
    /**
     * Check if currently searching.
     */
    public boolean isSearching() {
        return searching;
    }
    
    /**
     * Check if broadcasting.
     */
    public boolean isBroadcasting() {
        return serverRunning;
    }
    
    /**
     * Dispose resources.
     */
    public void dispose() {
        stopBroadcasting();
        stopSearching();
        listeners.clear();
    }
}
