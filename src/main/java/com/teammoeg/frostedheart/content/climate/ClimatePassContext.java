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

import com.teammoeg.frostedheart.content.climate.gamedata.climate.WorldClimate;
import com.teammoeg.frostedheart.infrastructure.config.FHConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

/** Weather and configuration shared by all chunks of one level tick. Each level owns its own instance. */
public final class ClimatePassContext {
    /** At this rate, indexing the sections around a newly joined player takes about ten seconds. */
    private static final int SECTIONS_INDEXED_PER_TICK = 8;

    /** Chooses the blocks of the random picks. Independent of the position generator of the level. */
    final RandomSource random = RandomSource.createNewThreadLocalInstance();
    private long refreshedAt = Long.MIN_VALUE;
    int sectionIndexesLeft;
    WorldClimate climate;
    int surfaceIntervalTicks;
    boolean accumulatesWeatherSnow;
    int weatherSnowDifficulty;

    /** Reads the level again only when its game time has moved since the last call. */
    public void refreshOncePerTick(ServerLevel level) {
        if (refreshedAt != level.getGameTime()) {
            refresh(level);
        }
    }

    void refresh(ServerLevel level) {
        refreshedAt = level.getGameTime();
        sectionIndexesLeft = SECTIONS_INDEXED_PER_TICK;
        climate = WorldClimate.get(level);
        surfaceIntervalTicks = FHConfig.SERVER.CLIMATE.tempBlockstateUpdateIntervalTicks.get();
        accumulatesWeatherSnow = FHConfig.SERVER.WORLDGEN.enableSnowAccumulationDuringWeather.get() && level.isRaining();
        weatherSnowDifficulty = FHConfig.SERVER.WORLDGEN.snowAccumulationDifficulty.get();
    }
}
