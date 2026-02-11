package com.blocky.cubes.util;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.graphics.Color;
import com.blocky.cubes.world.SimplexNoise;

/**
 * Comprehensive math utility library for game development.
 * Provides easy-to-use methods for common game development tasks
 * without requiring deep mathematical knowledge.
 * 
 * All methods are designed to be intuitive and handle edge cases automatically.
 */
public class GameMath {
    
    // Static noise generator for utility methods
    private static final SimplexNoise noiseGenerator = new SimplexNoise(12345);
    
    // ==================== BASIC MATH ====================
    
    /**
     * Linear interpolation between two values
     * @param start Starting value
     * @param end Ending value  
     * @param t Interpolation factor (0-1)
     * @return Interpolated value
     */
    public static float lerp(float start, float end, float t) {
        return start + (end - start) * Math.max(0, Math.min(1, t));
    }
    
    /**
     * Smooth interpolation using smoothstep function
     * @param start Starting value
     * @param end Ending value
     * @param t Interpolation factor (0-1)
     * @return Smoothly interpolated value
     */
    public static float smoothStep(float start, float end, float t) {
        t = Math.max(0, Math.min(1, t));
        t = t * t * (3f - 2f * t); // Smoothstep formula
        return lerp(start, end, t);
    }
    
    /**
     * Clamp value between min and max
     */
    public static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
    
    /**
     * Clamp int value between min and max
     */
    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
    
    /**
     * Normalize angle to 0-360 degrees range
     */
    public static float normalizeAngle(float angle) {
        angle = angle % 360f;
        if (angle < 0) angle += 360f;
        return angle;
    }
    
    // ==================== DISTANCE CALCULATIONS ====================
    
