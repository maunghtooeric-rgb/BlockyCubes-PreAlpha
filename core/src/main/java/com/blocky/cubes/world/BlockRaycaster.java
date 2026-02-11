package com.blocky.cubes.world;

import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.Ray;

public class BlockRaycaster {
    public BlockHit cast(Ray ray, ChunkManager world, float maxDistance) {
        Vector3 origin = ray.origin;
        Vector3 dir = ray.direction.cpy().nor();

        float blockSize = world.getBlockSize();
        int x = MathUtils.floor(origin.x / blockSize);
        int y = MathUtils.floor(origin.y / blockSize);
        int z = MathUtils.floor(origin.z / blockSize);

        int stepX = dir.x > 0 ? 1 : (dir.x < 0 ? -1 : 0);
        int stepY = dir.y > 0 ? 1 : (dir.y < 0 ? -1 : 0);
        int stepZ = dir.z > 0 ? 1 : (dir.z < 0 ? -1 : 0);

        float tDeltaX = stepX != 0 ? blockSize / Math.abs(dir.x) : Float.POSITIVE_INFINITY;
        float tDeltaY = stepY != 0 ? blockSize / Math.abs(dir.y) : Float.POSITIVE_INFINITY;
        float tDeltaZ = stepZ != 0 ? blockSize / Math.abs(dir.z) : Float.POSITIVE_INFINITY;

        float nextBoundaryX = stepX > 0 ? (x + 1) * blockSize : x * blockSize;
        float nextBoundaryY = stepY > 0 ? (y + 1) * blockSize : y * blockSize;
        float nextBoundaryZ = stepZ > 0 ? (z + 1) * blockSize : z * blockSize;

        float tMaxX = stepX != 0 ? (nextBoundaryX - origin.x) / dir.x : Float.POSITIVE_INFINITY;
        float tMaxY = stepY != 0 ? (nextBoundaryY - origin.y) / dir.y : Float.POSITIVE_INFINITY;
        float tMaxZ = stepZ != 0 ? (nextBoundaryZ - origin.z) / dir.z : Float.POSITIVE_INFINITY;

        int lastEmptyX = 0, lastEmptyY = 0, lastEmptyZ = 0;
        boolean hasLastEmpty = false;
        Vector3 lastStepNormal = new Vector3();

        float t = 0f;
        while (t <= maxDistance) {
            if (world.isSolid(x, y, z)) {
                return new BlockHit(x, y, z, lastEmptyX, lastEmptyY, lastEmptyZ, hasLastEmpty, lastStepNormal.cpy());
            }

            if (world.isInBounds(x, y, z)) {
                hasLastEmpty = true;
                lastEmptyX = x;
                lastEmptyY = y;
                lastEmptyZ = z;
            }

            if (tMaxX <= tMaxY && tMaxX <= tMaxZ) {
                x += stepX;
                t = tMaxX;
                tMaxX += tDeltaX;
                lastStepNormal.set(-stepX, 0f, 0f);
            } else if (tMaxY <= tMaxZ) {
                y += stepY;
                t = tMaxY;
                tMaxY += tDeltaY;
                lastStepNormal.set(0f, -stepY, 0f);
            } else {
                z += stepZ;
                t = tMaxZ;
                tMaxZ += tDeltaZ;
                lastStepNormal.set(0f, 0f, -stepZ);
            }
        }

        return null;
    }
}
