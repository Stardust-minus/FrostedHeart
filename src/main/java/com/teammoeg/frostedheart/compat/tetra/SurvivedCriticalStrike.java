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

package com.teammoeg.frostedheart.compat.tetra;

import com.teammoeg.frostedheart.FHMain;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * Keeps one click from breaking a block that has just survived Tetra's critical strike.
 *
 * <p>Tetra strikes while the click is being announced, before the server acts on it. If the click also completes the
 * mining, the server breaks the block a second time in the same tick. HT's TreeChop refuses a second chop in one tick
 * ({@code preventChopRecursion}), so the chopped log would drop as an ordinary block and leave the tree floating.
 * Strike and break happen within one call on the server thread, so remembering the last strike is enough.</p>
 */
@Mod.EventBusSubscriber(modid = FHMain.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SurvivedCriticalStrike {
    private static UUID player;
    private static BlockPos pos;
    private static long gameTime;

    private SurvivedCriticalStrike() {
    }

    /** Records that the block at {@code struck} is still standing after a strike by {@code striker}. */
    public static void remember(Player striker, BlockPos struck) {
        player = striker.getUUID();
        pos = struck.immutable();
        gameTime = striker.level().getGameTime();
    }

    /** Runs first, so that a break which the strike already stood for has no side effects in other listeners. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getPos().equals(pos) && event.getPlayer().getUUID().equals(player)
                && event.getPlayer().level().getGameTime() == gameTime) event.setCanceled(true);
    }
}
