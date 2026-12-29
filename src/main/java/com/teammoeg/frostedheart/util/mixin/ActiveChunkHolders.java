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

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;

/**
 * The chunk holders that one chunk tick has to visit: those near a player, those with a ticket that forces ticks, and
 * those with changes to send. They are looked up by position, so the other loaded chunks are not read at all.
 * Used on the server thread only.
 */
public final class ActiveChunkHolders {
    private final List<ChunkHolder> active = new ArrayList<>();
    private final List<ChunkHolder> pending = new ArrayList<>();

    /** Queues a holder with changes to send. The holder makes sure that it is queued only once. */
    public void enqueue(ChunkHolder holder) {
        pending.add(holder);
    }

    /** The returned list is reused by the next call. */
    public List<ChunkHolder> collect(DistanceManager distances, ChunkMap chunks) {
        active.clear();
        // Applies outstanding player movement to the map that is read below.
        distances.getNaturalSpawnChunkCount();
        Long2ByteMap nearPlayers = distances.naturalSpawnChunkCounter.chunks;
        for (LongIterator positions = nearPlayers.keySet().iterator(); positions.hasNext(); ) {
            add(chunks.getVisibleChunkIfPresent(positions.nextLong()));
        }
        for (LongIterator positions = distances.forcedTickets.keySet().iterator(); positions.hasNext(); ) {
            long position = positions.nextLong();
            if (!nearPlayers.containsKey(position) && distances.shouldForceTicks(position)) {
                add(chunks.getVisibleChunkIfPresent(position));
            }
        }
        if (!pending.isEmpty()) {
            addPending(distances, chunks, nearPlayers);
        }
        return active;
    }

    private void add(ChunkHolder holder) {
        if (holder != null) {
            active.add(holder);
        }
    }

    private void addPending(DistanceManager distances, ChunkMap chunks, Long2ByteMap nearPlayers) {
        int kept = 0;
        for (int index = 0; index < pending.size(); index++) {
            ChunkHolder holder = pending.get(index);
            PendingBroadcastHolder broadcast = (PendingBroadcastHolder) holder;
            long position = holder.getPos().toLong();
            boolean waiting = broadcast.frostedheart$hasPendingBroadcast()
                    && chunks.getVisibleChunkIfPresent(position) == holder;
            if (waiting && holder.getTickingChunk() == null) {
                // The changes are sent once the chunk ticks again.
                pending.set(kept++, holder);
                continue;
            }
            broadcast.frostedheart$leaveBroadcastQueue();
            if (waiting && !nearPlayers.containsKey(position) && !distances.shouldForceTicks(position)) {
                active.add(holder);
            }
        }
        pending.subList(kept, pending.size()).clear();
    }
}
