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

package com.teammoeg.frostedheart.content.machine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.ControlledContraptionEntity;
import com.simibubi.create.content.contraptions.IControlContraption;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.contraptions.bearing.BearingContraption;
import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.bootstrap.common.FHItems;
import com.teammoeg.frostedheart.content.incubator.IncubatorTileEntity;
import com.teammoeg.frostedheart.content.steamenergy.sauna.SaunaTileEntity;
import com.teammoeg.frostedheart.content.utility.vawt.VAWTBlockEntity;
import com.teammoeg.frostedheart.infrastructure.config.FHConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.LinkedHashMap;

/** State that a machine must keep, or let go of, when its chunk unloads or its block is removed. */
@GameTestHolder("frostedheart_machine_state")
@PrefixGameTestTemplate(false)
public final class MachineStateGameTests {
    private static final String TEMPLATE = "phase0a_empty";

    private MachineStateGameTests() {}

    private static BlockEntity place(GameTestHelper h, BlockPos at, Block block) {
        BlockPos pos = h.absolutePos(at);
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return h.getLevel().getBlockEntity(pos);
    }

    /** Swaps in the block entity that a chunk reload would build from this save data. */
    private static BlockEntity reloaded(ServerLevel level, BlockEntity original, CompoundTag tag) {
        level.setBlockEntity(BlockEntity.loadStatic(original.getBlockPos(), original.getBlockState(), tag));
        return level.getBlockEntity(original.getBlockPos());
    }

    @GameTest(template = TEMPLATE)
    public static void saunaMedicineKeepsItsStrengthAcrossReload(GameTestHelper h) {
        var sauna = (SaunaTileEntity)
                place(h, new BlockPos(2, 2, 2), FHBlocks.SAUNA_VENT.get());
        CompoundTag tag = sauna.saveWithFullMetadata();
        tag.putInt("time", 100);
        tag.putInt("maxTime", 200);
        tag.putInt("effect", MobEffect.getId(MobEffects.REGENERATION));
        tag.putInt("effectDuration", 1200);
        tag.putInt("effectAmplifier", 2);
        sauna.load(tag);
        var again = (SaunaTileEntity) reloaded(h.getLevel(), sauna, sauna.saveWithFullMetadata());
        var effect = again.getEffectInstance();
        h.assertTrue(effect != null && effect.getEffect() == MobEffects.REGENERATION
                && effect.getDuration() == 1200 && effect.getAmplifier() == 2, "medicine after a reload: " + effect);
        h.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 60)
    public static void incubatorStaysInFoodModeAcrossReload(GameTestHelper h) {
        var level = h.getLevel();
        var incubator = (IncubatorTileEntity)
                place(h, new BlockPos(2, 2, 2), FHBlocks.INCUBATOR.get());
        incubator.getInventory().set(1, new ItemStack(Items.ROTTEN_FLESH, 8));
        incubator.getInventory().set(2, new ItemStack(Items.BREAD, 8));
        incubator.tick(); // One flesh starts the culture.
        incubator.tick(); // One bread starts the batch.
        h.assertTrue(incubator.getInventory().get(1).getCount() == 7 && incubator.getInventory().get(2).getCount() == 7,
                "one rotten flesh and one bread start a batch");
        CompoundTag tag = incubator.saveWithFullMetadata();
        tag.putFloat("efficiency", .8F);
        tag.putInt("process", 0); // The batch finishes right after the reload.
        var again = (IncubatorTileEntity) reloaded(level, incubator, tag);
        for (int i = 0; i < 4; i++) again.tick();
        float efficiency = again.saveWithoutMetadata().getFloat("efficiency");
        h.assertTrue(again.getInventory().get(1).getCount() == 7 && efficiency > .7F,
                "a running culture needs no second rotten flesh, left=" + again.getInventory().get(1).getCount()
                        + ", efficiency=" + efficiency);
        h.succeed();
    }

