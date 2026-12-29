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

package com.teammoeg.frostedheart.content.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Finds the biome at the center of a 4-block brick for one chunk, with the same result as {@link Level#getBiome}.
 * <p>
 * Vanilla blends biome borders by comparing eight hashed distances for every lookup. The cell it picks depends only on
 * the world seed and the position, so it is stored here for each brick. The biome itself is read from the chunk every
 * time, so a changed biome is seen at once.
 */
public final class BrickBiomeCells {
    /** One byte per brick: zero until the first lookup, then {@code 8 + dx + 2 * dy + 4 * dz} of the picked cell. */
    private byte[] cells;

    /** The biome at block {@code (4 * quartX + 2, 4 * quartY + 2, 4 * quartZ + 2)}, which lies in {@code chunk}. */
    public Holder<Biome> at(Level level, LevelChunk chunk, int quartX, int quartY, int quartZ) {
        int layer = quartY - QuartPos.fromBlock(chunk.getMinBuildHeight());
        int layers = QuartPos.fromBlock(chunk.getHeight());
        if (layer < 0 || layer >= layers) {
            return level.getBiome(center(quartX, quartY, quartZ));
        }
        if (cells == null) {
            cells = new byte[layers << 4];
        }
        int index = layer << 4 | (quartZ & 3) << 2 | quartX & 3;
        int cell = cells[index];
        if (cell == 0) {
            cells[index] = (byte) (cell = pickCell(level, quartX, quartY, quartZ));
        }
        int cellX = quartX + (cell & 1);
        int cellY = quartY + (cell >> 1 & 1);
        int cellZ = quartZ + (cell >> 2 & 1);
        return QuartPos.toSection(cellX) == chunk.getPos().x && QuartPos.toSection(cellZ) == chunk.getPos().z
                ? chunk.getNoiseBiome(cellX, cellY, cellZ)
                : level.getNoiseBiome(cellX, cellY, cellZ);
    }

    /** Runs the vanilla lookup once and records which cell it reads. */
    private static int pickCell(Level level, int quartX, int quartY, int quartZ) {
        int[] picked = new int[1];
        level.getBiomeManager().withDifferentSource((x, y, z) -> {
            picked[0] = 8 + (x - quartX) + 2 * (y - quartY) + 4 * (z - quartZ);
            return null;
        }).getBiome(center(quartX, quartY, quartZ));
        return picked[0];
    }

    private static BlockPos center(int quartX, int quartY, int quartZ) {
        return new BlockPos((quartX << 2) + 2, (quartY << 2) + 2, (quartZ << 2) + 2);
    }
}
