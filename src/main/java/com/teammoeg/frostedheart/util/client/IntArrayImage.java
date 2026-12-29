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

package com.teammoeg.frostedheart.util.client;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/**
 * An RGB or ARGB image whose {@link #setRGB(int, int, int)} writes the pixel array directly. BufferedImage converts each
 * pixel through its color model instead, which allocates an array per call.
 */
public final class IntArrayImage extends BufferedImage {
    private final int[] pixels;
    private final int width;
    private final int storedBits;

    /**
     * @param type {@link BufferedImage#TYPE_INT_RGB}, which stores no alpha, or {@link BufferedImage#TYPE_INT_ARGB}
     */
    private IntArrayImage(int width, int height, int type) {
        super(width, height, type);
        this.width = width;
        this.pixels = ((DataBufferInt) getRaster().getDataBuffer()).getData();
        this.storedBits = type == TYPE_INT_RGB ? 0xFFFFFF : -1;
    }

    /** An image of this class where it can stand in for a plain one, else a plain one. */
    public static BufferedImage create(int width, int height, int type) {
        return type == TYPE_INT_RGB || type == TYPE_INT_ARGB ? new IntArrayImage(width, height, type)
                : new BufferedImage(width, height, type);
    }

    @Override
    public void setRGB(int x, int y, int rgb) {
        pixels[y * width + x] = rgb & storedBits;
    }
}
