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

package com.teammoeg.frostedheart;

import com.mojang.authlib.GameProfile;
import com.teammoeg.frostedheart.content.climate.data.PlantTempData;
import com.teammoeg.frostedheart.content.trade.gui.TradeContainer;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import se.mickelus.tetra.effect.CritEffect;

import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Reproduces bugs reported by players in the TheWinterRescue issue tracker. The issue number is in each comment. */
@GameTestHolder("frostedheart_reported_issues")
@PrefixGameTestTemplate(false)
public final class ReportedIssueGameTests {
    /** Issue 92: a cocoa pod that loses its growth to the cold must stay on the log it hangs from. */
    @GameTest(template = "phase0a_empty", batch = "reported_issues")
    public static void chilledCocoaKeepsFacingItsLog(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pod = helper.absolutePos(new BlockPos(2, 3, 2));
        var previous = PlantTempData.cacheList;
        // Never warm enough to grow and never dying: every growth attempt can only undo growth.
        PlantTempData.cacheList = Map.of(
                Blocks.COCOA, hibernating(Blocks.COCOA), Blocks.WHEAT, hibernating(Blocks.WHEAT));
        try {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                level.setBlockAndUpdate(pod.relative(facing), Blocks.JUNGLE_LOG.defaultBlockState());
                level.setBlockAndUpdate(pod, Blocks.COCOA.defaultBlockState()
                        .setValue(CocoaBlock.FACING, facing).setValue(CocoaBlock.AGE, 2));
                BlockState chilled = growUntilChanged(helper, pod);
                helper.assertTrue(chilled.is(Blocks.COCOA) && chilled.getValue(CocoaBlock.AGE) == 0,
                        "the cold must undo the growth of a pod facing " + facing + ": " + chilled);
                helper.assertTrue(chilled.getValue(CocoaBlock.FACING) == facing && chilled.canSurvive(level, pod),
                        "a pod facing " + facing + " must stay on its log: " + chilled);
                level.setBlockAndUpdate(pod, Blocks.AIR.defaultBlockState());
                level.setBlockAndUpdate(pod.relative(facing), Blocks.AIR.defaultBlockState());
            }
            level.setBlockAndUpdate(pod, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 5));
            helper.assertTrue(growUntilChanged(helper, pod) == Blocks.WHEAT.defaultBlockState(),
                    "ordinary crops still fall back to their first stage");
        } finally {
            PlantTempData.cacheList = previous;
        }
        helper.succeed();
    }

    private static PlantTempData hibernating(Block block) {
        return new PlantTempData(block, 1, 1000, 1000, 1000, 1000, 1000, 1000,
                false, false, Blocks.AIR, false, 1, 0, 15);
    }

    private static BlockState growUntilChanged(GameTestHelper helper, BlockPos pos) {
        var level = helper.getLevel();
        BlockState before = level.getBlockState(pos);
        for (int attempt = 0; attempt < 200 && level.getBlockState(pos) == before; attempt++)
            ForgeHooks.onCropsGrowPre(level, pos, before, true);
        return level.getBlockState(pos);
    }

    /**
     * Issue 155: TreeChop turns a struck log into a chopped log and cancels the break. Tetra's critical strike used
     * to lock that position for ten seconds, so the server ignored every further swing at the log.
     */
    @GameTest(template = "phase0a_empty", batch = "reported_issues")
    public static void logSurvivingCriticalStrikeCanBeMined(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos log = helper.absolutePos(new BlockPos(2, 3, 2));
        BlockState original = Blocks.SPRUCE_LOG.defaultBlockState();
        BlockState chopped = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        Consumer<BlockEvent.BreakEvent> chopper = event -> {
            if (!event.getPos().equals(log) || !event.getState().is(original.getBlock())) return;
            level.setBlockAndUpdate(log, chopped);
            event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(chopper);
        try (Fixture fixture = player(helper, "tetra-crit")) {
            ServerPlayer player = fixture.player();
            ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
            player.setItemInHand(InteractionHand.MAIN_HAND, axe);
            level.setBlockAndUpdate(log, original);
            helper.assertTrue(!CritEffect.critBlock(level, player, log, original, axe, 100),
                    "a strike that leaves the log standing must not cancel the player's click");
            helper.assertTrue(level.getBlockState(log) == chopped, "the strike must still reach the chopping handler");
            for (int click = 0; click < 3; click++)
                helper.assertTrue(!CritEffect.critBlock(level, player, log, chopped, axe, 100),
                        "the same log must stay mineable after the strike, click " + click);

            CritEffect.onBlockBreak(player);
            BlockPos plain = log.above(2);
            level.setBlockAndUpdate(plain, original);
            helper.assertTrue(CritEffect.critBlock(level, player, plain, original, axe, 100)
                    && level.getBlockState(plain).isAir(), "an ordinary critical strike still breaks the log at once");
            helper.assertTrue(CritEffect.critBlock(level, player, plain, original, axe, 100),
                    "late clicks at the removed block stay cancelled");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(chopper);
        }
        helper.succeed();
    }

    /** Issue 89: right-clicking a villager must open the trade menu on a dedicated server without client classes. */
    @GameTest(template = "phase0a_empty", batch = "reported_issues")
    public static void villagerTradeOpensOnDedicatedServer(GameTestHelper helper) {
        var villager = EntityType.VILLAGER.create(helper.getLevel());
        BlockPos at = helper.absolutePos(new BlockPos(3, 3, 3));
        villager.setNoAi(true);
        villager.setPos(at.getX() + 0.5D, at.getY(), at.getZ() + 1.5D);
        helper.getLevel().addFreshEntity(villager);
        try (Fixture fixture = player(helper, "villager-trade")) {
            var result = fixture.player().interactOn(villager, InteractionHand.MAIN_HAND);
            helper.assertTrue(result.consumesAction() && fixture.player().containerMenu instanceof TradeContainer,
                    "the trade menu must open: " + result + ", " + fixture.player().containerMenu);
            fixture.player().containerMenu.broadcastFullState();
            fixture.player().closeContainer();
        } finally {
            villager.discard();
        }
        helper.succeed();
    }

    private static Fixture player(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), name));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        Fixture fixture = new Fixture(player, channel);
        try {
            level.getServer().getPlayerList().placeNewPlayer(connection, player);
            player.setGameMode(GameType.SURVIVAL);
            BlockPos at = helper.absolutePos(new BlockPos(3, 3, 3));
            player.setPos(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
            return fixture;
        } catch (RuntimeException | Error failure) {
            fixture.close();
            throw failure;
        }
    }

    private record Fixture(ServerPlayer player, EmbeddedChannel channel) implements AutoCloseable {
        @Override public void close() {
            player.server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
    }
}
