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

import net.minecraft.world.level.chunk.LevelChunkSection;

/** The blocks of one chunk section that have a rule of the climate pass, one bit per cell {@code x | z << 4 | y << 8}. */
public final class ClimateTickBlocks {
    private final long[] words = new long[LevelChunkSection.SECTION_SIZE >> 6];
    private int count;

    ClimateTickBlocks(LevelChunkSection section) {
        for (int cell = 0; cell < LevelChunkSection.SECTION_SIZE; cell++) {
            if (ClimateTickFlags.of(section.getBlockState(cell & 15, cell >>> 8, cell >>> 4 & 15)) != 0) {
                words[cell >>> 6] |= 1L << cell;
                count++;
            }
        }
    }

    void set(int cell, boolean hasRule) {
        long word = words[cell >>> 6];
        long changed = hasRule ? word | 1L << cell : word & ~(1L << cell);
        if (changed != word) {
            words[cell >>> 6] = changed;
            count += hasRule ? 1 : -1;
        }
    }

    int count() {
        return count;
    }

    /** The cell of the block at {@code rank} among the blocks with a rule, for a rank below {@link #count}. */
    int cellAt(int rank) {
        int word = 0;
        int inWord = Long.bitCount(words[0]);
        while (rank >= inWord) {
            rank -= inWord;
            inWord = Long.bitCount(words[++word]);
        }
        long bits = words[word];
        while (rank-- > 0) {
            bits &= bits - 1L;
        }
        return word << 6 | Long.numberOfTrailingZeros(bits);
    }
}
