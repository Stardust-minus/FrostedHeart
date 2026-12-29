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

package com.teammoeg.frostedheart.mixin.tetra;

import com.teammoeg.frostedheart.compat.tetra.SurvivedCriticalStrike;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Lets a player keep mining a block that survived Tetra's critical strike.
 *
 * <p>{@code CritEffect.critBlock} remembers the struck position for ten seconds and cancels every left click
 * there, because it expects the block to be gone. HT's TreeChop answers the break event by turning the log into
 * a chopped log and cancelling the break, so the log stayed in place and could not be mined: the server ignored
 * the player while the client kept predicting the break.</p>
 *
 * <p>The click that struck stays valid too, so that a swing which starts with a strike can still be finished.
 * {@link SurvivedCriticalStrike} keeps that click from breaking the block as well.</p>
 */
@Pseudo
@Mixin(targets = "se.mickelus.tetra.effect.CritEffect", remap = false)
public abstract class CritEffectMixin {
    /** Only a strike stores the position. A later click at the same position returns before this call. */
    @Inject(method = "critBlock", at = @At(value = "INVOKE",
            target = "Lcom/google/common/cache/Cache;put(Ljava/lang/Object;Ljava/lang/Object;)V"))
    private static void fh$rememberSurvivedStrike(Level world, Player breakingPlayer, BlockPos pos,
                                                  BlockState blockState, ItemStack itemStack, int critLevel,
                                                  CallbackInfoReturnable<Boolean> callback) {
        if (fh$isStanding(world, pos)) SurvivedCriticalStrike.remember(breakingPlayer, pos);
    }

    @Inject(method = "critBlock", at = @At("RETURN"), cancellable = true)
    private static void fh$keepMiningSurvivingBlock(Level world, Player breakingPlayer, BlockPos pos,
                                                    BlockState blockState, ItemStack itemStack, int critLevel,
                                                    CallbackInfoReturnable<Boolean> callback) {
        if (callback.getReturnValueZ() && fh$isStanding(world, pos)) callback.setReturnValue(false);
    }

    @Unique
    private static boolean fh$isStanding(Level world, BlockPos pos) {
        BlockState current = world.getBlockState(pos);
        return !current.isAir() && !(current.getBlock() instanceof LiquidBlock);
    }
}
