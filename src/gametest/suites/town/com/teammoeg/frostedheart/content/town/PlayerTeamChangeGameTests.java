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
import com.teammoeg.chorda.dataholders.team.CTeamDataManager;
import com.teammoeg.chorda.dataholders.team.TeamsAPI;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.PartyTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Runs FTB Teams operations on real players and follows which team record they see afterwards. */
@GameTestHolder("frostedheart_team_change")
@PrefixGameTestTemplate(false)
public final class PlayerTeamChangeGameTests {
    private PlayerTeamChangeGameTests() {}

    @GameTest(template = "phase0a_empty", timeoutTicks = 100, batch = "team_change")
    public static void creatingAServerTeamLeavesTheOperatorsData(GameTestHelper helper) throws Exception {
        if (!ftb(helper)) return;
        try (var players = new Players(helper)) {
            ServerPlayer operator = players.join("team-op");
            var before = CTeamDataManager.get(operator);
            var manager = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
            var source = operator.createCommandSourceStack().withPermission(2);
            var serverTeam = manager.createServer(source, "spawn").getRight();
            helper.assertTrue(CTeamDataManager.get(operator) == before,
                    "/ftbteams server create moved the operator's research and town to the server team");
            var commands = helper.getLevel().getServer().getCommands();
            commands.performPrefixedCommand(source, "ftbteams server delete " + serverTeam.getShortName());
            helper.assertTrue(manager.getTeamMap().get(serverTeam.getId()) == null, "the server team is gone");
            helper.assertTrue(CTeamDataManager.get(operator) == before, "deleting the server team keeps the operator's data");
        }
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", timeoutTicks = 100, batch = "team_change")
    public static void partyCanLoseAMemberWhoIsOffline(GameTestHelper helper) throws Exception {
        if (!ftb(helper)) return;
        try (var players = new Players(helper)) {
            ServerPlayer owner = players.join("team-owner"), member = players.join("team-member");
            var ownerData = CTeamDataManager.get(owner);
            var memberData = CTeamDataManager.get(member);
            var manager = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
            var party = (PartyTeam) manager.createParty(owner, "party").getRight();
            helper.assertTrue(CTeamDataManager.get(owner) == ownerData, "a new party keeps the founder's data");
            party.invite(owner, List.of(member.getGameProfile()));
            party.join(member);
            helper.assertTrue(CTeamDataManager.get(member) == ownerData, "a member sees the party's data");
            players.leave(member);
            party.forceDisband(owner.createCommandSourceStack().withPermission(2));
            helper.assertTrue(manager.getTeamMap().get(party.getId()) == null, "the party is disbanded with a member offline");
            helper.assertTrue(CTeamDataManager.get(owner) == ownerData, "the owner takes the party's data home");
            helper.assertTrue(CTeamDataManager.INSTANCE.findByExternalTeamId(member.getUUID()) == memberData,
                    "the offline member keeps the earlier personal data");
        }
        helper.succeed();
    }

    private static boolean ftb(GameTestHelper helper) {
        if ("ftbteams".equals(TeamsAPI.getAPI().getProviderName())) return true;
        helper.succeed();
        return false;
    }

    private static final class Players implements AutoCloseable {
        private final GameTestHelper helper;
        private final List<ServerPlayer> online = new ArrayList<>();
        private final List<EmbeddedChannel> channels = new ArrayList<>();

        Players(GameTestHelper helper) { this.helper = helper; }

        ServerPlayer join(String name) {
            var server = helper.getLevel().getServer();
            ServerPlayer player = new ServerPlayer(server, helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
            Connection connection = new Connection(PacketFlow.SERVERBOUND);
            channels.add(new EmbeddedChannel(connection));
            connection.setProtocol(ConnectionProtocol.PLAY);
            server.getPlayerList().placeNewPlayer(connection, player);
            online.add(player);
            return player;
        }

        void leave(ServerPlayer player) {
            if (online.remove(player)) player.server.getPlayerList().remove(player);
        }

        @Override public void close() {
            for (ServerPlayer player : List.copyOf(online)) leave(player);
            channels.forEach(EmbeddedChannel::finishAndReleaseAll);
        }
    }
}
