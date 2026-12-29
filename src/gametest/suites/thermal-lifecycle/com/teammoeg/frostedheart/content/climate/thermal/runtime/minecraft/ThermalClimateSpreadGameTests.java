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

package com.teammoeg.frostedheart.content.climate.thermal.runtime.minecraft;

import com.teammoeg.frostedheart.content.climate.thermal.mesh.BlockBrickLayout;
import com.teammoeg.frostedheart.content.climate.thermal.solver.TiledThermalField;
import com.teammoeg.frostedheart.gametest.thermal.NaturalClimatePin;
import com.teammoeg.frostedheart.gametest.thermal.ThermalBehaviorSupport;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Ground that departs from natural, as it does after every change of the climate, spreads only near a heat source. */
@GameTestHolder("frostedheart_thermal_behavior")
@PrefixGameTestTemplate(false)
public final class ThermalClimateSpreadGameTests {
    private static final String TEMPLATE = "phase0a_empty";
    private static final float NATURAL_C = -20.0F;
    private static final double WARM_C = -2.0D;
    /** The center brick of the stone block, at local {@code (4..7, 0..3, 4..7)}. */
    private static final int WARM_BRICK = 1 | 1 << 2;

    private static Runnable cleanup = () -> { };

    private ThermalClimateSpreadGameTests() {
    }

    @AfterBatch(batch = "climate_spread_far")
    public static void cleanUpFar(ServerLevel level) {
        cleanup.run();
    }

    @AfterBatch(batch = "climate_spread_near")
    public static void cleanUpNear(ServerLevel level) {
        cleanup.run();
    }

    @GameTest(template = TEMPLATE, batch = "climate_spread_far", timeoutTicks = 400)
    public static void warmGroundDoesNotSpreadResidencyAwayFromHeat(GameTestHelper helper) {
        // Three sections away, so that the fire only keeps the runtime alive.
        warmGround(helper, 48, bricks -> helper.assertTrue(bricks == 1,
                "Stone without a heat source nearby must stay the only resident brick, got " + bricks));
    }

    @GameTest(template = TEMPLATE, batch = "climate_spread_near", timeoutTicks = 400)
    public static void frontierGrowsNearHeatAndKeepsItsBricks(GameTestHelper helper) {
        warmGround(helper, 32, bricks -> helper.assertTrue(bricks > 1,
                "The frontier must still grow two sections away from a fire, got " + bricks));
    }

    /**
     * Warms one brick inside a stone block and reports how many bricks of the section are resident afterwards.
     * Bricks that joined must then stay, because the warm brick would request them again at the next cut.
     */
    private static void warmGround(GameTestHelper helper, int fireDistance, IntConsumer check) {
        ServerLevel level = helper.getLevel();
        MinecraftThermalInput.closeActiveLevel(level);
        BlockPos base = helper.absolutePos(BlockPos.ZERO);
        BlockPos origin = new BlockPos(base.getX() & ~15, 224, base.getZ() & ~15);
        int randomTickSpeed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
        NaturalClimatePin.pin(level, origin, NATURAL_C);
        BlockState stone = Blocks.STONE.defaultBlockState();
        ThermalBehaviorSupport.fill(level, origin, 12, 4, 12, stone);
        BlockPos fire = origin.west(fireDistance);
        ThermalBehaviorSupport.placeLitCampfire(level, fire);
        cleanup = () -> {
            NaturalClimatePin.release(level);
            level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(randomTickSpeed, level.getServer());
            level.setBlockAndUpdate(fire, Blocks.AIR.defaultBlockState());
            ThermalBehaviorSupport.fill(level, origin, 12, 4, 12, Blocks.AIR.defaultBlockState());
            MinecraftThermalInput.closeActiveLevel(level);
        };
        long section = SectionPos.asLong(origin);
        long[] joined = new long[1];
        helper.startSequence().thenIdle(25).thenWaitUntil(() -> {
            MinecraftThermalInput input = MinecraftThermalInput.active(level);
            helper.assertTrue(input != null && input.workerIdleForTest(), "The fire must start the runtime");
            input.residencyForTest().ensureBricksResident(section, 1L << WARM_BRICK, level.getGameTime(), true);
            TiledThermalField field = input.fieldForTest();
            helper.assertTrue(field.allocatedBricks(section) == 1L << WARM_BRICK, "Only the center brick must be resident");
            TiledThermalField.Sample sample = new TiledThermalField.Sample();
            for (int cell = 0; cell < 64; cell++) {
                int local = BlockBrickLayout.pageBlock(WARM_BRICK, cell);
                long position = origin.offset(local & 15, local >>> 8, local >>> 4 & 15).asLong();
                helper.assertTrue(field.read(position, true, sample) && field.restoreIdleMaterialCell(position,
                        Block.BLOCK_STATE_REGISTRY.getId(stone), sample.law().enthalpyAtTemperature(WARM_C), sample.branch()),
                        "The stone must accept a stored temperature");
            }
        }).thenIdle(120).thenExecute(() -> {
            TiledThermalField field = MinecraftThermalInput.active(level).fieldForTest();
            helper.assertTrue(field.sectionMaxDepartureC(section) > 6.0D,
                    "The stone must still be warmer than natural, got " + field.sectionMaxDepartureC(section));
            joined[0] = field.allocatedBricks(section);
            check.accept(Long.bitCount(joined[0]));
        }).thenExecuteFor(160, () -> {
            long resident = MinecraftThermalInput.active(level).fieldForTest().allocatedBricks(section);
            helper.assertTrue((resident & joined[0]) == joined[0], "Bricks beside a warm brick must not be dropped: before="
                    + Long.toHexString(joined[0]) + ", now=" + Long.toHexString(resident));
        }).thenSucceed();
    }
}