    /** Create, IE and vanilla neighbours hold on to these until the machine says it is gone. */
    @GameTest(template = TEMPLATE)
    public static void removedMachinesReleaseTheirPorts(GameTestHelper h) {
        var level = h.getLevel();
        StringBuilder alive = new StringBuilder();
        for (Block block : new Block[]{FHBlocks.INCUBATOR.get(), FHBlocks.HEAT_INCUBATOR.get(), FHBlocks.SAUNA_VENT.get(),
                FHBlocks.GAS_VENT.get(), FHBlocks.OIL_BURNER.get()}) {
            BlockEntity machine = place(h, new BlockPos(2, 2, 2), block);
            var ports = new LinkedHashMap<String, LazyOptional<?>>();
            for (Direction side : Direction.values()) {
                ports.put("items " + side, machine.getCapability(ForgeCapabilities.ITEM_HANDLER, side));
                ports.put("fluids " + side, machine.getCapability(ForgeCapabilities.FLUID_HANDLER, side));
            }
            ports.values().removeIf(port -> !port.isPresent());
            h.assertTrue(!ports.isEmpty(), block + " has automation ports");
            level.setBlockAndUpdate(machine.getBlockPos(), Blocks.AIR.defaultBlockState());
            ports.forEach((name, port) -> {
                if (port.isPresent()) alive.append(block).append(' ').append(name).append(", ");
            });
        }
        h.assertTrue(alive.isEmpty(), "ports still answering after removal: " + alive);
        h.succeed();
    }

