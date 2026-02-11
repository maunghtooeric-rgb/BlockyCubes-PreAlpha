package com.blocky.cubes.objects;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g3d.Material;
import com.badlogic.gdx.graphics.g3d.Model;
import com.badlogic.gdx.graphics.g3d.ModelInstance;
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute;
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder;
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder;
import com.badlogic.gdx.math.Vector3;

public class Chunky {
	
	float blockSize = 5f;
    int chunkX = 16, chunkY = 5, chunkZ = 16;
	
	public Model buildCulledChunk(int chunkX, int chunkY, int chunkZ, float blockSize) {
        boolean[][][] blocks = new boolean[chunkX][chunkY][chunkZ];
        for (int x = 0; x < chunkX; x++) {
            for (int y = 0; y < chunkY; y++) {
                for (int z = 0; z < chunkZ; z++) {
                    blocks[x][y][z] = true; // all filled for now
                }
            }
        }

        float half = blockSize * 0.5f;
        ModelBuilder builder = new ModelBuilder();
        builder.begin();
        Material mat = new Material(ColorAttribute.createDiffuse(Color.GREEN));
        MeshPartBuilder mpb = builder.part("chunk", GL20.GL_TRIANGLES, Usage.Position | Usage.Normal, mat);

        for (int x = 0; x < chunkX; x++) {
            for (int y = 0; y < chunkY; y++) {
                for (int z = 0; z < chunkZ; z++) {
                    if (!blocks[x][y][z]) continue;
                    float minX = x * blockSize;
                    float minY = y * blockSize;
                    float minZ = z * blockSize;
                    float maxX = minX + blockSize;
                    float maxY = minY + blockSize;
                    float maxZ = minZ + blockSize;

                    // +X
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x + 1, y, z)) {
                        addFace(mpb,
                                maxX, minY, minZ,
                                maxX, maxY, minZ,
                                maxX, maxY, maxZ,
                                maxX, minY, maxZ,
                                1f, 0f, 0f);
                    }
                    // -X
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x - 1, y, z)) {
                        addFace(mpb,
                                minX, minY, maxZ,
                                minX, maxY, maxZ,
                                minX, maxY, minZ,
                                minX, minY, minZ,
                                -1f, 0f, 0f);
                    }
                    // +Y
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x, y + 1, z)) {
                        addFace(mpb,
                                minX, maxY, maxZ,
                                maxX, maxY, maxZ,
                                maxX, maxY, minZ,
                                minX, maxY, minZ,
                                0f, 1f, 0f);
                    }
                    // -Y
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x, y - 1, z)) {
                        addFace(mpb,
                                minX, minY, minZ,
                                maxX, minY, minZ,
                                maxX, minY, maxZ,
                                minX, minY, maxZ,
                                0f, -1f, 0f);
                    }
                    // +Z
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x, y, z + 1)) {
                        addFace(mpb,
                                maxX, minY, maxZ,
                                maxX, maxY, maxZ,
                                minX, maxY, maxZ,
                                minX, minY, maxZ,
                                0f, 0f, 1f);
                    }
                    // -Z
                    if (!isSolid(blocks, chunkX, chunkY, chunkZ, x, y, z - 1)) {
                        addFace(mpb,
                                minX, minY, minZ,
                                minX, maxY, minZ,
                                maxX, maxY, minZ,
                                maxX, minY, minZ,
                                0f, 0f, -1f);
                    }
                }
            }
        }

        return builder.end();
    }

	public boolean isSolid(boolean[][][] blocks, int maxX, int maxY, int maxZ, int x, int y, int z) {
        return x >= 0 && x < maxX && y >= 0 && y < maxY && z >= 0 && z < maxZ && blocks[x][y][z];
    }

	public void addFace(MeshPartBuilder mpb,
                         float x1, float y1, float z1,
                         float x2, float y2, float z2,
                         float x3, float y3, float z3,
                         float x4, float y4, float z4,
                         float nx, float ny, float nz) {
        Vector3 normal = new Vector3(nx, ny, nz);
        mpb.rect(
                new Vector3(x1, y1, z1),
                new Vector3(x2, y2, z2),
                new Vector3(x3, y3, z3),
                new Vector3(x4, y4, z4),
                normal
        );
    }
	
	public Model InstancingChunkModel(Model chunkModel) {
        chunkModel = buildCulledChunk(chunkX, chunkY, chunkZ, blockSize);
        
        return chunkModel;
	}
	
	public ModelInstance InstancingChunkInstance(ModelInstance chunkInstance, Model chunkModel) {
        chunkInstance = new ModelInstance(chunkModel);
        
        return chunkInstance;
	}
}
