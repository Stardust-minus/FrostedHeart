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

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Block access of the surface stage, which reads and replaces most solid blocks of a chunk from one thread.
 *
 * <p>Goes straight to the section and falls back to {@link ChunkAccess} whenever a write could move a
 * height map, change an empty section or fall outside the world, so the chunk ends up in the same state.</p>
 */
public final class SurfaceBlocks {
    private final ChunkAccess chunk;
    private final LevelChunkSection[] sections;
    private final int minSection;
    /** Height maps a write has to keep up to date, or null if every write has to take the original path. */
    private final Heightmap[] heightmaps;

    public SurfaceBlocks(ChunkAccess chunk) {
        this.chunk = chunk;
        this.sections = chunk.getSections();
        this.minSection = chunk.getMinSection();
        this.heightmaps = heightmaps(chunk);
    }

    private static Heightmap[] heightmaps(ChunkAccess chunk) {
        if (chunk.getClass() != ProtoChunk.class || chunk.getStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT)) {
            return null;
        }
        var types = chunk.getStatus().heightmapsAfter();
        for (Heightmap.Types type : types) {
            if (!chunk.hasPrimedHeightmap(type)) {
                return null;
            }
        }
        return types.stream().map(chunk::getOrCreateHeightmapUnprimed).toArray(Heightmap[]::new);
    }

    public BlockState get(BlockPos pos) {
        int index = (pos.getY() >> 4) - minSection;
        if (index < 0 || index >= sections.length) {
            return chunk.getBlockState(pos);
        }
        LevelChunkSection section = sections[index];
        return section.hasOnlyAir() ? Blocks.AIR.defaultBlockState()
                : section.getBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15);
    }

    public void set(BlockPos pos, BlockState state) {
        int x = pos.getX() & 15, y = pos.getY(), z = pos.getZ() & 15, index = (y >> 4) - minSection;
        if (heightmaps == null || index < 0 || index >= sections.length || sections[index].hasOnlyAir() || !isBelowHeightmaps(x, y, z)) {
            chunk.setBlockState(pos, state, false);
        } else {
            sections[index].setBlockState(x, y & 15, z, state, false);
        }
    }

    /** {@link Heightmap#update} ignores blocks at least two below the first free one. */
    private boolean isBelowHeightmaps(int x, int y, int z) {
        for (Heightmap heightmap : heightmaps) {
            if (y > heightmap.getFirstAvailable(x, z) - 2) {
                return false;
            }
        }
        return true;
    }
}
