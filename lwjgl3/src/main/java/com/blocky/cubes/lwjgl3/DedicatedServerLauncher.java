package com.blocky.cubes.lwjgl3;

import com.blocky.cubes.server.DedicatedServer;

/**
 * Launcher for the dedicated server (headless mode).
 * Run this instead of the main game to host a server without graphics.
 * 
 * Usage: java -jar server.jar [options]
 *   --port <port>       Server port (default: 5567)
 *   --seed <seed>       World seed (default: 123)
 *   --name <name>       Server name (default: "Blocky Cubes Server")
 *   --upnp              Enable UPnP port forwarding
 *   --help              Show help
 */
public class DedicatedServerLauncher {
    
    public static void main(String[] args) {
        int port = 5567;
        long seed = 123;
        String serverName = "Blocky Cubes Server";
        boolean enableUPnP = false;
        
        // Parse command line arguments
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--port":
                case "-p":
                    if (i + 1 < args.length) {
                        try {
                            port = Integer.parseInt(args[++i]);
                        } catch (NumberFormatException e) {
                            System.err.println("Invalid port number: " + args[i]);
                            System.exit(1);
                        }
                    }
                    break;
                case "--seed":
                case "-s":
                    if (i + 1 < args.length) {
                        try {
                            seed = Long.parseLong(args[++i]);
                        } catch (NumberFormatException e) {
                            System.err.println("Invalid seed: " + args[i]);
                            System.exit(1);
                        }
                    }
                    break;
                case "--name":
                case "-n":
                    if (i + 1 < args.length) {
                        serverName = args[++i];
                    }
                    break;
                case "--upnp":
                case "-u":
                    enableUPnP = true;
                    break;
                case "--help":
                case "-h":
                    printHelp();
                    System.exit(0);
                    break;
                default:
                    System.err.println("Unknown argument: " + args[i]);
                    printHelp();
                    System.exit(1);
            }
        }
        
        System.out.println("╔══════════════════════════════════════════════╗");
        System.out.println("║      BLOCKY CUBES DEDICATED SERVER           ║");
        System.out.println("╚══════════════════════════════════════════════╝");
        System.out.println();
        System.out.println("Server Name: " + serverName);
        System.out.println("Port: " + port);
        System.out.println("World Seed: " + seed);
        System.out.println("UPnP: " + (enableUPnP ? "Enabled" : "Disabled"));
        System.out.println();
        
        // Create and start the server
        DedicatedServer server = new DedicatedServer(serverName, port, seed, enableUPnP);
        
        // Add shutdown hook for clean exit
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nShutting down server...");
            server.stop();
        }));
        
        // Start the server
        if (!server.start()) {
            System.err.println("Failed to start server!");
            System.exit(1);
        }
        
        // Main server loop - handle console commands
        java.util.Scanner scanner = new java.util.Scanner(System.in);
        System.out.println("\nType 'help' for available commands.");
        System.out.println();
        
        while (server.isRunning()) {
            try {
                if (System.in.available() > 0 || scanner.hasNextLine()) {
                    String command = scanner.nextLine().trim().toLowerCase();
                    handleCommand(server, command);
                }
                Thread.sleep(100);
            } catch (Exception e) {
                // Ignore input errors
            }
        }
        
        scanner.close();
    }
    
    private static void handleCommand(DedicatedServer server, String command) {
        switch (command) {
            case "help":
                System.out.println("Available commands:");
                System.out.println("  help    - Show this help");
                System.out.println("  status  - Show server status");
                System.out.println("  players - List connected players");
                System.out.println("  kick <id> - Kick a player by ID");
                System.out.println("  say <message> - Broadcast a message");
                System.out.println("  stop    - Stop the server");
                System.out.println("  quit    - Same as stop");
                break;
            case "status":
                server.printStatus();
                break;
            case "players":
                server.listPlayers();
                break;
            case "stop":
            case "quit":
            case "exit":
                System.out.println("Stopping server...");
                server.stop();
                break;
            default:
                if (command.startsWith("say ")) {
                    String message = command.substring(4);
                    server.broadcast("[Server] " + message);
                } else if (command.startsWith("kick ")) {
                    try {
                        int playerId = Integer.parseInt(command.substring(5).trim());
                        server.kickPlayer(playerId);
                    } catch (NumberFormatException e) {
                        System.out.println("Invalid player ID");
                    }
                } else if (!command.isEmpty()) {
                    System.out.println("Unknown command: " + command);
                }
                break;
        }
    }
    
    private static void printHelp() {
        System.out.println("Blocky Cubes Dedicated Server");
        System.out.println("Usage: java -jar server.jar [options]");
        System.out.println();
        System.out.println("Options:");
        System.out.println("  --port, -p <port>    Server port (default: 5567)");
        System.out.println("  --seed, -s <seed>    World seed (default: 123)");
        System.out.println("  --name, -n <name>    Server name");
        System.out.println("  --upnp, -u           Enable UPnP port forwarding");
        System.out.println("  --help, -h           Show this help");
    }
}
