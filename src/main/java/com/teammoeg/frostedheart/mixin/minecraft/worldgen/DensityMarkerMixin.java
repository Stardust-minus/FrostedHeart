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
import org.spongepowered.asm.mixin.Mixin;

/** An inline marker shared by several parents must still yield a single cache or interpolator per {@code NoiseChunk}. */
@Mixin(DensityFunctions.Marker.class)
public abstract class DensityMarkerMixin implements DensityFunctions.MarkerOrMarked {
    @Override
    public DensityFunction mapAll(DensityFunction.Visitor visitor) {
        DensityGraphVisitor graph = visitor instanceof DensityGraphVisitor g ? g : null;
        DensityFunction copy = graph == null ? null : graph.findCopy(this);
        if (copy == null) {
            copy = visitor.apply(new DensityFunctions.Marker(this.type(), this.wrapped().mapAll(visitor)));
            if (graph != null) {
                graph.rememberCopy(this, copy);
            }
        }
        return copy;
    }
}
