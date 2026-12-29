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

import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every block access of a chunk checks the height range; read it once instead of asking the dimension type each time. */
@Mixin(ChunkAccess.class)
public abstract class ChunkAccessMixin_HeightRange {
    @Unique
    private int fh$minBuildHeight, fh$height;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fh$readHeightRange(ChunkPos pos, UpgradeData upgradeData, LevelHeightAccessor level, Registry<Biome> biomes,
                                    long inhabitedTime, LevelChunkSection[] sections, BlendingData blendingData, CallbackInfo ci) {
        this.fh$minBuildHeight = level.getMinBuildHeight();
        this.fh$height = level.getHeight();
    }

    @Redirect(method = "getMinBuildHeight", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelHeightAccessor;getMinBuildHeight()I"))
    private int fh$minBuildHeight(LevelHeightAccessor level) {
        return this.fh$minBuildHeight;
    }

    @Redirect(method = "getHeight()I", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelHeightAccessor;getHeight()I"))
    private int fh$height(LevelHeightAccessor level) {
        return this.fh$height;
    }
}
