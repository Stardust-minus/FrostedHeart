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

import com.mojang.authlib.GameProfile;
import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.content.climate.block.wardrobe.WardrobeBlock;
import com.teammoeg.frostedheart.content.climate.block.wardrobe.WardrobeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** A wardrobe is one item: its halves appear and disappear together. */
@GameTestHolder("frostedheart_world_items")
@PrefixGameTestTemplate(false)
public final class WardrobeGameTests {
    private WardrobeGameTests() {}

    private static BlockPos place(GameTestHelper h) {
        Level level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var lower = FHBlocks.WARDROBE.get().defaultBlockState();
        level.setBlockAndUpdate(pos, lower);
        FHBlocks.WARDROBE.get().setPlacedBy(level, pos, lower, null, ItemStack.EMPTY);
        h.assertTrue(half(level, pos, DoubleBlockHalf.LOWER) && half(level, pos.above(), DoubleBlockHalf.UPPER),
                "fixture placed both halves");
        return pos;
    }

    private static boolean half(Level level, BlockPos pos, DoubleBlockHalf half) {
        var state = level.getBlockState(pos);
        return state.is(FHBlocks.WARDROBE.get()) && state.getValue(WardrobeBlock.HALF) == half;
    }

    private static int dropped(Level level, BlockPos pos, Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6)).stream()
                .map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void clearDrops(Level level, BlockPos pos) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(6)).forEach(ItemEntity::discard);
    }

    /** Another player or an explosion removes the wardrobe while its screen is open. */
    @GameTest(template = "phase0a_empty")
    public static void closingAfterRemovalLeavesNoBlock(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = place(h);
        var user = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "wardrobe"));
        user.setPos(Vec3.atBottomCenterOf(pos.north()));
        WardrobeBlock.setOpened(level, pos, user, true);
        h.assertTrue(level.getBlockState(pos).getValue(WardrobeBlock.OPEN)
                && level.getBlockState(pos.above()).getValue(WardrobeBlock.OPEN), "both doors open");
        var menu = ((WardrobeBlockEntity) level.getBlockEntity(pos)).createMenu(1, user.getInventory(), user);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!menu.stillValid(user), "the menu notices the removal");
        String failure = null;
        try {
            menu.removed(user);
        } catch (IllegalArgumentException e) {
            failure = e.getMessage();
        }
        h.assertTrue(failure == null, "closing the menu threw " + failure);
        h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(),
                "closing the menu must not place the wardrobe again: " + level.getBlockState(pos));
        h.succeed();
    }

    /** Every way a menu writes to the wardrobe marks its chunk for saving. */
    @GameTest(template = "phase0a_empty")
    public static void menuEditsMarkTheChunkForSaving(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = place(h);
        var user = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "wardrobe"));
        user.setPos(Vec3.atBottomCenterOf(pos.north()));
        var menu = ((WardrobeBlockEntity) level.getBlockEntity(pos)).createMenu(1, user.getInventory(), user);
        var chunk = level.getChunkAt(pos);
        int offhandSlot = 16;
        menu.setCarried(new ItemStack(Items.SHIELD));
        chunk.setUnsaved(false);
        menu.clicked(offhandSlot, 0, net.minecraft.world.inventory.ClickType.PICKUP, user);
        h.assertTrue(menu.getSlot(offhandSlot).getItem().is(Items.SHIELD) && menu.getCarried().isEmpty(), "the shield is stored");
        h.assertTrue(chunk.isUnsaved(), "storing an item must be saved");
        chunk.setUnsaved(false);
        menu.clicked(offhandSlot, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, user);
        h.assertTrue(menu.getSlot(offhandSlot).getItem().isEmpty()
                && user.getInventory().countItem(Items.SHIELD) == 1, "the shield is taken back");
        h.assertTrue(chunk.isUnsaved(), "taking an item must be saved");
        h.succeed();
    }

    /** Machines, explosions and other mods break one half at a time. */
    @GameTest(template = "phase0a_empty")
    public static void breakingEitherHalfDropsOneWardrobe(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean upperFirst : new boolean[]{false, true}) {
            BlockPos pos = place(h);
            clearDrops(level, pos);
            BlockPos first = upperFirst ? pos.above() : pos, second = upperFirst ? pos : pos.above();
            level.destroyBlock(first, true);
            h.assertTrue(level.getBlockState(second).isAir(), "the other half must go too, upperFirst=" + upperFirst);
            level.destroyBlock(second, true);
            int count = dropped(level, pos, FHBlocks.WARDROBE.asItem());
            h.assertTrue(count == 1, "one wardrobe dropped " + count + ", upperFirst=" + upperFirst);
            clearDrops(level, pos);
        }
        h.succeed();
    }

    /** Survival mining of either half returns the wardrobe and its contents exactly once. */
    @GameTest(template = "phase0a_empty")
    public static void survivalMiningReturnsWardrobeAndContents(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean upper : new boolean[]{false, true}) {
            BlockPos pos = place(h);
            clearDrops(level, pos);
            var tag = new net.minecraft.nbt.CompoundTag();
            var inventory = new net.minecraftforge.items.ItemStackHandler(16);
            inventory.setStackInSlot(4, new ItemStack(Items.SHIELD));
            var entity = (WardrobeBlockEntity) level.getBlockEntity(pos);
            entity.writeCustomNBT(tag, false);
            var stored = tag.getCompound("inv1");
            inventory.setSize(stored.getInt("Size"));
            inventory.setStackInSlot(4, new ItemStack(Items.SHIELD));
            tag.put("inv1", inventory.serializeNBT());
            entity.readCustomNBT(tag, false);
            var miner = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "wardrobe-miner"));
            miner.setPos(Vec3.atBottomCenterOf(pos.north()));
            miner.gameMode.destroyBlock(upper ? pos.above() : pos);
            h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(), "both halves are gone");
            int wardrobes = dropped(level, pos, FHBlocks.WARDROBE.asItem()), shields = dropped(level, pos, Items.SHIELD);
            h.assertTrue(wardrobes == 1 && shields == 1,
                    "upper=" + upper + " dropped " + wardrobes + " wardrobes and " + shields + " shields");
            clearDrops(level, pos);
        }
        h.succeed();
    }

    /** Creative mining of either half gives no wardrobe, like a vanilla door, but the contents still drop once. */
    @GameTest(template = "phase0a_empty")
    public static void creativeMiningDropsNoWardrobe(GameTestHelper h) {
        var level = h.getLevel();
        for (boolean upper : new boolean[]{false, true}) {
            BlockPos pos = place(h);
            clearDrops(level, pos);
            var miner = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "wardrobe-miner"));
            miner.setPos(Vec3.atBottomCenterOf(pos.north()));
            miner.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
            var user = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "wardrobe"));
            int offhandSlot = 16;
            ((WardrobeBlockEntity) level.getBlockEntity(pos)).createMenu(1, user.getInventory(), user)
                    .getSlot(offhandSlot).set(new ItemStack(Items.SHIELD));
            miner.gameMode.destroyBlock(upper ? pos.above() : pos);
            h.assertTrue(level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir(), "both halves are gone");
            int wardrobes = dropped(level, pos, FHBlocks.WARDROBE.asItem()), shields = dropped(level, pos, Items.SHIELD);
            h.assertTrue(wardrobes == 0 && shields == 1,
                    "upper=" + upper + " dropped " + wardrobes + " wardrobes and " + shields + " shields");
            clearDrops(level, pos);
        }
        h.succeed();
    }

    /** Old saves can contain a single half; clicking it must not throw. */
    @GameTest(template = "phase0a_empty")
    public static void clickingALeftoverHalfDoesNotThrow(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = place(h);
        level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        h.assertTrue(half(level, pos, DoubleBlockHalf.LOWER), "fixture keeps the lower half");
        String failure = null;
        try {
            WardrobeBlock.setOpened(level, pos, null, true);
        } catch (IllegalArgumentException e) {
            failure = e.getMessage();
        }
        h.assertTrue(failure == null, "opening threw " + failure);
        h.succeed();
    }
}
