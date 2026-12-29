/* Copyright (c) 2026 TeamMoeg */
package com.teammoeg.frostedheart.content;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** A real survival player in the player list, unlike a FakePlayer it carries every capability. */
public final class TestPlayer implements AutoCloseable {
    /** Replaced by the server on respawn. */
    public ServerPlayer player;
    private final EmbeddedChannel channel;

    public TestPlayer(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-player"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        channel = new EmbeddedChannel(connection);
        connection.setProtocol(ConnectionProtocol.PLAY);
        level.getServer().getPlayerList().placeNewPlayer(connection, player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(relative);
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        drainCustomPackets();
    }

    /** Runs the same two calls the server makes for a connected player each tick. */
    public void tick() {
        player.tickCount++;
        player.tick();
        player.doTick();
    }

    /** Empties the outgoing queue and returns how many mod packets were in it. */
    public int drainCustomPackets() {
        return (int) drain().stream().filter(ClientboundCustomPayloadPacket.class::isInstance).count();
    }

    /** Empties the outgoing queue in sending order. */
    public List<Object> drain() {
        List<Object> messages = new ArrayList<>();
        for (Object message; (message = channel.readOutbound()) != null; ) messages.add(message);
        return messages;
    }

    @Override
    public void close() {
        player.server.getPlayerList().remove(player);
        channel.finishAndReleaseAll();
    }
}
