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

import com.teammoeg.frostedheart.content.climate.block.IcicleBlock;
import com.teammoeg.frostedheart.content.climate.data.PlantTempData;
import com.teammoeg.frostedheart.content.climate.data.StateTransitionData;
import com.teammoeg.frostedheart.content.climate.snowyleaves.SnowyLeaves;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * Cached answers to which random tick rules a block state can trigger, and which of them occur in a chunk section.
 * Every cached value carries the epoch it was computed in, so {@link #invalidate()} makes all of them stale at once.
 */
public final class ClimateTickFlags {
    public static final int TRANSITION = 1;
    public static final int SNOWABLE_LEAF = 1 << 1;
    public static final int ICICLE_ROOT = 1 << 2;
    public static final int PLANT = 1 << 3;
    public static final int RANDOM_BLOCK = 1 << 4;
    public static final int RANDOM_FLUID = 1 << 5;
    /** Rules that make the climate pass visit a section without vanilla random ticks. */
    public static final int SECTION_ELIGIBLE = TRANSITION | SNOWABLE_LEAF | ICICLE_ROOT;

    private static final int EPOCH_STEP = 1 << 6;
    private static final int FLAG_MASK = EPOCH_STEP - 1;
    private static final AtomicInteger EPOCH = new AtomicInteger(EPOCH_STEP);

    private ClimateTickFlags() {
    }

    /** Must run after the recipe caches or block tags that the rules read have changed. */
    public static void invalidate() {
        EPOCH.updateAndGet(epoch -> epoch + EPOCH_STEP == 0 ? EPOCH_STEP : epoch + EPOCH_STEP);
    }

    public static int of(BlockState state) {
        ClimateTickCache cache = (ClimateTickCache) state;
        int epoch = EPOCH.get();
        int packedFlags = cache.frostedheart$getClimateTickFlags();
        if ((packedFlags & ~FLAG_MASK) != epoch) {
            packedFlags = epoch | compute(state);
            cache.frostedheart$setClimateTickFlags(packedFlags);
        }
        return packedFlags & FLAG_MASK;
    }

    /** Union over the palette, which keeps a state after its last block is gone. */
    public static int of(LevelChunkSection section) {
        ClimateTickSection cache = (ClimateTickSection) section;
        int epoch = EPOCH.get();
        int packedFlags = cache.frostedheart$getClimateTickFlags();
        if ((packedFlags & ~FLAG_MASK) != epoch) {
            packedFlags = epoch | compute(section);
            cache.frostedheart$setClimateTickFlags(packedFlags);
            cache.frostedheart$setClimateTickBlocks(null);
        }
        return packedFlags & FLAG_MASK;
    }

    /** Applies one placed block to the cached values of its section. The flags of a removed state stay. */
    public static void blockChanged(ClimateTickSection section, int cell, BlockState placed) {
        int packedFlags = section.frostedheart$getClimateTickFlags();
        if ((packedFlags & ~FLAG_MASK) != EPOCH.get()) {
            section.frostedheart$setClimateTickFlags(0);
            return;
        }
        int placedFlags = of(placed);
        section.frostedheart$setClimateTickFlags(packedFlags | placedFlags);
        ClimateTickBlocks blocks = section.frostedheart$getClimateTickBlocks();
        if (blocks != null) {
            blocks.set(cell, placedFlags != 0);
        }
    }

    /** Indexes the blocks with a rule, which costs about as much as a hundred picks without the index. */
    static void index(LevelChunkSection section) {
        ((ClimateTickSection) section).frostedheart$setClimateTickBlocks(new ClimateTickBlocks(section));
    }

    static boolean isIndexed(LevelChunkSection section) {
        return ((ClimateTickSection) section).frostedheart$getClimateTickBlocks() != null;
    }

    /**
     * Makes one random pick among the {@code 4096} blocks of a section and returns its cell {@code x | z << 4 | y << 8},
     * or {@code -1} when the picked block has no rule.
     * <p>
     * In an indexed section, numbers below the count of blocks with a rule stand for these blocks, and all other numbers
     * for the rest. Every block keeps the same chance, and the many picks without a rule read no block at all.
     */
    static int pick(LevelChunkSection section, RandomSource random) {
        int number = random.nextInt(LevelChunkSection.SECTION_SIZE);
        ClimateTickBlocks blocks = ((ClimateTickSection) section).frostedheart$getClimateTickBlocks();
        if (blocks != null) {
            return number < blocks.count() ? blocks.cellAt(number) : -1;
        }
        return of(section.getBlockState(number & 15, number >>> 8, number >>> 4 & 15)) != 0 ? number : -1;
    }

    private static int compute(LevelChunkSection section) {
        int[] union = {0};
        // The global palette answers true without visiting any state, so such a section counts as eligible.
        boolean unlisted = section.getStates().maybeHas(state -> {
            union[0] |= of(state);
            return false;
        });
        return unlisted ? FLAG_MASK : union[0];
    }

    private static int compute(BlockState state) {
        int flags = 0;
        StateTransitionData transition = StateTransitionData.getData(state);
        if (transition != null && transition.hasRandomTransitions()) {
            flags |= TRANSITION;
        }
        if (SnowyLeaves.isSnowableLeaf(state)) {
            flags |= SNOWABLE_LEAF;
        }
        if (IcicleBlock.canGrowRootFrom(state)) {
            flags |= ICICLE_ROOT;
        }
        if (PlantTempData.getPlantData(state.getBlock()) != null) {
            flags |= PLANT;
        }
        if (state.isRandomlyTicking()) {
            flags |= RANDOM_BLOCK;
        }
        if (state.getFluidState().isRandomlyTicking()) {
            flags |= RANDOM_FLUID;
        }
        return flags;
    }
}
