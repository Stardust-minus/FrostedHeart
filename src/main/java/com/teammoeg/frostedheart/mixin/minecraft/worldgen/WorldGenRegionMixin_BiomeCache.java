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

import com.teammoeg.frostedheart.util.ChunkBiomeManager;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Decoration asks for the biome of the same chunk thousands of times: biome filters, ice caves and the top layer. */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin_BiomeCache {
    @Shadow
    @Final
    private ChunkAccess center;
    @Shadow
    @Final
    private BiomeManager biomeManager;
    @Shadow
    @Final
    private ChunkStatus generatingStatus;

    @Unique
    private BiomeManager fh$decorationBiomes;

    @Inject(method = "getBiomeManager", at = @At("HEAD"), cancellable = true)
    private void fh$cacheDecorationBiomes(CallbackInfoReturnable<BiomeManager> cir) {
        if (this.generatingStatus == ChunkStatus.FEATURES) {
            if (this.fh$decorationBiomes == null) {
                this.fh$decorationBiomes = new ChunkBiomeManager(this.biomeManager, this.center.getPos(), this.center);
            }
            cir.setReturnValue(this.fh$decorationBiomes);
        }
    }
}
