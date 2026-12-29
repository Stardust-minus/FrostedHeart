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

import com.teammoeg.frostedheart.FHMain;
import com.teammoeg.frostedheart.bootstrap.common.FHAttributes;
import com.teammoeg.frostedheart.bootstrap.common.FHItems;
import com.teammoeg.frostedheart.bootstrap.reference.FHTags;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FHMain.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class MovementModificationHandler {
    /** Vanilla step height: ServerPlayer raises the LivingEntity default so the server accepts what the client sends. */
    private static float defaultStepHeight(Player player) {
        return player instanceof ServerPlayer ? 1.0f : 0.6f;
    }

    /*
     * Movement modifiers for snowshoes and ice skates
     */
    @SubscribeEvent
    public static void movementModifier(TickEvent.PlayerTickEvent event) {
        // The event fires twice per tick. The result only depends on where the player ends up.
        if (event.phase != TickEvent.Phase.END) return;
        Level world = event.player.level();
        Player player = event.player;
        BlockPos pos;
        if (player.getY() % 1 < 0.5) {
            pos = player.blockPosition().below();
        } else {
            pos = player.blockPosition();
        }
        Block ground = world.getBlockState(pos).getBlock();

        AttributeInstance movementSpeed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance swimSpeed = player.getAttribute(ForgeMod.SWIM_SPEED.get());
        Item feetEquipment = player.getItemBySlot(EquipmentSlot.FEET).getItem();
        Item headEquipment = player.getItemBySlot(EquipmentSlot.HEAD).getItem();

        if (movementSpeed == null || swimSpeed == null) {
            return;
        }

        // check if match FHTags.Blocks.SNOW_MOVEMENT
        BlockState at = world.getBlockState(player.blockPosition());
        BlockState below = world.getBlockState(player.blockPosition().below());
        boolean isSnowBlock = at.is(FHTags.Blocks.SNOW_MOVEMENT.tag);
        boolean isSnowBlockBelow = below.is(FHTags.Blocks.SNOW_MOVEMENT.tag);
        boolean isIceBlock = at.is(FHTags.Blocks.ICE_MOVEMENT.tag);
        boolean isIceBlockBelow = below.is(FHTags.Blocks.ICE_MOVEMENT.tag);

        if (feetEquipment == FHItems.SNOWSHOES.get()) {
            if ((isSnowBlock || isSnowBlockBelow) && !movementSpeed.hasModifier(FHAttributes.SNOW_DRIFTER)) {
                movementSpeed.addTransientModifier(FHAttributes.SNOW_DRIFTER);
                player.setMaxUpStep(1.0f);
            }
        } else if (feetEquipment != FHItems.SNOWSHOES.get() && movementSpeed.hasModifier(FHAttributes.SNOW_DRIFTER)) {
            movementSpeed.removeModifier(FHAttributes.SNOW_DRIFTER);
            player.setMaxUpStep(defaultStepHeight(player));
        }
        if ((!isSnowBlock && !isSnowBlockBelow) && ground != Blocks.AIR && movementSpeed.hasModifier(FHAttributes.SNOW_DRIFTER)) {
            movementSpeed.removeModifier(FHAttributes.SNOW_DRIFTER);
            player.setMaxUpStep(defaultStepHeight(player));
        }
        if (feetEquipment == FHItems.ICE_SKATES.get()) {
            if ((isIceBlock || isIceBlockBelow) && !movementSpeed.hasModifier(FHAttributes.SPEED_SKATER)) {
                movementSpeed.addTransientModifier(FHAttributes.SPEED_SKATER);
                player.setMaxUpStep(1.0f);
            }
        } else if (feetEquipment != FHItems.ICE_SKATES.get() && movementSpeed.hasModifier(FHAttributes.SPEED_SKATER)) {
            movementSpeed.removeModifier(FHAttributes.SPEED_SKATER);
            player.setMaxUpStep(defaultStepHeight(player));
        }
        if ((!isIceBlock && !isIceBlockBelow) && ground != Blocks.AIR && movementSpeed.hasModifier(FHAttributes.SPEED_SKATER)) {
            movementSpeed.removeModifier(FHAttributes.SPEED_SKATER);
            player.setMaxUpStep(defaultStepHeight(player));
        }
    }
}