    /** Hoppers may stand in another chunk, so the machine itself has to ask for its chunk to be saved. */
    @GameTest(template = TEMPLATE)
    public static void automationMarksTheIncubatorForSaving(GameTestHelper h) {
        var level = h.getLevel();
        BlockEntity incubator = place(h, new BlockPos(2, 2, 2), FHBlocks.INCUBATOR.get());
        var chunk = level.getChunkAt(incubator.getBlockPos());
        chunk.setUnsaved(false);
        var side = incubator.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.NORTH).orElseThrow(IllegalStateException::new);
        ItemStack lime = new ItemStack(FHItems.QUICKLIME.get(), 5);
        h.assertTrue(side.insertItem(0, lime, false).isEmpty(), "quicklime goes in from the side");
        h.assertTrue(chunk.isUnsaved(), "inserted fuel must reach the disk");
        h.succeed();
    }

    private static VAWTBlockEntity turbine(GameTestHelper h, int x, int z) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(x, 0, z)).atY(level.getMaxBuildHeight() - 8);
        int range = 8;
        for (BlockPos clear : BlockPos.betweenClosed(pos.offset(-range, -1, -range),
                pos.offset(range, 0, range).atY(level.getMaxBuildHeight() - 1)))
            level.setBlock(clear, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlockAndUpdate(pos, FHBlocks.FABRIC_VAWT.get().defaultBlockState());
        return (VAWTBlockEntity) level.getBlockEntity(pos);
    }

    @GameTest(template = TEMPLATE, batch = "vawt_range", timeoutTicks = 100)
    public static void everyTurbineFollowsANewClearanceRange(GameTestHelper h) {
        var level = h.getLevel();
        var setting = FHConfig.SERVER.VAWT.vawtEmptyAreaRange;
        int before = setting.get();
        VAWTBlockEntity first = turbine(h, 2, 2), second = turbine(h, 2, 62);
        // Both have a wall three blocks away, outside the small range and inside the large one.
        for (VAWTBlockEntity each : new VAWTBlockEntity[]{first, second})
            for (int y = 0; y < 7; y++)
                for (int z = -3; z <= 3; z++)
                    level.setBlock(each.getBlockPos().offset(3, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.runAfterDelay(40, () -> { // The check starts from sky light, which follows the blocks later.
            boolean smallFirst, smallSecond, largeFirst, largeSecond;
            try {
                setting.set(1);
                smallFirst = first.checkEnvironment(true);
                smallSecond = second.checkEnvironment(true);
                setting.set(4);
                largeFirst = first.checkEnvironment(true);
                largeSecond = second.checkEnvironment(true);
            } finally {
                setting.set(before);
            }
            h.assertTrue(smallFirst && smallSecond, "a wall outside the range is ignored");
            h.assertTrue(!largeFirst && !largeSecond, "both turbines see the wall after the range grew: first ok="
                    + largeFirst + ", second ok=" + largeSecond);
            h.succeed();
        });
    }

    @GameTest(template = TEMPLATE, batch = "vawt_reload", timeoutTicks = 60)
    public static void turbineKeepsTurningAndWearingAcrossReload(GameTestHelper h) {
        VAWTBlockEntity turbine = turbine(h, 2, 2);
        turbine.lazyTick();
        float speed = turbine.getGeneratedSpeed();
        h.assertTrue(speed != 0, "healthy turbine: " + turbine.getReason());
        var chunk = h.getLevel().getChunkAt(turbine.getBlockPos());
        chunk.setUnsaved(false);
        turbine.lazyTick();
        h.assertTrue(turbine.getDamage() > 0 && chunk.isUnsaved(), "wear must reach the disk");
        var again = (VAWTBlockEntity) reloaded(h.getLevel(), turbine, turbine.saveWithFullMetadata());
        h.assertTrue(again.getGeneratedSpeed() == speed,
                "a reloaded turbine is still a source: " + speed + " -> " + again.getGeneratedSpeed());
        h.succeed();
    }

    /** A young contraption that stops inside solid ground pushes the ground aside and keeps its cargo. */
    @GameTest(template = TEMPLATE, batch = "contraption_cargo", timeoutTicks = 60)
    public static void contraptionChestKeepsItsCargoWhenItStopsInsideABlock(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        BlockPos bearing = h.absolutePos(new BlockPos(2, 2, 2)), from = bearing.above(), to = from.east(5);
        level.setBlockAndUpdate(bearing, AllBlocks.MECHANICAL_BEARING.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP));
        level.setBlockAndUpdate(from, Blocks.CHEST.defaultBlockState());
        ((Container) level.getBlockEntity(from)).setItem(4, new ItemStack(Items.DIAMOND, 37));
        var contraption = new BearingContraption(false, Direction.UP);
        h.assertTrue(contraption.assemble(level, bearing), "the chest is picked up");
        contraption.removeBlocksFromWorld(level, BlockPos.ZERO);
        // Opens the cargo handlers; the entity itself never enters the world.
        ControlledContraptionEntity.create(level, (IControlContraption) level.getBlockEntity(bearing), contraption);
        h.assertTrue(level.getBlockState(from).isAir(), "the chest left its old place");
        level.setBlockAndUpdate(to, Blocks.STONE.defaultBlockState());
        contraption.addBlocksToWorld(level, new StructureTransform(contraption.anchor.east(5), 0, 0, 0));
        h.assertTrue(level.getBlockState(to).is(Blocks.CHEST), "the chest replaces the stone: " + level.getBlockState(to));
        ItemStack cargo = ((Container) level.getBlockEntity(to)).getItem(4).copy();
        boolean freeStone = level.getEntitiesOfClass(ItemEntity.class, new AABB(to).inflate(2)).stream()
                .anyMatch(item -> !item.getItem().is(Items.DIAMOND));
        level.setBlockAndUpdate(to, Blocks.AIR.defaultBlockState());
        level.getEntitiesOfClass(ItemEntity.class, new AABB(to).inflate(3)).forEach(ItemEntity::discard);
        h.assertTrue(cargo.is(Items.DIAMOND) && cargo.getCount() == 37, "cargo after unloading: " + cargo);
        h.assertTrue(!freeStone, "stone still needs a pickaxe");
        h.succeed();
    }
}
