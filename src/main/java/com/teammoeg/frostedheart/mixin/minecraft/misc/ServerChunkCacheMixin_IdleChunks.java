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

package com.teammoeg.frostedheart.mixin.minecraft.misc;

import com.teammoeg.frostedheart.util.mixin.ActiveChunkHolders;
import com.teammoeg.frostedheart.util.mixin.ActiveChunkSource;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Leaves loaded chunks that have nothing to do out of the chunk tick.
 * A chunk far from all players is only ticked when a ticket forces it, and otherwise only sends pending changes.
 */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin_IdleChunks implements ActiveChunkSource {
    @Shadow
    @Final
    private DistanceManager distanceManager;
    @Unique
    private final ActiveChunkHolders frostedheart$activeChunkHolders = new ActiveChunkHolders();

    @Override
    public ActiveChunkHolders frostedheart$getActiveChunkHolders() {
        return frostedheart$activeChunkHolders;
    }

    @Redirect(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;getChunks()Ljava/lang/Iterable;"))
    private Iterable<ChunkHolder> frostedheart$visitActiveChunks(ChunkMap chunks) {
        return frostedheart$activeChunkHolders.collect(distanceManager, chunks);
    }
}
