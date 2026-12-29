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

package com.teammoeg.frostedheart.mixin.client.ftbchunks;

import com.teammoeg.frostedheart.util.client.IntArrayImage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.awt.image.BufferedImage;

/**
 * FTB Chunks saves the map once a minute. For every changed region it copies 512 by 512 pixels into five images on the
 * render thread, one setRGB at a time, which stalls the game for tens of milliseconds per region. The images hold the
 * same pixels with this, and are still compressed and written on FTB Chunks' own thread.
 */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbchunks.client.map.MapRegionData", remap = false)
public abstract class MapRegionDataMixin_FastImages {
    @Redirect(method = "write", at = @At(value = "NEW", target = "(III)Ljava/awt/image/BufferedImage;"), require = 0)
    private BufferedImage frostedheart$createImage(int width, int height, int type) {
        return IntArrayImage.create(width, height, type);
    }
}
