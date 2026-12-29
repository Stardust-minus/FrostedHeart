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

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Predicate;

/** Neighbouring blocks nearly always share a biome, so remember the last answer instead of hashing its key again. */
@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$BiomeConditionSource$1BiomeCondition")
public abstract class SurfaceBiomeConditionMixin {
    @Unique
    private Holder<Biome> fh$lastBiome;
    @Unique
    private boolean fh$lastResult;

    @Redirect(method = "compute", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/Holder;is(Ljava/util/function/Predicate;)Z"))
    private boolean fh$rememberLast(Holder<Biome> biome, Predicate<ResourceKey<Biome>> test) {
        if (biome != this.fh$lastBiome) {
            this.fh$lastBiome = biome;
            this.fh$lastResult = biome.is(test);
        }
        return this.fh$lastResult;
    }
}