    /**
     * Distance between two 2D points
     */
    public static float distance(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
    
    /**
     * Distance between two 3D points
     */
    public static float distance3D(float x1, float y1, float z1, float x2, float y2, float z2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    
    /**
     * Distance between two Vector3 points
     */
    public static float distance3D(Vector3 a, Vector3 b) {
        return distance3D(a.x, a.y, a.z, b.x, b.y, b.z);
    }
    
    /**
     * Squared distance (faster, use for comparisons)
     */
    public static float distanceSquared(float x1, float y1, float x2, float y2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        return dx * dx + dy * dy;
    }
    
    /**
     * Squared 3D distance (faster, use for comparisons)
     */
    public static float distanceSquared3D(float x1, float y1, float z1, float x2, float y2, float z2) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        return dx * dx + dy * dy + dz * dz;
    }
    
    /**
     * Check if point is within range of center
     */
    public static boolean inRange(Vector3 point, Vector3 center, float range) {
        return distanceSquared3D(point.x, point.y, point.z, center.x, center.y, center.z) <= range * range;
    }
    
    /**
     * Check if 2D point is within range of center
     */
    public static boolean inRange(Vector2 point, Vector2 center, float range) {
        return distanceSquared(point.x, point.y, center.x, center.y) <= range * range;
    }
    
    // ==================== ANGLE AND ROTATION ====================
    
    /**
     * Convert degrees to radians
     */
    public static float degreesToRadians(float degrees) {
        return degrees * MathUtils.degreesToRadians;
    }
    
    /**
     * Convert radians to degrees
     */
    public static float radiansToDegrees(float radians) {
        return radians * MathUtils.radiansToDegrees;
    }
    
    /**
     * Calculate angle between two 2D points (in degrees)
     */
    public static float angleBetweenPoints(float x1, float y1, float x2, float y2) {
        return radiansToDegrees((float) Math.atan2(y2 - y1, x2 - x1));
    }
    
    /**
     * Calculate angle between two Vector3 points (in degrees, Y-axis rotation)
     */
    public static float angleBetweenPoints(Vector3 from, Vector3 to) {
        return angleBetweenPoints(from.x, from.z, to.x, to.z);
    }
    
    /**
     * Get shortest angle difference between two angles
     */
    public static float angleDifference(float angle1, float angle2) {
        float diff = normalizeAngle(angle2) - normalizeAngle(angle1);
        if (diff > 180f) diff -= 360f;
        if (diff < -180f) diff += 360f;
        return diff;
    }
    
    /**
     * Rotate a 2D point around origin
     */
    public static Vector2 rotatePoint(Vector2 point, float angleDegrees) {
        float radians = degreesToRadians(angleDegrees);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        
        float x = point.x * cos - point.y * sin;
        float y = point.x * sin + point.y * cos;
        
        return new Vector2(x, y);
    }
    
    /**
     * Rotate a 2D point around a center point
     */
    public static Vector2 rotatePointAround(Vector2 point, Vector2 center, float angleDegrees) {
        Vector2 translated = new Vector2(point.x - center.x, point.y - center.y);
        Vector2 rotated = rotatePoint(translated, angleDegrees);
        return new Vector2(rotated.x + center.x, rotated.y + center.y);
    }
    
    // ==================== MOVEMENT AND PHYSICS ====================
    
    /**
     * Move position toward target by maximum distance
     */
    public static Vector3 moveToward(Vector3 current, Vector3 target, float maxDistance) {
        Vector3 direction = new Vector3(target).sub(current);
        float distance = direction.len();
        
        if (distance <= maxDistance || distance == 0) {
            return new Vector3(target);
        } else {
            return new Vector3(current).add(direction.scl(maxDistance / distance));
        }
    }
    
    /**
     * Move 2D position toward target by maximum distance
     */
    public static Vector2 moveToward(Vector2 current, Vector2 target, float maxDistance) {
        Vector2 direction = new Vector2(target).sub(current);
        float distance = direction.len();
        
        if (distance <= maxDistance || distance == 0) {
            return new Vector2(target);
        } else {
            return new Vector2(current).add(direction.scl(maxDistance / distance));
        }
    }
    
    /**
     * Apply gravity to velocity
     */
    public static Vector3 applyGravity(Vector3 velocity, float gravity, float delta) {
        return new Vector3(velocity.x, velocity.y + gravity * delta, velocity.z);
    }
    
    /**
     * Bounce velocity off a surface with normal
     */
    public static Vector3 bounce(Vector3 velocity, Vector3 normal) {
        return new Vector3(velocity).sub(normal.scl(2 * velocity.dot(normal)));
    }
    
    /**
     * Dampen velocity (apply friction)
     */
    public static Vector3 dampen(Vector3 velocity, float dampingFactor) {
        return new Vector3(velocity).scl(dampingFactor);
    }
    
    /**
     * Get direction vector from one point to another
     */
    public static Vector3 getDirection(Vector3 from, Vector3 to) {
        Vector3 direction = new Vector3(to).sub(from);
        return direction.nor();
    }
    
    // ==================== RANDOMNESS ====================
    
    /**
     * Random float in range [min, max]
     */
    public static float randomInRange(float min, float max) {
        return MathUtils.random(min, max);
    }
    
    /**
     * Random int in range [min, max] (inclusive)
     */
    public static int randomIntInRange(int min, int max) {
        return MathUtils.random(min, max);
    }
    
    /**
     * Random boolean with given probability
     */
    public static boolean randomChance(float probability) {
        return MathUtils.random() < probability;
    }
    
    /**
     * Random point in circle (uniform distribution)
     */
    public static Vector2 randomPointInCircle(float radius) {
        float angle = MathUtils.random() * MathUtils.PI2;
        float r = (float) Math.sqrt(MathUtils.random()) * radius;
        return new Vector2(r * MathUtils.cos(angle), r * MathUtils.sin(angle));
    }
    
    /**
     * Random point on circle edge
     */
    public static Vector2 randomPointOnCircle(float radius) {
        float angle = MathUtils.random() * MathUtils.PI2;
        return new Vector2(radius * MathUtils.cos(angle), radius * MathUtils.sin(angle));
    }
    
    /**
     * Random point in sphere (uniform distribution)
     */
    public static Vector3 randomPointInSphere(float radius) {
        float theta = MathUtils.random() * MathUtils.PI2;
        float phi = (float) Math.acos(2 * MathUtils.random() - 1);
        float r = (float) Math.cbrt(MathUtils.random()) * radius;
        
        float x = r * MathUtils.sin(phi) * MathUtils.cos(theta);
        float y = r * MathUtils.sin(phi) * MathUtils.sin(theta);
        float z = r * MathUtils.cos(phi);
        
        return new Vector3(x, y, z);
    }
    
    /**
     * Random point on sphere surface
     */
    public static Vector3 randomPointOnSphere(float radius) {
        float theta = MathUtils.random() * MathUtils.PI2;
        float phi = (float) Math.acos(2 * MathUtils.random() - 1);
        
        float x = radius * MathUtils.sin(phi) * MathUtils.cos(theta);
        float y = radius * MathUtils.sin(phi) * MathUtils.sin(theta);
        float z = radius * MathUtils.cos(phi);
        
        return new Vector3(x, y, z);
    }
    
    // ==================== GEOMETRY HELPERS ====================
    
    /**
     * Check if point is inside circle
     */
    public static boolean pointInCircle(Vector2 point, Vector2 center, float radius) {
        return distanceSquared(point.x, point.y, center.x, center.y) <= radius * radius;
    }
    
    /**
     * Check if point is inside rectangle
     */
    public static boolean pointInRect(Vector2 point, float x, float y, float width, float height) {
        return point.x >= x && point.x <= x + width && point.y >= y && point.y <= y + height;
    }
    
    /**
     * Check if point is inside rectangle defined by corners
     */
    public static boolean pointInRect(Vector2 point, Vector2 corner1, Vector2 corner2) {
        float minX = Math.min(corner1.x, corner2.x);
        float maxX = Math.max(corner1.x, corner2.x);
        float minY = Math.min(corner1.y, corner2.y);
        float maxY = Math.max(corner1.y, corner2.y);
        
        return point.x >= minX && point.x <= maxX && point.y >= minY && point.y <= maxY;
    }
    
    /**
     * Check if point is inside sphere
     */
    public static boolean pointInSphere(Vector3 point, Vector3 center, float radius) {
        return distanceSquared3D(point.x, point.y, point.z, center.x, center.y, center.z) <= radius * radius;
    }
    
    /**
     * Check if point is inside axis-aligned bounding box
     */
    public static boolean pointInAABB(Vector3 point, Vector3 min, Vector3 max) {
        return point.x >= min.x && point.x <= max.x &&
               point.y >= min.y && point.y <= max.y &&
               point.z >= min.z && point.z <= max.z;
    }
    
    /**
     * Find nearest point on line segment to a given point
     */
    public static Vector3 nearestPointOnLine(Vector3 point, Vector3 lineStart, Vector3 lineEnd) {
        Vector3 line = new Vector3(lineEnd).sub(lineStart);
        float length = line.len();
        
        if (length == 0) return new Vector3(lineStart);
        
        Vector3 lineNorm = line.nor();
        Vector3 pointRelative = new Vector3(point).sub(lineStart);
        float distance = pointRelative.dot(lineNorm);
        
        distance = clamp(distance, 0, length);
        return new Vector3(lineStart).add(lineNorm.scl(distance));
    }
    
    /**
     * Check if two circles intersect
     */
    public static boolean circlesIntersect(Vector2 center1, float radius1, Vector2 center2, float radius2) {
        float distanceSquared = distanceSquared(center1.x, center1.y, center2.x, center2.y);
        float radiusSum = radius1 + radius2;
        return distanceSquared <= radiusSum * radiusSum;
    }
    
    /**
     * Check if two spheres intersect
     */
    public static boolean spheresIntersect(Vector3 center1, float radius1, Vector3 center2, float radius2) {
        float distanceSquared = distanceSquared3D(center1.x, center1.y, center1.z, center2.x, center2.y, center2.z);
        float radiusSum = radius1 + radius2;
        return distanceSquared <= radiusSum * radiusSum;
    }
    
    // ==================== TERRAIN AND NOISE HELPERS ====================
    
    /**
     * Simple Perlin noise approximation for terrain generation
     * @param x X coordinate
     * @param y Y coordinate  
     * @param scale Noise scale (smaller = more detailed)
     * @param octaves Number of noise layers
     * @param persistence How much each octave contributes
     * @return Noise value between -1 and 1
     */
    public static float perlinNoise(float x, float y, float scale, int octaves, float persistence) {
        float total = 0;
        float amplitude = 1;
        float frequency = scale;
        float maxValue = 0;
        
        for (int i = 0; i < octaves; i++) {
            total += noiseGenerator.noise2D(x * frequency, y * frequency) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= 2;
        }
        
        return total / maxValue;
    }
    
    /**
     * Fractional Brownian Motion noise (more organic than simple Perlin)
     */
    public static float fbmNoise(float x, float y, float scale, int octaves, float persistence, float lacunarity) {
        float total = 0;
        float amplitude = 1;
        float frequency = scale;
        float maxValue = 0;
        
        for (int i = 0; i < octaves; i++) {
            total += noiseGenerator.noise2D(x * frequency, y * frequency) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= lacunarity;
        }
        
        return total / maxValue;
    }
    
    /**
     * Ridge noise (good for mountains and ridges)
     */
    public static float ridgeNoise(float x, float y, float scale, int octaves, float persistence) {
        float total = 0;
        float amplitude = 1;
        float frequency = scale;
        float maxValue = 0;
        
        for (int i = 0; i < octaves; i++) {
            float n = (float) Math.abs(noiseGenerator.noise2D(x * frequency, y * frequency));
            total += (1 - n) * amplitude;
            maxValue += amplitude;
            amplitude *= persistence;
            frequency *= 2;
        }
        
        return total / maxValue;
    }
    
    // ==================== AI AND MOVEMENT HELPERS ====================
    
    /**
     * Calculate pursuit intercept point
     * @param pursuer Position of pursuer
     * @param target Position of target  
     * @param targetVelocity Velocity of target
     * @param pursuerSpeed Speed of pursuer
     * @return Point where pursuer should aim to intercept
     */
    public static Vector3 calculateIntercept(Vector3 pursuer, Vector3 target, Vector3 targetVelocity, float pursuerSpeed) {
        Vector3 relativePos = new Vector3(target).sub(pursuer);
        Vector3 relativeVel = new Vector3(targetVelocity);
        
        float a = relativeVel.dot(relativeVel) - pursuerSpeed * pursuerSpeed;
        float b = 2 * relativeVel.dot(relativePos);
        float c = relativePos.dot(relativePos);
        
        if (a == 0) {
            // Target moving directly toward/away at same speed
            return new Vector3(target);
        }
        
        float discriminant = b * b - 4 * a * c;
        if (discriminant < 0) {
            // No intercept possible
            return new Vector3(target);
        }
        
        float t = (-b - (float) Math.sqrt(discriminant)) / (2 * a);
        if (t < 0) {
            // Intercept is in the past
            return new Vector3(target);
        }
        
        return new Vector3(target).add(relativeVel.scl(t));
    }
    
    /**
     * Calculate flee direction away from threat
     */
    public static Vector3 calculateFleeDirection(Vector3 from, Vector3 threat) {
        return getDirection(threat, from);
    }
    
    /**
     * Calculate wander direction
     */
    public static Vector3 calculateWanderDirection(Vector3 currentDirection, float maxTurnAngle) {
        float turnAngle = randomInRange(-maxTurnAngle, maxTurnAngle);
        
        // Create rotation around Y axis
        float cos = (float) Math.cos(degreesToRadians(turnAngle));
        float sin = (float) Math.sin(degreesToRadians(turnAngle));
        
        float newX = currentDirection.x * cos - currentDirection.z * sin;
        float newZ = currentDirection.x * sin + currentDirection.z * cos;
        
        Vector3 newDirection = new Vector3(newX, currentDirection.y, newZ);
        return newDirection.nor();
    }
    
    /**
     * Check if point has line of sight to target (simple check)
     */
    public static boolean hasLineOfSight(Vector3 start, Vector3 end, float obstacleCheckDistance) {
        // This is a simplified version - in practice you'd check against actual terrain
        Vector3 direction = getDirection(start, end);
        float distance = distance3D(start, end);
        
        // Check points along the line
        int checks = (int) (distance / obstacleCheckDistance);
        for (int i = 1; i < checks; i++) {
            new Vector3(start).add(direction.scl(i * obstacleCheckDistance));
            // In practice, you'd check if this point is inside terrain blocks here
            // For now, assume clear line of sight
        }
        
        return true;
    }
    
    // ==================== EASING FUNCTIONS ====================
    
    /**
     * Ease in quad (quadratic easing)
     */
    public static float easeInQuad(float t) {
        return t * t;
    }
    
    /**
     * Ease out quad (quadratic easing)
     */
    public static float easeOutQuad(float t) {
        return 1 - (1 - t) * (1 - t);
    }
    
    /**
     * Ease in-out quad (quadratic easing)
     */
    public static float easeInOutQuad(float t) {
        return t < 0.5f ? 2 * t * t : 1 - (float) Math.pow(-2 * t + 2, 2) / 2;
    }
    
    /**
     * Ease in cubic (cubic easing)
     */
    public static float easeInCubic(float t) {
        return t * t * t;
    }
    
    /**
     * Ease out cubic (cubic easing)
     */
    public static float easeOutCubic(float t) {
        return 1 - (float) Math.pow(1 - t, 3);
    }
    
    /**
     * Ease in-out cubic (cubic easing)
     */
    public static float easeInOutCubic(float t) {
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }
    
    // ==================== COLOR HELPERS ====================
    
    /**
     * Interpolate between two colors
     */
    public static Color lerpColor(Color color1, Color color2, float t) {
        t = clamp(t, 0, 1);
        return new Color(
            lerp(color1.r, color2.r, t),
            lerp(color1.g, color2.g, t),
            lerp(color1.b, color2.b, t),
            lerp(color1.a, color2.a, t)
        );
    }
    
    /**
     * Convert HSV to RGB color
     */
    public static Color hsvToRgb(float h, float s, float v) {
        h = normalizeAngle(h) / 360f;
        s = clamp(s, 0, 1);
        v = clamp(v, 0, 1);
        
        float r, g, b;
        
        int i = (int) (h * 6);
        float f = h * 6 - i;
        float p = v * (1 - s);
        float q = v * (1 - f * s);
        float t_val = v * (1 - (1 - f) * s);
        
        switch (i % 6) {
            case 0: r = v; g = t_val; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t_val; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t_val; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        
        return new Color(r, g, b, 1);
    }
    
    // ==================== TRIGONOMETRY SHORTCUTS ====================
    
    /**
     * Cosine that takes degrees
     */
    public static float cos(float degrees) {
        return MathUtils.cosDeg(degrees);
    }
    
    /**
     * Sine that takes degrees
     */
    public static float sin(float degrees) {
        return MathUtils.sinDeg(degrees);
    }
    
    /**
     * Tangent that takes degrees
     */
    public static float tan(float degrees) {
        return (float) Math.tan(degreesToRadians(degrees));
    }
    
    /**
     * Arc cosine that returns degrees
     */
    public static float acos(float value) {
        return radiansToDegrees((float) Math.acos(clamp(value, -1, 1)));
    }
    
    /**
     * Arc sine that returns degrees
     */
    public static float asin(float value) {
        return radiansToDegrees((float) Math.asin(clamp(value, -1, 1)));
    }
    
    /**
     * Arc tangent that returns degrees
     */
    public static float atan(float value) {
        return radiansToDegrees((float) Math.atan(value));
    }
    
    /**
     * Arc tangent of y/x that returns degrees
     */
    public static float atan2(float y, float x) {
        return radiansToDegrees((float) Math.atan2(y, x));
    }
}
