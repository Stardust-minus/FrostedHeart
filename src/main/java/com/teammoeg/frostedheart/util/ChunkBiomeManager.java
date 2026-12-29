/*
 * Copyright (c) 2026 TeamMoeg
 *
 * This file is part of Frosted Heart.
 *
 * Frosted Heart is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3.
 *
 * Frosted Heart is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Frosted Heart. If not, see <https://www.gnu.org/licenses/>.
 *
 */


package com.teammoeg.frostedheart.util;

import com.teammoeg.frostedheart.mixin.minecraft.accessors.BiomeManagerAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.LinearCongruentialGenerator;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

/**
 * {@link BiomeManager} view for the blocks of one chunk, with the same results as the original.
 *
 * <p>Vanilla picks one of the eight noise biomes around a block by comparing eight randomly offset
 * distances. All blocks of a 4x4x4 cell share those eight candidates: when they are the same biome
 * the comparison cannot change the answer, otherwise the random offsets are computed once per
 * candidate. Use only after the biomes of this chunk and its neighbours are final.</p>
 */
public final class ChunkBiomeManager extends BiomeManager {
    /** Cells of blocks {@code -2..13} relative to the chunk, plus the far corner. */
    private static final int CORNERS_XZ = 6;
    private static final byte UNIFORM = 1, MIXED = 2;
    private static final int OFFSET_READY = 1 << 30;
    /** Every value of {@code BiomeManager.getFiddle}. */
    private static final double[] OFFSETS = new double[1024];

    static {
        for (int i = 0; i < OFFSETS.length; i++) {
            OFFSETS[i] = ((double) i / 1024.0D - 0.5D) * 0.9D;
        }
    }

    private final NoiseBiomeSource source;
    private final long zoomSeed;
    private final int minX, minY, minZ, cornersY;
    private final Holder<Biome>[] corners;
    private final int[] cornerOffsets;
    private final byte[] cells;

    @SuppressWarnings("unchecked")
    public ChunkBiomeManager(BiomeManager original, ChunkPos chunk, LevelHeightAccessor height) {
        super(((BiomeManagerAccessor) original).getNoiseBiomeSource(), ((BiomeManagerAccessor) original).getBiomeZoomSeed());
        this.source = ((BiomeManagerAccessor) original).getNoiseBiomeSource();
        this.zoomSeed = ((BiomeManagerAccessor) original).getBiomeZoomSeed();
        this.minX = QuartPos.fromBlock(chunk.getMinBlockX() - 2);
        this.minZ = QuartPos.fromBlock(chunk.getMinBlockZ() - 2);
        this.minY = QuartPos.fromBlock(height.getMinBuildHeight() - 2);
        this.cornersY = QuartPos.fromBlock(height.getMaxBuildHeight()) - this.minY + 2;
        int size = CORNERS_XZ * CORNERS_XZ * cornersY;
        this.corners = new Holder[size];
        this.cornerOffsets = new int[size];
        this.cells = new byte[size];
    }

    @Override
    public Holder<Biome> getBiome(BlockPos pos) {
        int blockX = pos.getX() - 2, blockY = pos.getY() - 2, blockZ = pos.getZ() - 2;
        int x = (blockX >> 2) - minX, y = (blockY >> 2) - minY, z = (blockZ >> 2) - minZ;
        if (x < 0 || y < 0 || z < 0 || x >= CORNERS_XZ - 1 || y >= cornersY - 1 || z >= CORNERS_XZ - 1) {
            return super.getBiome(pos);
        }
        int cell = index(x, y, z);
        byte state = cells[cell];
        if (state == 0) {
            cells[cell] = state = isUniform(x, y, z) ? UNIFORM : MIXED;
        }
        return state == UNIFORM ? corners[cell] : nearest(x, y, z, blockX & 3, blockY & 3, blockZ & 3);
    }

    private static int index(int x, int y, int z) {
        return (y * CORNERS_XZ + z) * CORNERS_XZ + x;
    }

    private Holder<Biome> corner(int x, int y, int z) {
        int index = index(x, y, z);
        Holder<Biome> biome = corners[index];
        if (biome == null) {
            corners[index] = biome = source.getNoiseBiome(minX + x, minY + y, minZ + z);
        }
        return biome;
    }

    private boolean isUniform(int x, int y, int z) {
        Holder<Biome> first = corner(x, y, z);
        boolean uniform = true;
        for (int i = 1; i < 8; i++) {
            uniform &= corner(x + (i >> 2), y + (i >> 1 & 1), z + (i & 1)) == first;
        }
        return uniform;
    }

    /** {@code BiomeManager.getBiome} with the three random offsets of a corner read from the cache. */
    private Holder<Biome> nearest(int x, int y, int z, int fractionX, int fractionY, int fractionZ) {
        double dx = (double) fractionX / 4.0D, dy = (double) fractionY / 4.0D, dz = (double) fractionZ / 4.0D;
        int best = 0;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < 8; i++) {
            int stepX = i >> 2, stepY = i >> 1 & 1, stepZ = i & 1;
            int offsets = offsets(x + stepX, y + stepY, z + stepZ);
            double distanceX = (stepX == 0 ? dx : dx - 1.0D) + OFFSETS[offsets & 1023];
            double distanceY = (stepY == 0 ? dy : dy - 1.0D) + OFFSETS[offsets >> 10 & 1023];
            double distanceZ = (stepZ == 0 ? dz : dz - 1.0D) + OFFSETS[offsets >> 20 & 1023];
            double distance = distanceZ * distanceZ + distanceY * distanceY + distanceX * distanceX;
            if (bestDistance > distance) {
                best = i;
                bestDistance = distance;
            }
        }
        return corners[index(x + (best >> 2), y + (best >> 1 & 1), z + (best & 1))];
    }

    /** The random sequence of {@code BiomeManager.getFiddledDistance}, packed as three 10-bit values. */
    private int offsets(int x, int y, int z) {
        int index = index(x, y, z);
        int packed = cornerOffsets[index];
        if (packed == 0) {
            long quartX = minX + x, quartY = minY + y, quartZ = minZ + z;
            long seed = LinearCongruentialGenerator.next(zoomSeed, quartX);
            seed = LinearCongruentialGenerator.next(seed, quartY);
            seed = LinearCongruentialGenerator.next(seed, quartZ);
            seed = LinearCongruentialGenerator.next(seed, quartX);
            seed = LinearCongruentialGenerator.next(seed, quartY);
            seed = LinearCongruentialGenerator.next(seed, quartZ);
            packed = OFFSET_READY | (int) (seed >> 24 & 1023);
            seed = LinearCongruentialGenerator.next(seed, zoomSeed);
            packed |= (int) (seed >> 24 & 1023) << 10;
            seed = LinearCongruentialGenerator.next(seed, zoomSeed);
            packed |= (int) (seed >> 24 & 1023) << 20;
            cornerOffsets[index] = packed;
        }
        return packed;
    }
}
