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


package com.teammoeg.frostedheart.util;

import com.google.common.base.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import java.util.function.Function;

/** Reusable lazy biome of the block a surface rule context is looking at. Not thread safe, like the context itself. */
public final class SurfaceBiome implements Supplier<Holder<Biome>> {
    private final Function<BlockPos, Holder<Biome>> getter;
    private final BlockPos.MutableBlockPos cursor;
    private int x, y, z;
    private Holder<Biome> value;

    public SurfaceBiome(Function<BlockPos, Holder<Biome>> getter, BlockPos.MutableBlockPos cursor) {
        this.getter = getter;
        this.cursor = cursor;
    }

    public SurfaceBiome moveTo(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.value = null;
        return this;
    }

    @Override
    public Holder<Biome> get() {
        if (value == null) {
            value = getter.apply(cursor.set(x, y, z));
        }
        return value;
    }
}
