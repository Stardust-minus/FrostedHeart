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


package com.teammoeg.frostedheart.mixin.minecraft.worldgen;

import com.teammoeg.frostedheart.util.SurfaceBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The block column {@code SurfaceSystem.buildSurface} walks through. */
@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceSystem$1")
public abstract class SurfaceColumnMixin {
    @Unique
    private SurfaceBlocks fh$blocks;

    @Redirect(method = "getBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState fh$readSection(ChunkAccess chunk, BlockPos pos) {
        return this.fh$blocks(chunk).get(pos);
    }

    @Redirect(method = "setBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState fh$writeSection(ChunkAccess chunk, BlockPos pos, BlockState state, boolean moving) {
        this.fh$blocks(chunk).set(pos, state);
        return state;
    }

    @Unique
    private SurfaceBlocks fh$blocks(ChunkAccess chunk) {
        if (this.fh$blocks == null) {
            this.fh$blocks = new SurfaceBlocks(chunk);
        }
        return this.fh$blocks;
    }
}
