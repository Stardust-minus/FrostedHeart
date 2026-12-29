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

package com.teammoeg.frostedheart.events;

import com.teammoeg.chorda.dataholders.team.CTeamDataManager;
import com.teammoeg.chorda.events.ServerLevelDataSaveEvent;
import com.teammoeg.frostedheart.FHMain;
import com.teammoeg.frostedheart.clusterserver.AuthConfig;
import com.teammoeg.frostedheart.content.climate.thermal.runtime.minecraft.MinecraftThermalInput;
import com.teammoeg.frostedheart.mixin.forge.FakePlayerFactoryAccessor;
import com.teammoeg.frostedheart.mixin.minecraft.accessors.PlayerListAccessor;
import com.teammoeg.frostedheart.restarter.TssapProtocolHandler;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Events fired only on logical server side.
 *
 * It really can be part of FHCommonEvents, but this is just for organization.
 */
@Mod.EventBusSubscriber(modid = FHMain.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class FHServerEvents {
	@SubscribeEvent
	public static void serverLevelSave(final ServerLevelDataSaveEvent event) {
	}

	// Server Lifecycle Events
	/**
	 * Server about to start, config and datapack is loaded during this phase, fires
	 * before level loaded
	 */
	@SubscribeEvent
	public static void serverAboutToStart(final ServerAboutToStartEvent event) {
		if(FMLEnvironment.dist==Dist.DEDICATED_SERVER) {
			TssapProtocolHandler.serverPrepareUpdateReminder();
			AuthConfig.reload();
		}
	}

	/**
	 * Server starting, all things are loaded properly, canceling this event
	 * prevents server from start
	 */
	@SubscribeEvent
	public static void serverStarting(final ServerStartingEvent event) {

	}

	/**
	 * Server started. fires immediately after server starting.
	 */
	@SubscribeEvent
	public static void serverStarted(final ServerStartedEvent event) {
		MinecraftThermalInput.prepareGameplayProfiles();
		MinecraftThermalInput.bootstrapLoadedSources(event.getServer());
	}

	/**
	 * Server stopping, server thread is stopped and server tick is stopped, but
	 * nothing is done to stop the server Suitable for data saving
	 */
	@SubscribeEvent
	public static void serverStopping(final ServerStoppingEvent event) {

	}

	/**
	 * Server stopped, all data saved, suitable for resource cleanup.
	 */
	@SubscribeEvent
	public static void serverStopped(final ServerStoppedEvent event) {
		// Chorda closes persistence and clears the manager after draining frozen work.
		releaseFakePlayers(event.getServer());
	}

	/**
	 * Drops the static references that fake players leave behind, which otherwise keep the whole stopped server
	 * in memory each time a single-player world is closed.
	 * <p>
	 * Forge clears its fake players only when their own level unloads, and never does so for the simulated levels
	 * Supplementaries creates. Fake players also never log out, so their advancements stay in the vanilla criteria.
	 */
	private static void releaseFakePlayers(MinecraftServer server) {
		// A server that failed to start, for example because its port was taken, has no player list.
		if (server.getPlayerList() instanceof PlayerListAccessor players) {
			players.getAdvancements().values().forEach(PlayerAdvancements::stopListening);
		}
		FakePlayerFactoryAccessor.getFakePlayers().clear();
	}
}
