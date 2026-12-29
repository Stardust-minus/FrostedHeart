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

import com.teammoeg.frostedheart.util.DensityGraphVisitor;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseRouter;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Copies the noise router with {@link DensityGraphVisitor}. Every chunk and every
 * {@code getBaseHeight} query of a structure creates a {@code NoiseChunk}, so this runs often.
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin_RouterGraph {
    @Shadow
    @Final
    private DensityFunctions.BeardifierOrMarker beardifier;

    @Shadow
    private DensityFunction wrapNew(DensityFunction function) {
        throw new AssertionError();
    }

    @Unique
    private DensityGraphVisitor fh$graph;

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
    private NoiseRouter fh$copyRouter(NoiseRouter router, DensityFunction.Visitor visitor) {
        this.fh$graph = new DensityGraphVisitor(this::wrapNew);
        return router.mapAll(this.fh$graph);
    }

    /** The router is already copied here, so put this chunk's beardifier in place instead of copying it all again. */
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunctions;add(Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction fh$addBeardifier(DensityFunction finalDensity, DensityFunction beardifierMarker) {
        return DensityFunctions.add(finalDensity, this.beardifier);
    }

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction fh$wrapCellCache(DensityFunction cellCache, DensityFunction.Visitor visitor) {
        return this.wrapNew(cellCache);
    }

    @Redirect(method = "cachedClimateSampler", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction fh$reuseClimateCopies(DensityFunction function, DensityFunction.Visitor visitor) {
        return this.fh$graph.copyShared(function);
    }
}
