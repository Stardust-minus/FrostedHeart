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

package com.teammoeg.frostedheart.mixin.minecraft.climate;

import com.teammoeg.frostedheart.content.climate.ClimateTickBlocks;
import com.teammoeg.frostedheart.content.climate.ClimateTickFlags;
import com.teammoeg.frostedheart.content.climate.ClimateTickSection;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the cached climate tick flags and block index of a section in step with its blocks. */
@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin_ClimateTick implements ClimateTickSection {
    @Unique
    private int frostedheart$climateTickFlags;
    @Unique
    private ClimateTickBlocks frostedheart$climateTickBlocks;

    @Override
    public int frostedheart$getClimateTickFlags() {
        return frostedheart$climateTickFlags;
    }

    @Override
    public void frostedheart$setClimateTickFlags(int packedFlags) {
        frostedheart$climateTickFlags = packedFlags;
    }

    @Override
    public ClimateTickBlocks frostedheart$getClimateTickBlocks() {
        return frostedheart$climateTickBlocks;
    }

    @Override
    public void frostedheart$setClimateTickBlocks(ClimateTickBlocks blocks) {
        frostedheart$climateTickBlocks = blocks;
    }

    @Inject(
            method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN")
    )
    private void frostedheart$followClimateTickBlocks(
            int x, int y, int z, BlockState newState, boolean useLocks,
            CallbackInfoReturnable<BlockState> callback) {
        // World generation fills sections on worker threads before anything is cached.
        if (frostedheart$climateTickFlags != 0) {
            ClimateTickFlags.blockChanged(this, x | z << 4 | y << 8, newState);
        }
    }

    @Inject(method = "recalcBlockCounts", at = @At("HEAD"))
    private void frostedheart$forgetClimateTickFlags(CallbackInfo callback) {
        frostedheart$climateTickFlags = 0;
    }
}
