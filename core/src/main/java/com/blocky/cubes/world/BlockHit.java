package com.blocky.cubes.world;

import com.badlogic.gdx.math.Vector3;

public class BlockHit {
    public final int hitX;
    public final int hitY;
    public final int hitZ;
    public final int lastEmptyX;
    public final int lastEmptyY;
    public final int lastEmptyZ;
    public final boolean hasLastEmpty;
    public final Vector3 hitNormal;

    public BlockHit(int hitX, int hitY, int hitZ,
                    int lastEmptyX, int lastEmptyY, int lastEmptyZ,
                    boolean hasLastEmpty,
                    Vector3 hitNormal) {
        this.hitX = hitX;
        this.hitY = hitY;
        this.hitZ = hitZ;
        this.lastEmptyX = lastEmptyX;
        this.lastEmptyY = lastEmptyY;
        this.lastEmptyZ = lastEmptyZ;
        this.hasLastEmpty = hasLastEmpty;
        this.hitNormal = hitNormal;
    }
}
