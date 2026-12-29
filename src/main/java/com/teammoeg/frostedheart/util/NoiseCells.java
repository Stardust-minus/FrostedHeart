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

/** What {@code NoiseChunk} knows about the interpolation cell selected last. */
public interface NoiseCells {
    /** The cell has to be evaluated block by block. */
    byte MIXED = 0;
    /** Every block of the cell is the default block. */
    byte SOLID = 1;
    /** Every block of the cell is air. */
    byte AIR = 2;

    byte fh$selectedCell();

    /** Whether the preliminary surface of the column is below {@code y}. Samples only the part of the column above it. */
    boolean fh$isSurfaceBelow(int x, int z, int y);
}
