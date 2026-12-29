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

package com.teammoeg.frostedheart.content.town;

import com.mojang.authlib.GameProfile;
import com.teammoeg.chorda.menu.CBaseMenu;
import com.teammoeg.chorda.menu.CCustomMenuSlot;
import com.teammoeg.chorda.network.CMessage;
import com.teammoeg.frostedheart.FHNetwork;
import com.teammoeg.frostedheart.content.trade.gui.TradeContainer;
import com.teammoeg.frostedheart.content.trade.network.TradeCommitPacket;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.NetworkDirection;

import java.util.UUID;

/** Exchanges real menu packets between a player's client and the server. */
@GameTestHolder("frostedheart_player_packets")
@PrefixGameTestTemplate(false)
public final class PlayerPacketGameTests {
    private PlayerPacketGameTests() {}

    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void negativeTradeAmountsAreNotOrders(GameTestHelper helper) {
        withPlayer(helper, "trade-amount", player -> {
            var menu = new TradeContainer(1, player.getInventory(), (net.minecraft.world.entity.npc.AbstractVillager) null);
            menu.setData(new com.teammoeg.frostedheart.content.trade.FHVillagerData(null), player);
            menu.policy = new com.teammoeg.frostedheart.content.trade.policy.snapshot.PolicySnapshot();
            var sale = new com.teammoeg.frostedheart.content.trade.policy.ProductionData("gametest", 10, 1, 5, new ItemStack(Items.DIAMOND));
            menu.policy.registerSell(new com.teammoeg.frostedheart.content.trade.policy.snapshot.SellData(menu.data, "gametest_s", 10, sale));
            var other = new com.teammoeg.frostedheart.content.trade.policy.ProductionData("other", 10, 1, 5, new ItemStack(Items.DIRT));
            menu.policy.registerSell(new com.teammoeg.frostedheart.content.trade.policy.snapshot.SellData(menu.data, "other_s", 10, other));
            menu.relations.put(com.teammoeg.frostedheart.content.trade.RelationModifier.CHARM, 100);
            player.containerMenu = menu;
            var order = new java.util.LinkedHashMap<String, Integer>();
            order.put("other_s", -10);
            order.put("gametest_s", 10);
            send(player, new TradeCommitPacket(order));
            helper.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 0,
                    "a negative amount paid for " + player.getInventory().countItem(Items.DIAMOND) + " diamonds");
        });
        helper.succeed();
    }

    /** The vanilla menu data packet carries 16 bits per value. Singleplayer skips encoding, a dedicated server does not. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void menuNumbersSurviveTheVanillaPacket(GameTestHelper helper) {
        withPlayer(helper, "menu-data", player -> {
            NumberMenu server = new NumberMenu(player), client = new NumberMenu(player);
            server.setSynchronizer(new ContainerSynchronizer() {
                public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> items, ItemStack carried, int[] data) {
                    for (int i = 0; i < data.length; i++) sendDataChange(menu, i, data[i]);
                }
                public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {}
                public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {}
                public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
                    FriendlyByteBuf wire = new FriendlyByteBuf(Unpooled.buffer());
                    try {
                        new ClientboundContainerSetDataPacket(menu.containerId, id, value).write(wire);
                        var received = new ClientboundContainerSetDataPacket(wire);
                        client.setData(received.getId(), received.getValue());
                    } finally { wire.release(); }
                }
            });
            for (int value : new int[]{0, 7, 32767, 32768, 40000, 65536, 1234567, -1, -40000, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
                server.whole = value;
                server.wide = value * 100000L;
                server.fixed = value % 100000;
                server.broadcastChanges();
                helper.assertTrue(client.number.getValue() == value, "sent " + value + ", the client shows " + client.number.getValue());
                helper.assertTrue(client.time.getValue() == value * 100000L, "sent " + value * 100000L + ", the client shows " + client.time.getValue());
                helper.assertTrue(client.decimal.getValue() == value % 100000, "sent " + value % 100000 + ", the client shows " + client.decimal.getValue());
            }
        });
        helper.succeed();
    }

    private static final class NumberMenu extends CBaseMenu {
        int whole;
        long wide;
        float fixed;
        final CCustomMenuSlot.CDataSlot<Integer> number = CCustomMenuSlot.SLOT_INT.create(this);
        final CCustomMenuSlot.CDataSlot<Long> time = CCustomMenuSlot.SLOT_LONG.create(this);
        final CCustomMenuSlot.CDataSlot<Float> decimal = CCustomMenuSlot.SLOT_FIXED.create(this);

        NumberMenu(ServerPlayer player) {
            super(null, 1, player, 0);
            number.bind(() -> whole);
            time.bind(() -> wide);
            decimal.bind(() -> fixed);
        }
    }

    private static void withPlayer(GameTestHelper helper, String name, java.util.function.Consumer<ServerPlayer> test) {
        var server = helper.getLevel().getServer();
        ServerPlayer player = new ServerPlayer(server, helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        try {
            server.getPlayerList().placeNewPlayer(connection, player);
            test.accept(player);
        } finally {
            if (server.getPlayerList().getPlayers().contains(player)) server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        }
    }

    private static void send(ServerPlayer player, CMessage message) {
        player.connection.handleCustomPayload((ServerboundCustomPayloadPacket)
                FHNetwork.INSTANCE.get().toVanillaPacket(message, NetworkDirection.PLAY_TO_SERVER));
    }
}
