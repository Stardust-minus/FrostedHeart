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

package com.teammoeg.frostedheart.content.town.citizen.sim;

import com.teammoeg.frostedheart.content.trade.FHVillagerData;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The activity check around players must select the same citizens as the set of cells it replaced. */
@GameTestHolder("frostedheart_server_tick")
@PrefixGameTestTemplate(false)
public final class CitizenActivityGameTests {
    private CitizenActivityGameTests() {
    }

    @GameTest(template = "phase0a_empty", batch = "tick_citizen_activity", timeoutTicks = 40)
    public static void activityRangeMatchesTheCellsAroundPlayers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CitizenSimScheduler scheduler = CitizenSimScheduler.get(level);
        CitizenSim sim = new CitizenSim(16);
        CitizenContainer container = new CitizenContainer() {
            @Override public CitizenSim sim() { return sim; }
            @Override public String getCitizenName(int citizenId) { return null; }
            @Override public FHVillagerData getTradeData(int citizenId) { return null; }
        };
        int citizen = sim.add(1, 0, 0, 0);
        scheduler.refreshRegistryNow(level);
        helper.assertTrue(!scheduler.isActive(container, citizen), "Without players no citizen is active");

        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        double oldX = player.getX(), oldY = player.getY(), oldZ = player.getZ();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        Random random = new Random(20261229L);
        level.players().add(player);
        try {
            for (int round = 0; round < 8; round++) {
                int playerX = (round & 1) == 0 ? origin.getX() + round : -origin.getX() - round;
                int playerZ = (round & 2) == 0 ? round * 7 : -round * 7 - 1;
                player.setPos(playerX + 0.5, origin.getY(), playerZ + 0.5);
                scheduler.refreshRegistryNow(level);
                LongOpenHashSet cells = new LongOpenHashSet();
                int radius = CitizenSimScheduler.ACTIVE_RADIUS + 2;
                for (int dx = -radius; dx <= radius; dx += 2) {
                    for (int dz = -radius; dz <= radius; dz += 2) {
                        cells.add(SpatialGrid.cellKey(playerX + dx, playerZ + dz));
                    }
                }
                for (int sample = 0; sample < 4000; sample++) {
                    // Half of the samples lie within a few blocks of the edge.
                    int edge = (random.nextBoolean() ? 1 : -1) * (radius - 4 + random.nextInt(9));
                    int dx = sample % 2 == 0 ? edge : random.nextInt(2 * radius + 40) - radius - 20;
                    int dz = sample % 4 == 0 ? edge : random.nextInt(2 * radius + 40) - radius - 20;
                    sim.px[citizen] = (playerX + dx) * CitizenState.FIXED_SCALE + random.nextInt(CitizenState.FIXED_SCALE);
                    sim.pz[citizen] = (playerZ + dz) * CitizenState.FIXED_SCALE + random.nextInt(CitizenState.FIXED_SCALE);
                    boolean expected = cells.contains(SpatialGrid.cellKey(playerX + dx, playerZ + dz));
                    helper.assertTrue(scheduler.isActive(container, citizen) == expected, "Offset " + dx + ", " + dz
                            + " from player " + playerX + ", " + playerZ + " must be " + (expected ? "active" : "inactive"));
                }
            }
        } finally {
            level.players().remove(player);
            player.setPos(oldX, oldY, oldZ);
            scheduler.refreshRegistryNow(level);
        }
        helper.succeed();
    }
}
