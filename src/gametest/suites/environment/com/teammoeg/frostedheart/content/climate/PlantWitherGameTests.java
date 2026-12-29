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

import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.content.climate.data.PlantTempData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** A dying plant may only turn the farmland it grew on into dirt. */
@GameTestHolder("frostedheart_world_items")
@PrefixGameTestTemplate(false)
public final class PlantWitherGameTests {
    private static final int SILENT = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private PlantWitherGameTests() {}

    /** Same recipe as the real plant, with a survival range no test world reaches and no random delay. */
    private static void kill(GameTestHelper h, BlockPos pos) {
        BlockState state = h.getLevel().getBlockState(pos);
        PlantTempData data = PlantTempData.getPlantData(state.getBlock());
        h.assertTrue(data != null && data.dead() == Blocks.DEAD_BUSH, state + " has a dead bush recipe");
        var doomed = new PlantTempData(data.block(), data.growTimeDays(), 2000, 2000, 2000, 3000, 3000, 3000,
                false, false, data.dead(), true, 1, data.minSkylight(), data.maxSkylight());
        h.assertTrue(ClimateBlockUpdates.updatePlantBasedOnTemperature(h.getLevel(), pos, doomed), "the plant dies");
    }

    @GameTest(template = "phase0a_empty")
    public static void supportUnderAPumpkinSurvives(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(pos)).setItem(0, new ItemStack(Items.DIAMOND, 3));
        level.setBlockAndUpdate(pos.above(), Blocks.PUMPKIN.defaultBlockState());
        kill(h, pos.above());
        h.assertTrue(level.getBlockState(pos).is(Blocks.CHEST), "the chest became " + level.getBlockState(pos));
        h.assertTrue(((ChestBlockEntity) level.getBlockEntity(pos)).getItem(0).getCount() == 3, "contents stay");
        h.assertTrue(level.getBlockState(pos.above()).isAir(), "a dead bush cannot stand on a chest");
        h.succeed();
    }

    @GameTest(template = "phase0a_empty")
    public static void soulSandSurvivesItsWart(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(pos, Blocks.SOUL_SAND.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.NETHER_WART.defaultBlockState());
        kill(h, pos.above());
        h.assertTrue(level.getBlockState(pos).is(Blocks.SOUL_SAND), "soul sand became " + level.getBlockState(pos));
        h.succeed();
    }

    @GameTest(template = "phase0a_empty")
    public static void upperHalfOfATallPlantLeavesNoDirt(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
        var bush = Blocks.ROSE_BUSH.defaultBlockState();
        level.setBlock(pos.above(), bush.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), SILENT);
        level.setBlock(pos.above(2), bush.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), SILENT);
        kill(h, pos.above(2));
        h.assertTrue(level.getBlockState(pos.above()).is(Blocks.DEAD_BUSH) && level.getBlockState(pos.above(2)).isAir(),
                "left " + level.getBlockState(pos.above()) + " and " + level.getBlockState(pos.above(2)));
        h.succeed();
    }

    /** Unchanged behavior: farmland is tagged for dead bushes, fertilized farmland is not and turns into dirt. */
    @GameTest(template = "phase0a_empty")
    public static void cropsStillWitherOnFarmland(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        for (var soil : new BlockState[]{Blocks.FARMLAND.defaultBlockState(), FHBlocks.FERTILIZED_FARMLAND.getDefaultState()}) {
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), SILENT);
            level.setBlock(pos, soil, SILENT);
            level.setBlock(pos.above(), Blocks.WHEAT.defaultBlockState(), SILENT);
            kill(h, pos.above());
            h.assertTrue(level.getBlockState(pos).is(soil.is(Blocks.FARMLAND) ? Blocks.FARMLAND : Blocks.DIRT) && level.getBlockState(pos.above()).is(Blocks.DEAD_BUSH),
                    soil + " left " + level.getBlockState(pos) + " and " + level.getBlockState(pos.above()));
        }
        h.succeed();
    }
}
