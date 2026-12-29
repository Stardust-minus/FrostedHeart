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

package com.teammoeg.frostedheart.util.mixin;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import net.minecraft.server.level.ChunkHolder;

/**
 * Reusable iterator over one slice of the loaded chunks. Consecutive sweeps cover every chunk once per cycle.
 * The chunks are split into slices once per cycle, so a chunk loaded during a cycle is first visited in the next one.
 */
public final class ChunkSaveSweep implements ObjectIterator<ChunkHolder> {
    public static final int SWEEPS_PER_CYCLE = 20;

    private final List<List<ChunkHolder>> slices = new ArrayList<>(SWEEPS_PER_CYCLE);
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> loaded;
    /** {@link net.minecraft.server.level.ChunkMap} publishes a new map for every change and never edits a published one. */
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> loadedAtSplit;
    private ChunkHolder next;
    private int slice = SWEEPS_PER_CYCLE - 1;
    private int position;

    public ChunkSaveSweep() {
        for (int index = 0; index < SWEEPS_PER_CYCLE; index++) {
            slices.add(new ArrayList<>());
        }
    }

    public ChunkSaveSweep begin(Long2ObjectLinkedOpenHashMap<ChunkHolder> chunks) {
        loaded = chunks;
        // Unloaded holders must not stay reachable from a finished slice.
        slices.get(slice).clear();
        if (++slice == SWEEPS_PER_CYCLE) {
            slice = 0;
            split(chunks);
        }
        position = 0;
        advance();
        return this;
    }

    private void split(Long2ObjectLinkedOpenHashMap<ChunkHolder> chunks) {
        loadedAtSplit = chunks;
        ObjectIterator<Long2ObjectMap.Entry<ChunkHolder>> entries = chunks.long2ObjectEntrySet().fastIterator();
        while (entries.hasNext()) {
            Long2ObjectMap.Entry<ChunkHolder> entry = entries.next();
            slices.get(Math.floorMod(HashCommon.mix(entry.getLongKey()), SWEEPS_PER_CYCLE)).add(entry.getValue());
        }
    }

    private void advance() {
        List<ChunkHolder> holders = slices.get(slice);
        next = null;
        while (next == null && position < holders.size()) {
            ChunkHolder holder = holders.get(position++);
            // The chunk can have been unloaded since the cycle started.
            if (loaded == loadedAtSplit || loaded.get(holder.getPos().toLong()) == holder) {
                next = holder;
            }
        }
    }

    @Override
    public boolean hasNext() {
        return next != null;
    }

    @Override
    public ChunkHolder next() {
        if (next == null) {
            throw new NoSuchElementException();
        }
        ChunkHolder result = next;
        advance();
        return result;
    }
}
