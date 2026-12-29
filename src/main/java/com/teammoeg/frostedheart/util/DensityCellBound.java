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

import com.teammoeg.frostedheart.content.world.features.deposit.DepositDensity;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;

/**
 * Lower and upper bound of a density function over one interpolation cell.
 *
 * <p>Interpolated parts are bounded by the eight corner values that were already computed, per-column
 * caches are constant inside a cell, and every other function falls back to its declared range. A
 * bound is only used to decide the sign of the density for a whole cell; {@link #EPSILON} covers
 * rounding inside the interpolation.</p>
 */
public abstract class DensityCellBound {
    /** Bounds are valid for cells that lie inside one biome cell. */
    public static final int MAX_CELL_WIDTH = 4;
    private static final double EPSILON = 1.0E-6D;

    /** Density added around structures; zero outside the reach of their pieces. */
    public interface StructureDensity {
        boolean fh$reaches(int minX, int minY, int minZ, int maxX, int maxY, int maxZ);
    }

    /** Corner range of one interpolator for the selected cell. */
    public interface Corners {
        double fh$cornerMin();

        double fh$cornerMax();
    }

    protected double min = Double.NEGATIVE_INFINITY, max = Double.POSITIVE_INFINITY;

    /** Recomputes the bound for the cell {@code cell} is positioned on; {@code topY} is its highest block. */
    public abstract void update(ColumnContext cell, int bottomY, int topY);

    public final boolean isPositive() {
        return min > EPSILON;
    }

    public final boolean isNegative() {
        return max < -EPSILON;
    }

    /** Whether the absolute value stays below {@code limit}. */
    public final boolean isWithin(double limit) {
        return min > -limit + EPSILON && max < limit - EPSILON;
    }

    public static DensityCellBound of(DensityFunction function) {
        if (function instanceof Corners corners) {
            return new Interpolated(corners);
        }
        if (function instanceof StructureDensity structures) {
            return new Structures(structures);
        }
        if (function instanceof NoiseChunk.FlatCache || function instanceof DensityFunctions.YClampedGradient) {
            return new Sampled(function);
        }
        if (function instanceof DensityFunctions.MarkerOrMarked cache) {
            return of(cache.wrapped());
        }
        if (function instanceof DensityFunctions.TwoArgumentSimpleFunction pair) {
            return new Pair(pair.type(), of(pair.argument1()), of(pair.argument2()));
        }
        if (function instanceof DensityFunctions.Mapped mapped) {
            return new Mapped(mapped, of(mapped.input()));
        }
        if (function instanceof DepositDensity deposit) {
            return new Deposit(deposit, of(deposit.input()));
        }
        if (function instanceof DensityFunctions.RangeChoice choice) {
            return new Choice(choice, of(choice.input()), of(choice.whenInRange()), of(choice.whenOutOfRange()));
        }
        return new Declared(function);
    }

    private static final class Declared extends DensityCellBound {
        private Declared(DensityFunction function) {
            this.min = function.minValue();
            this.max = function.maxValue();
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
        }
    }

    private static final class Structures extends DensityCellBound {
        private final StructureDensity structures;

        private Structures(StructureDensity structures) {
            this.structures = structures;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            int x = cell.blockX(), z = cell.blockZ();
            boolean reached = structures.fh$reaches(x, bottomY, z, x + MAX_CELL_WIDTH - 1, topY, z + MAX_CELL_WIDTH - 1);
            min = reached ? Double.NEGATIVE_INFINITY : 0.0D;
            max = reached ? Double.POSITIVE_INFINITY : 0.0D;
        }
    }

    private static final class Interpolated extends DensityCellBound {
        private final Corners corners;

        private Interpolated(Corners corners) {
            this.corners = corners;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            min = corners.fh$cornerMin();
            max = corners.fh$cornerMax();
        }
    }

    /** Functions that are monotone in Y and constant over the columns of a cell. */
    private static final class Sampled extends DensityCellBound {
        private final DensityFunction function;

        private Sampled(DensityFunction function) {
            this.function = function;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            double top = function.compute(cell.atY(topY));
            double bottom = function.compute(cell.atY(bottomY));
            min = Math.min(bottom, top);
            max = Math.max(bottom, top);
        }
    }

