package com.blocky.cubes.network;

import com.badlogic.gdx.Gdx;
import org.bitlet.weupnp.GatewayDevice;
import org.bitlet.weupnp.GatewayDiscover;
import org.bitlet.weupnp.PortMappingEntry;

import java.net.InetAddress;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Manages UPnP (Universal Plug and Play) for automatic port forwarding.
 * This allows players to host public games without manual router configuration.
 */
public class UPnPManager {
    private static final String TAG = "UPnP";
    private static final int DISCOVERY_TIMEOUT = 5000; // 5 seconds
    
    private GatewayDevice gateway;
    private String externalIPAddress;
    private String localIPAddress;
    private boolean available = false;
    private int mappedTcpPort = -1;
    private int mappedUdpPort = -1;
    
    /**
     * Listener for UPnP discovery results.
     */
    public interface UPnPListener {
        void onDiscoveryComplete(boolean success, String externalIP);
        void onPortMapped(boolean success, int port, String message);
        void onPortUnmapped(boolean success, int port);
    }
    
    /**
     * Discover UPnP gateway device asynchronously.
     */
    public void discoverAsync(UPnPListener listener) {
        CompletableFuture.runAsync(() -> {
            try {
                Gdx.app.log(TAG, "Discovering UPnP gateway devices...");
                
                GatewayDiscover discover = new GatewayDiscover();
                discover.setTimeout(DISCOVERY_TIMEOUT);
                
                Map<InetAddress, GatewayDevice> gateways = discover.discover();
                
                if (gateways.isEmpty()) {
                    Gdx.app.log(TAG, "No UPnP gateway devices found");
                    available = false;
                    notifyDiscovery(listener, false, null);
                    return;
                }
                
                gateway = discover.getValidGateway();
                
                if (gateway == null) {
                    Gdx.app.log(TAG, "No valid UPnP gateway found");
                    available = false;
                    notifyDiscovery(listener, false, null);
                    return;
                }
                
                localIPAddress = gateway.getLocalAddress().getHostAddress();
                externalIPAddress = gateway.getExternalIPAddress();
                available = true;
                
                Gdx.app.log(TAG, "Found UPnP gateway: " + gateway.getFriendlyName());
                Gdx.app.log(TAG, "Local IP: " + localIPAddress);
                Gdx.app.log(TAG, "External IP: " + externalIPAddress);
                
                notifyDiscovery(listener, true, externalIPAddress);
                
            } catch (Exception e) {
                Gdx.app.error(TAG, "UPnP discovery failed: " + e.getMessage());
                available = false;
                notifyDiscovery(listener, false, null);
            }
        });
    }
    
    /**
     * Open a port for the game server (both TCP and UDP).
     */
    public void openPortAsync(int port, UPnPListener listener) {
        if (!available || gateway == null) {
            Gdx.app.error(TAG, "UPnP not available - cannot open port");
            notifyPortMapped(listener, false, port, "UPnP not available");
            return;
        }
        
        CompletableFuture.runAsync(() -> {
            try {
                String description = "Blocky Cubes Game Server";
                
                // Check if ports are already mapped
                PortMappingEntry tcpEntry = new PortMappingEntry();
                PortMappingEntry udpEntry = new PortMappingEntry();
                
                boolean tcpMapped = gateway.getSpecificPortMappingEntry(port, "TCP", tcpEntry);
                boolean udpMapped = gateway.getSpecificPortMappingEntry(port, "UDP", udpEntry);
                
                // Remove existing mappings if they point to different IPs
                if (tcpMapped && !tcpEntry.getInternalClient().equals(localIPAddress)) {
                    Gdx.app.log(TAG, "Removing existing TCP mapping for port " + port);
                    gateway.deletePortMapping(port, "TCP");
                    tcpMapped = false;
                }
                if (udpMapped && !udpEntry.getInternalClient().equals(localIPAddress)) {
                    Gdx.app.log(TAG, "Removing existing UDP mapping for port " + port);
                    gateway.deletePortMapping(port, "UDP");
                    udpMapped = false;
                }
                
                // Add TCP mapping
                if (!tcpMapped) {
                    boolean tcpSuccess = gateway.addPortMapping(port, port, localIPAddress, "TCP", description);
                    if (tcpSuccess) {
                        mappedTcpPort = port;
                        Gdx.app.log(TAG, "TCP port " + port + " mapped successfully");
                    } else {
                        Gdx.app.error(TAG, "Failed to map TCP port " + port);
                        notifyPortMapped(listener, false, port, "Failed to map TCP port");
                        return;
                    }
                } else {
                    mappedTcpPort = port;
                    Gdx.app.log(TAG, "TCP port " + port + " already mapped to this device");
                }
                
                // Add UDP mapping
                if (!udpMapped) {
                    boolean udpSuccess = gateway.addPortMapping(port, port, localIPAddress, "UDP", description);
                    if (udpSuccess) {
                        mappedUdpPort = port;
                        Gdx.app.log(TAG, "UDP port " + port + " mapped successfully");
                    } else {
                        Gdx.app.error(TAG, "Failed to map UDP port " + port);
                        notifyPortMapped(listener, false, port, "Failed to map UDP port");
                        return;
                    }
                } else {
                    mappedUdpPort = port;
                    Gdx.app.log(TAG, "UDP port " + port + " already mapped to this device");
                }
                
                notifyPortMapped(listener, true, port, "Port " + port + " opened via UPnP");
                
            } catch (Exception e) {
                Gdx.app.error(TAG, "Failed to open port: " + e.getMessage());
                notifyPortMapped(listener, false, port, e.getMessage());
            }
        });
    }
    
