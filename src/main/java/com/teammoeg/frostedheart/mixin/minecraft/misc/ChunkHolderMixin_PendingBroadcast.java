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

import com.teammoeg.frostedheart.util.mixin.ActiveChunkSource;
import com.teammoeg.frostedheart.util.mixin.PendingBroadcastHolder;
import java.util.BitSet;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exposes the condition under which {@link ChunkHolder#broadcastChanges} does any work, and queues holders that meet it. */
@Mixin(ChunkHolder.class)
public abstract class ChunkHolderMixin_PendingBroadcast implements PendingBroadcastHolder {
    @Shadow
    private boolean hasChangedSections;
    @Shadow
    @Final
    private BitSet blockChangedLightSectionFilter;
    @Shadow
    @Final
    private BitSet skyChangedLightSectionFilter;
    @Shadow
    @Final
    private LevelHeightAccessor levelHeightAccessor;
    @Unique
    private boolean frostedheart$queuedForBroadcast;

    @Override
    public boolean frostedheart$hasPendingBroadcast() {
        return hasChangedSections || !skyChangedLightSectionFilter.isEmpty() || !blockChangedLightSectionFilter.isEmpty();
    }

    @Override
    public void frostedheart$leaveBroadcastQueue() {
        frostedheart$queuedForBroadcast = false;
    }

    /** These two methods are the only ones that add changes to send. */
    @Inject(method = {"blockChanged", "sectionLightChanged"}, at = @At("TAIL"))
    private void frostedheart$queueForBroadcast(CallbackInfo callback) {
        if (!frostedheart$queuedForBroadcast && frostedheart$hasPendingBroadcast()
                && levelHeightAccessor instanceof ServerLevel level) {
            frostedheart$queuedForBroadcast = true;
            ((ActiveChunkSource) level.getChunkSource()).frostedheart$getActiveChunkHolders()
                    .enqueue((ChunkHolder) (Object) this);
        }
    }
}