    private static final class Pair extends DensityCellBound {
        private final DensityFunctions.TwoArgumentSimpleFunction.Type type;
        private final DensityCellBound a, b;

        private Pair(DensityFunctions.TwoArgumentSimpleFunction.Type type, DensityCellBound a, DensityCellBound b) {
            this.type = type;
            this.a = a;
            this.b = b;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            a.update(cell, bottomY, topY);
            b.update(cell, bottomY, topY);
            switch (type) {
                case ADD -> set(a.min + b.min, a.max + b.max);
                case MIN -> set(Math.min(a.min, b.min), Math.min(a.max, b.max));
                case MAX -> set(Math.max(a.min, b.min), Math.max(a.max, b.max));
                case MUL -> {
                    double p = a.min * b.min, q = a.min * b.max, r = a.max * b.min, s = a.max * b.max;
                    set(Math.min(Math.min(p, q), Math.min(r, s)), Math.max(Math.max(p, q), Math.max(r, s)));
                }
            }
        }

        /** Infinity times zero is undefined here, so it bounds nothing. */
        private void set(double min, double max) {
            boolean undefined = Double.isNaN(min) || Double.isNaN(max);
            this.min = undefined ? Double.NEGATIVE_INFINITY : min;
            this.max = undefined ? Double.POSITIVE_INFINITY : max;
        }
    }

    private static final class Mapped extends DensityCellBound {
        private final DensityFunctions.Mapped mapping;
        private final DensityCellBound input;

        private Mapped(DensityFunctions.Mapped mapping, DensityCellBound input) {
            this.mapping = mapping;
            this.input = input;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            input.update(cell, bottomY, topY);
            double low = mapping.transform(input.min), high = mapping.transform(input.max);
            boolean folds = mapping.type() == DensityFunctions.Mapped.Type.ABS || mapping.type() == DensityFunctions.Mapped.Type.SQUARE;
            min = folds && input.min < 0.0D && input.max > 0.0D ? 0.0D : Math.min(low, high);
            max = Math.max(low, high);
        }
    }

    private static final class Deposit extends DensityCellBound {
        private final DepositDensity deposit;
        private final DensityCellBound input;

        private Deposit(DepositDensity deposit, DensityCellBound input) {
            this.deposit = deposit;
            this.input = input;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            int x = cell.blockX(), z = cell.blockZ();
            boolean original = deposit.passesThrough(x, bottomY, z, x + MAX_CELL_WIDTH - 1, topY, z + MAX_CELL_WIDTH - 1);
            if (original) {
                input.update(cell, bottomY, topY);
            }
            min = original ? input.min : Double.NEGATIVE_INFINITY;
            max = original ? input.max : Double.POSITIVE_INFINITY;
        }
    }

    private static final class Choice extends DensityCellBound {
        private final DensityFunctions.RangeChoice choice;
        private final DensityCellBound input, inside, outside;

        private Choice(DensityFunctions.RangeChoice choice, DensityCellBound input, DensityCellBound inside, DensityCellBound outside) {
            this.choice = choice;
            this.input = input;
            this.inside = inside;
            this.outside = outside;
        }

        @Override
        public void update(ColumnContext cell, int bottomY, int topY) {
            input.update(cell, bottomY, topY);
            boolean neverInside = input.max < choice.minInclusive() - EPSILON || input.min >= choice.maxExclusive() + EPSILON;
            boolean alwaysInside = input.min >= choice.minInclusive() + EPSILON && input.max < choice.maxExclusive() - EPSILON;
            min = Double.POSITIVE_INFINITY;
            max = Double.NEGATIVE_INFINITY;
            if (!neverInside) {
                join(inside, cell, bottomY, topY);
            }
            if (!alwaysInside) {
                join(outside, cell, bottomY, topY);
            }
        }

        private void join(DensityCellBound branch, ColumnContext cell, int bottomY, int topY) {
            branch.update(cell, bottomY, topY);
            min = Math.min(min, branch.min);
            max = Math.max(max, branch.max);
        }
    }
}
