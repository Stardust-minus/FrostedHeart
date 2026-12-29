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

package com.teammoeg.frostedheart.content.climate;

/**
 * 服务端区块上挂载的自然温度缓存：气候覆盖层和 Brick 中心的群系格。
 * <p>
 * Natural temperature caches mixed into full chunks: climate cover and the biome cells of brick centers.
 */
public interface ClimateCoverChunk {
    ClimateCoverColumns frostedheart$getClimateCover();

    BrickBiomeCells frostedheart$getBrickBiomes();
}
