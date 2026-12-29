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

import com.google.common.base.Supplier;
import com.teammoeg.frostedheart.util.SurfaceBiome;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/** Vanilla creates a synchronized memoizing supplier for every solid block of the chunk; reuse one object instead. */
@Mixin(targets = "net.minecraft.world.level.levelgen.SurfaceRules$Context")
public abstract class SurfaceContextMixin {
    @Shadow
    @Final
    private Function<BlockPos, Holder<Biome>> biomeGetter;
    @Shadow
    @Final
    BlockPos.MutableBlockPos pos;
    @Unique
    private SurfaceBiome fh$biome;

    // ModernFix's perf.worldgen_allocation rewrites updateY and removes this call. It saves the same work, so leave it alone.
    @Redirect(method = "updateY", require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/google/common/base/Suppliers;memoize(Lcom/google/common/base/Supplier;)Lcom/google/common/base/Supplier;"))
    private Supplier<Holder<Biome>> fh$reuseSupplier(Supplier<Holder<Biome>> delegate, int stoneDepthAbove, int stoneDepthBelow,
                                                     int waterHeight, int blockX, int blockY, int blockZ) {
        if (this.fh$biome == null) {
            this.fh$biome = new SurfaceBiome(this.biomeGetter, this.pos);
        }
        return this.fh$biome.moveTo(blockX, blockY, blockZ);
    }
}
