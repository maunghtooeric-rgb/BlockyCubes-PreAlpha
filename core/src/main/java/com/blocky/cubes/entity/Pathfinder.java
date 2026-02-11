package com.blocky.cubes.entity;

import com.badlogic.gdx.math.Vector3;
import com.blocky.cubes.world.ChunkManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * A* pathfinder for entity navigation through the block world.
 * Finds paths that avoid solid blocks and holes.
 */
public class Pathfinder {
    
    private final ChunkManager world;
    private final float blockSize;
    
    // Maximum path length to prevent excessive computation
    private static final int MAX_PATH_LENGTH = 50;
    
    // Node for A* algorithm
    private static class Node {
        final int x, y, z;
        float gCost; // Cost from start
        float hCost; // Heuristic cost to goal
        Node parent;
        
        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
        
        float fCost() {
            return gCost + hCost;
        }
        
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (o == null || getClass() != o.getClass()) return false;
            Node node = (Node) o;
            return x == node.x && y == node.y && z == node.z;
        }
        
        @Override
        public int hashCode() {
            return x * 73856093 ^ y * 19349663 ^ z * 83492791;
        }
    }
    
    public Pathfinder(ChunkManager world, float blockSize) {
        this.world = world;
        this.blockSize = blockSize;
    }
    
    /**
     * Find a path from start to goal position.
     * @param startPos Starting world position
     * @param goalPos Goal world position
     * @return List of waypoints (world positions), or empty list if no path found
     */
    public List<Vector3> findPath(Vector3 startPos, Vector3 goalPos) {
        // Convert world positions to block coordinates
        int startX = (int) Math.floor(startPos.x / blockSize);
        int startY = (int) Math.floor(startPos.y / blockSize);
        int startZ = (int) Math.floor(startPos.z / blockSize);
        
        int goalX = (int) Math.floor(goalPos.x / blockSize);
        int goalY = (int) Math.floor(goalPos.y / blockSize);
        int goalZ = (int) Math.floor(goalPos.z / blockSize);
        
        // A* algorithm
        PriorityQueue<Node> openSet = new PriorityQueue<>(Comparator.comparingDouble(Node::fCost));
        Set<Node> closedSet = new HashSet<>();
        Map<Integer, Node> allNodes = new HashMap<>();
        
        Node startNode = new Node(startX, startY, startZ);
        startNode.gCost = 0;
        startNode.hCost = heuristic(startX, startY, startZ, goalX, goalY, goalZ);
        
        openSet.add(startNode);
        allNodes.put(nodeKey(startX, startY, startZ), startNode);
        
        // Direction offsets (4 cardinal + 4 diagonal on XZ plane)
        int[][] directions = {
            {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1},  // Cardinal
            {1, 0, 1}, {1, 0, -1}, {-1, 0, 1}, {-1, 0, -1} // Diagonal
        };
        
        int iterations = 0;
        while (!openSet.isEmpty() && iterations < MAX_PATH_LENGTH * 100) {
            iterations++;
            
            Node current = openSet.poll();
            
            // Check if we reached the goal (within 1 block tolerance for Y)
            if (current.x == goalX && current.z == goalZ && Math.abs(current.y - goalY) <= 2) {
                return reconstructPath(current);
            }
            
            closedSet.add(current);
            
            // Explore neighbors
            for (int[] dir : directions) {
                int nx = current.x + dir[0];
                int nz = current.z + dir[2];
                
                // Find the Y level where the entity can stand
                int ny = findStandingY(nx, current.y, nz);
                if (ny == -1) continue; // No valid standing position
                
                // Check if the height difference is walkable (can step up 1 block or fall up to 3)
                int yDiff = ny - current.y;
                if (yDiff > 1 || yDiff < -3) continue; // Can't climb more than 1 block or fall more than 3
                
                Node neighbor = allNodes.computeIfAbsent(nodeKey(nx, ny, nz), k -> new Node(nx, ny, nz));
                
                if (closedSet.contains(neighbor)) continue;
                
                // Calculate movement cost (diagonal is slightly more expensive)
                float moveCost = (dir[0] != 0 && dir[2] != 0) ? 1.414f : 1.0f;
                // Add cost for height changes
                if (yDiff != 0) moveCost += Math.abs(yDiff) * 0.5f;
                
                float tentativeG = current.gCost + moveCost;
                
                if (tentativeG < neighbor.gCost || neighbor.gCost == 0) {
                    neighbor.parent = current;
                    neighbor.gCost = tentativeG;
                    neighbor.hCost = heuristic(nx, ny, nz, goalX, goalY, goalZ);
                    
                    if (!openSet.contains(neighbor)) {
                        openSet.add(neighbor);
                    }
                }
            }
        }
        
        // No path found
        return new ArrayList<>();
    }
    
    /**
     * Find the Y level where an entity can stand at the given XZ position.
     * Returns -1 if no valid standing position found.
     */
    private int findStandingY(int x, int startY, int z) {
        // Search up to 3 blocks up and 4 blocks down from startY
        for (int yOffset = 1; yOffset >= -4; yOffset--) {
            int y = startY + yOffset;
            if (y < 0) continue;
            
            // Check if we can stand here (solid block below, air at feet and head level)
            boolean solidBelow = world.isSolid(x, y - 1, z);
            boolean airAtFeet = !world.isSolid(x, y, z);
            boolean airAtHead = !world.isSolid(x, y + 1, z);
            
            if (solidBelow && airAtFeet && airAtHead) {
                return y;
            }
        }
        return -1;
    }
    
    /**
     * Calculate heuristic distance (Euclidean).
     */
    private float heuristic(int x1, int y1, int z1, int x2, int y2, int z2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    
    /**
     * Create a unique key for a node position.
     */
    private int nodeKey(int x, int y, int z) {
        return x * 73856093 ^ y * 19349663 ^ z * 83492791;
    }
    
    /**
     * Reconstruct the path from goal to start.
     */
    private List<Vector3> reconstructPath(Node goalNode) {
        List<Vector3> path = new ArrayList<>();
        Node current = goalNode;
        
        while (current != null) {
            // Convert block position to world position (center of block)
            float wx = current.x * blockSize + blockSize * 0.5f;
            float wy = current.y * blockSize;
            float wz = current.z * blockSize + blockSize * 0.5f;
            path.add(new Vector3(wx, wy, wz));
            current = current.parent;
        }
        
        // Reverse to get start->goal order
        Collections.reverse(path);
        
        // Simplify path by removing intermediate waypoints on straight lines
        return simplifyPath(path);
    }
    
    /**
     * Simplify path by removing unnecessary intermediate waypoints.
     */
    private List<Vector3> simplifyPath(List<Vector3> path) {
        if (path.size() <= 2) return path;
        
        List<Vector3> simplified = new ArrayList<>();
        simplified.add(path.get(0));
        
        for (int i = 1; i < path.size() - 1; i++) {
            Vector3 prev = path.get(i - 1);
            Vector3 curr = path.get(i);
            Vector3 next = path.get(i + 1);
            
            // Check if current point is on a straight line between prev and next
            float dx1 = curr.x - prev.x;
            float dz1 = curr.z - prev.z;
            float dx2 = next.x - curr.x;
            float dz2 = next.z - curr.z;
            
            // If direction changes or there's a height change, keep this waypoint
            boolean directionChange = Math.abs(dx1 * dz2 - dx2 * dz1) > 0.001f;
            boolean heightChange = Math.abs(curr.y - prev.y) > 0.1f || Math.abs(next.y - curr.y) > 0.1f;
            
            if (directionChange || heightChange) {
                simplified.add(curr);
            }
        }
        
        simplified.add(path.get(path.size() - 1));
        return simplified;
    }
}
