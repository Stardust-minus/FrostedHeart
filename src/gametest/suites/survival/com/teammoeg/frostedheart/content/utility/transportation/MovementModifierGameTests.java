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

package com.teammoeg.frostedheart.content.utility.transportation;

import com.mojang.authlib.GameProfile;
import com.teammoeg.frostedheart.bootstrap.common.FHAttributes;
import com.teammoeg.frostedheart.bootstrap.common.FHItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Snowshoes and ice skates apply on their surface and leave nothing behind when taken off. */
@GameTestHolder("frostedheart_movement_modifiers")
@PrefixGameTestTemplate(false)
public final class MovementModifierGameTests {
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void snowshoesRestoreTheStepHeight(GameTestHelper helper) {
        check(helper, FHItems.SNOWSHOES.get(), Blocks.SNOW_BLOCK, FHAttributes.SNOW_DRIFTER);
    }

    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void iceSkatesRestoreTheStepHeight(GameTestHelper helper) {
        check(helper, FHItems.ICE_SKATES.get(), Blocks.PACKED_ICE, FHAttributes.SPEED_SKATER);
    }

    private static void check(GameTestHelper helper, Item boots, Block ground, AttributeModifier modifier) {
        BlockPos floor = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlockAndUpdate(floor, ground.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(floor.above(), Blocks.AIR.defaultBlockState());
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "walker"));
        player.setPos(floor.getX() + 0.5, floor.getY() + 1, floor.getZ() + 0.5);
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        float before = player.maxUpStep();

        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(boots));
        tick(player);
        helper.assertTrue(speed.hasModifier(modifier) && player.maxUpStep() == 1.0f, "the boots did not apply");

        player.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        tick(player);
        helper.assertFalse(speed.hasModifier(modifier), "the speed modifier stayed after the boots came off");
        helper.assertTrue(player.maxUpStep() == before, "step height is " + player.maxUpStep() + " instead of " + before);
        player.discard();
        helper.succeed();
    }

    private static void tick(ServerPlayer player) {
        MovementModificationHandler.movementModifier(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, player));
        MovementModificationHandler.movementModifier(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
    }
}
