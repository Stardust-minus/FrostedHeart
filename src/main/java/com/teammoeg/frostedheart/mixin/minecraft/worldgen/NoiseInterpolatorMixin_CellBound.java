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

import com.teammoeg.frostedheart.util.DensityCellBound;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(NoiseChunk.NoiseInterpolator.class)
public abstract class NoiseInterpolatorMixin_CellBound implements DensityCellBound.Corners {
    @Shadow
    private double noise000;
    @Shadow
    private double noise001;
    @Shadow
    private double noise100;
    @Shadow
    private double noise101;
    @Shadow
    private double noise010;
    @Shadow
    private double noise011;
    @Shadow
    private double noise110;
    @Shadow
    private double noise111;

    @Override
    public double fh$cornerMin() {
        return Math.min(Math.min(Math.min(noise000, noise001), Math.min(noise010, noise011)),
                Math.min(Math.min(noise100, noise101), Math.min(noise110, noise111)));
    }

    @Override
    public double fh$cornerMax() {
        return Math.max(Math.max(Math.max(noise000, noise001), Math.max(noise010, noise011)),
                Math.max(Math.max(noise100, noise101), Math.max(noise110, noise111)));
    }
}