    /**
     * Close previously opened ports.
     */
    public void closePortsAsync(UPnPListener listener) {
        if (!available || gateway == null) {
            return;
        }
        
        CompletableFuture.runAsync(() -> {
            try {
                if (mappedTcpPort > 0) {
                    boolean success = gateway.deletePortMapping(mappedTcpPort, "TCP");
                    Gdx.app.log(TAG, "TCP port " + mappedTcpPort + " unmapping: " + (success ? "success" : "failed"));
                    if (listener != null) notifyPortUnmapped(listener, success, mappedTcpPort);
                    mappedTcpPort = -1;
                }
                
                if (mappedUdpPort > 0) {
                    boolean success = gateway.deletePortMapping(mappedUdpPort, "UDP");
                    Gdx.app.log(TAG, "UDP port " + mappedUdpPort + " unmapping: " + (success ? "success" : "failed"));
                    if (listener != null) notifyPortUnmapped(listener, success, mappedUdpPort);
                    mappedUdpPort = -1;
                }
                
            } catch (Exception e) {
                Gdx.app.error(TAG, "Failed to close ports: " + e.getMessage());
            }
        });
    }
    
    /**
     * Synchronous port opening (for dedicated server).
     */
    public boolean openPortSync(int port) {
        if (!available || gateway == null) {
            return false;
        }
        
        try {
            String description = "Blocky Cubes Dedicated Server";
            
            // Add TCP mapping
            boolean tcpSuccess = gateway.addPortMapping(port, port, localIPAddress, "TCP", description);
            if (tcpSuccess) {
                mappedTcpPort = port;
                System.out.println("[UPnP] TCP port " + port + " mapped successfully");
            } else {
                System.err.println("[UPnP] Failed to map TCP port " + port);
                return false;
            }
            
            // Add UDP mapping
            boolean udpSuccess = gateway.addPortMapping(port, port, localIPAddress, "UDP", description);
            if (udpSuccess) {
                mappedUdpPort = port;
                System.out.println("[UPnP] UDP port " + port + " mapped successfully");
            } else {
                System.err.println("[UPnP] Failed to map UDP port " + port);
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            System.err.println("[UPnP] Failed to open port: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Synchronous UPnP discovery (for dedicated server).
     */
    public boolean discoverSync() {
        try {
            System.out.println("[UPnP] Discovering UPnP gateway devices...");
            
            GatewayDiscover discover = new GatewayDiscover();
            discover.setTimeout(DISCOVERY_TIMEOUT);
            
            Map<InetAddress, GatewayDevice> gateways = discover.discover();
            
            if (gateways.isEmpty()) {
                System.out.println("[UPnP] No UPnP gateway devices found");
                available = false;
                return false;
            }
            
            gateway = discover.getValidGateway();
            
            if (gateway == null) {
                System.out.println("[UPnP] No valid UPnP gateway found");
                available = false;
                return false;
            }
            
            localIPAddress = gateway.getLocalAddress().getHostAddress();
            externalIPAddress = gateway.getExternalIPAddress();
            available = true;
            
            System.out.println("[UPnP] Found gateway: " + gateway.getFriendlyName());
            System.out.println("[UPnP] Local IP: " + localIPAddress);
            System.out.println("[UPnP] External IP: " + externalIPAddress);
            
            return true;
            
        } catch (Exception e) {
            System.err.println("[UPnP] Discovery failed: " + e.getMessage());
            available = false;
            return false;
        }
    }
    
    /**
     * Close ports synchronously (for dedicated server shutdown).
     */
    public void closePortsSync() {
        if (!available || gateway == null) return;
        
        try {
            if (mappedTcpPort > 0) {
                gateway.deletePortMapping(mappedTcpPort, "TCP");
                System.out.println("[UPnP] TCP port " + mappedTcpPort + " closed");
                mappedTcpPort = -1;
            }
            if (mappedUdpPort > 0) {
                gateway.deletePortMapping(mappedUdpPort, "UDP");
                System.out.println("[UPnP] UDP port " + mappedUdpPort + " closed");
                mappedUdpPort = -1;
            }
        } catch (Exception e) {
            System.err.println("[UPnP] Failed to close ports: " + e.getMessage());
        }
    }
    
    // Helper methods to notify on main thread
    private void notifyDiscovery(UPnPListener listener, boolean success, String externalIP) {
        if (listener != null) {
            Gdx.app.postRunnable(() -> listener.onDiscoveryComplete(success, externalIP));
        }
    }
    
    private void notifyPortMapped(UPnPListener listener, boolean success, int port, String message) {
        if (listener != null) {
            Gdx.app.postRunnable(() -> listener.onPortMapped(success, port, message));
        }
    }
    
    private void notifyPortUnmapped(UPnPListener listener, boolean success, int port) {
        if (listener != null) {
            Gdx.app.postRunnable(() -> listener.onPortUnmapped(success, port));
        }
    }
    
    // Getters
    public boolean isAvailable() { return available; }
    public String getExternalIPAddress() { return externalIPAddress; }
    public String getLocalIPAddress() { return localIPAddress; }
    public int getMappedTcpPort() { return mappedTcpPort; }
    public int getMappedUdpPort() { return mappedUdpPort; }
    public String getGatewayName() { return gateway != null ? gateway.getFriendlyName() : "None"; }
}
