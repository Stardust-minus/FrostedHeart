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

package com.teammoeg.frostedheart.content.world;

import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.bootstrap.common.FHEntityTypes;
import com.teammoeg.frostedheart.bootstrap.reference.FHTags;
import com.teammoeg.frostedheart.content.agriculture.FertilizedDirt;
import com.teammoeg.frostedheart.content.agriculture.Fertilizer;
import com.teammoeg.frostedheart.content.utility.gunpowderbarrel.GunpowderBarrelBlock;
import com.teammoeg.frostedheart.content.world.entities.CuriosityPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Blocks and the snowfield boss give back what the player is owed. */
@GameTestHolder("frostedheart_world_items")
@PrefixGameTestTemplate(false)
public final class WorldDropGameTests {
    private WorldDropGameTests() {}

    private static List<ItemStack> items(Level level, BlockPos pos, double range) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(range)).stream().map(ItemEntity::getItem).toList();
    }

    @GameTest(template = "phase0a_empty")
    public static void doublePackedSnowSlabDropsTwo(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        for (SlabType type : SlabType.values()) {
            var state = FHBlocks.PACKED_SNOW_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, type);
            int count = Block.getDrops(state, h.getLevel(), pos, null).stream().mapToInt(ItemStack::getCount).sum();
            h.assertTrue(count == (type == SlabType.DOUBLE ? 2 : 1), type + " slab dropped " + count);
        }
        h.succeed();
    }

    /** Placing a block on fertilized farmland keeps the remaining fertilizer, like trampling does. */
    @GameTest(template = "phase0a_empty")
    public static void coveredFertilizedFarmlandKeepsFertilizer(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(pos, FHBlocks.FERTILIZED_FARMLAND.getDefaultState()
                .setValue(FertilizedDirt.FERTILIZER, Fertilizer.FertilizerType.PRESERVED)
                .setValue(FertilizedDirt.GRADE, Fertilizer.FertilizerGrade.ULTIMATE)
                .setValue(FertilizedDirt.STORAGE, 8));
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        h.runAfterDelay(5, () -> {
            var state = level.getBlockState(pos);
            h.assertTrue(state.is(FHBlocks.FERTILIZED_DIRT.get()), "covered farmland became " + state);
            h.assertTrue(state.getValue(FertilizedDirt.STORAGE) == 7
                    && state.getValue(FertilizedDirt.GRADE) == Fertilizer.FertilizerGrade.ULTIMATE
                    && state.getValue(FertilizedDirt.FERTILIZER) == Fertilizer.FertilizerType.PRESERVED, "kept " + state);
            h.succeed();
        });
    }

    /** A shulker box stores its contents in the block entity, not in the dropped inventory. */
    @GameTest(template = "phase0a_empty")
    public static void gunpowderBarrelKeepsShulkerContents(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(8, 5, 8));
        level.setBlockAndUpdate(pos.east(), Blocks.SHULKER_BOX.defaultBlockState());
        ((ShulkerBoxBlockEntity) level.getBlockEntity(pos.east())).setItem(3, new ItemStack(Items.DIAMOND, 5));
        GunpowderBarrelBlock.explode(level, pos, 1, 0, true, false, null);
        h.assertTrue(level.getBlockState(pos.east()).isAir(), "the barrel removed the box");
        var boxes = items(level, pos, 4).stream().filter(stack -> stack.is(Items.SHULKER_BOX)).toList();
        h.assertTrue(boxes.size() == 1, "one box dropped, found " + boxes.size());
        var data = net.minecraft.world.item.BlockItem.getBlockEntityData(boxes.get(0));
        h.assertTrue(data != null && data.getList("Items", 10).size() == 1, "box contents: " + data);
        h.succeed();
    }

    /** Lava empties the core's health before its burn timer ends; that is still a win by fire. */
    @GameTest(template = "phase0a_empty")
    public static void curiosityKilledByLavaPaysOutAndRestoresArena(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(10, 3, 10));
        var wall = pos.east(3);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(wall, Blocks.SNOW_BLOCK.defaultBlockState());
        var boss = FHEntityTypes.CURIOSITY.get().create(level);
        boss.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var tag = new CompoundTag();
        boss.addAdditionalSaveData(tag);
        tag.putString("phase", CuriosityPhase.EXPOSED.name());
        tag.putLong("arenaCenter", pos.asLong());
        tag.putInt("surfaceY", pos.getY());
        tag.putInt("mazeTicks", 1200);
        var placed = new CompoundTag();
        placed.putInt("x", wall.getX());
        placed.putInt("y", wall.getY());
        placed.putInt("z", wall.getZ());
        placed.put("prev", NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
        placed.put("placed", NbtUtils.writeBlockState(Blocks.SNOW_BLOCK.defaultBlockState()));
        var walls = new ListTag();
        walls.add(placed);
        tag.put("arena_maze", walls);
        boss.readAdditionalSaveData(tag);
        level.addFreshEntity(boss);
        h.assertTrue(boss.hurt(level.damageSources().lava(), 100), "lava hurts the exposed core");
        h.assertTrue(level.getBlockState(wall).isAir(), "the arena wall must be taken down, found " + level.getBlockState(wall));
        int balls = items(level, pos, 4).stream().filter(stack -> stack.is(FHTags.Items.CONDENSED_BALLS.tag))
                .mapToInt(ItemStack::getCount).sum();
        h.assertTrue(balls == com.teammoeg.frostedheart.infrastructure.config.FHConfig.SERVER.CURIOSITY.oreFrostDropCount.get(),
                "dropped " + balls + " condensed balls");
        h.assertTrue(boss.isRemoved(), "the boss is gone");
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6)).forEach(ItemEntity::discard);
        h.succeed();
    }
}
