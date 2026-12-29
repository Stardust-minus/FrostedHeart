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

import com.teammoeg.frostedheart.FHMain;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * Knows which loaded client chunks hold a biome with ambient particles, such as the warped forest. Vanilla looks up the
 * blurred biome of some thousand blocks around the player every tick only to find such a biome, and no overworld biome
 * has these particles, so ClientLevelMixin_AmbientParticles skips the lookups while no loaded chunk has one.
 * Client thread only.
 */
@Mod.EventBusSubscriber(modid = FHMain.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class AmbientParticleChunks {
    private static final LongOpenHashSet CHUNKS = new LongOpenHashSet();
    /** The level CHUNKS describes; the biomes of any other level are unknown. */
    @Nullable
    private static ClientLevel level;

    private AmbientParticleChunks() {
    }

    /** Whether a biome with ambient particles may be loaded in this level. */
    public static boolean mayExist(ClientLevel queried) {
        return queried != level || !CHUNKS.isEmpty();
    }

    /** Reads the biomes of a chunk that was loaded or whose biomes were replaced. */
    public static void read(ClientLevel chunkLevel, LevelChunk chunk) {
        if (chunkLevel != level) {
            level = chunkLevel;
            CHUNKS.clear();
        }
        long position = chunk.getPos().toLong();
        for (LevelChunkSection section : chunk.getSections()) {
            if (section.getBiomes().maybeHas(biome -> biome.value().getAmbientParticle().isPresent())) {
                CHUNKS.add(position);
                return;
            }
        }
        CHUNKS.remove(position);
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel chunkLevel && event.getChunk() instanceof LevelChunk chunk) {
            read(chunkLevel, chunk);
        }
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() == level) {
            CHUNKS.remove(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            level = null;
            CHUNKS.clear();
        }
    }
}
