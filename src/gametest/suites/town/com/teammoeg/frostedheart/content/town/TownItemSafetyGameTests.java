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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.teammoeg.chorda.dataholders.team.AbstractTeam;
import com.teammoeg.chorda.dataholders.team.TeamDataHolder;
import com.teammoeg.chorda.dataholders.team.TeamsAPI;
import com.teammoeg.chorda.dataholders.team.TeamsAPIProvider;
import com.teammoeg.chorda.network.CMessage;
import com.teammoeg.frostedheart.FHNetwork;
import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.bootstrap.common.FHSpecialDataTypes;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.SimpleItemKey;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.WarehouseBlockEntity;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.WarehouseBuilding;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.WarehouseInterfaceBlockEntity;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.WarehouseInterfaceTarget;
import com.teammoeg.frostedheart.content.town.buildings.warehouse.WarehouseLevelEmitterBlockEntity;
import com.teammoeg.frostedheart.content.town.network.TownDemandPacket;
import com.teammoeg.frostedheart.content.town.network.TownItemLimitPacket;
import com.teammoeg.frostedheart.content.town.network.WarehouseInteractPacket;
import com.teammoeg.frostedheart.content.town.provider.TeamTownProvider;
import com.teammoeg.frostedheart.content.town.resident.Resident;
import com.teammoeg.frostedheart.content.town.resource.TeamTownResourceHolder;
import com.teammoeg.frostedheart.content.town.resource.TownDemand;
import com.teammoeg.frostedheart.content.town.resource.VirtualResourceType;
import com.teammoeg.frostedheart.content.trade.FHVillagerData;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.network.NetworkDirection;

/**
 * 玩家实际操作下的物品守恒与设置保存：界面点击、关闭界面、模组物品被移除后的存档、区块卸载后的城镇设备。
 * <p>
 * Item conservation and saved settings under real player actions: clicks, closing a screen, saves whose items are gone,
 * and town devices whose chunk has unloaded.
 */
@GameTestHolder("frostedheart_town_items")
@PrefixGameTestTemplate(false)
public final class TownItemSafetyGameTests {
    private TownItemSafetyGameTests() {}

    /** Runs a client message through the server's own custom payload handling. */
    private static void send(ServerPlayer player, CMessage message) {
        player.connection.handleCustomPayload((ServerboundCustomPayloadPacket) FHNetwork.INSTANCE.get()
                .toVanillaPacket(message, NetworkDirection.PLAY_TO_SERVER));
    }

    private static int held(ServerPlayer player, Item item) {
        ItemStack carried = player.containerMenu.getCarried();
        return player.getInventory().countItem(item) + (carried.is(item) ? carried.getCount() : 0);
    }

    /** With latency the second click leaves the client before it knows about the first stack on the cursor. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 100)
    public static void clickingWarehouseStockTwiceKeepsTheCarriedStack(GameTestHelper helper) {
        try (var session = new TownViewSyncGameTests.Session(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)), null)) {
            TeamTownResourceHolder stock = session.data.resources;
            try (var tx = stock.openTransaction()) {
                stock.insert(new ItemStack(Items.IRON_INGOT), 200, false, true);
                tx.commit();
            }
            ItemStack iron = new ItemStack(Items.IRON_INGOT);
            var click = new WarehouseInteractPacket(WarehouseInteractPacket.Action.EXTRACT, false, 0, iron);
            send(session.second, click);
            helper.assertTrue(held(session.second, Items.IRON_INGOT) == 64, "one click takes one stack");
            send(session.second, click);
            double total = stock.get(iron) + held(session.second, Items.IRON_INGOT);
            helper.assertTrue(total == 200, "a second click must not destroy the carried stack, " + total + " of 200 left");
            send(session.second, new WarehouseInteractPacket(WarehouseInteractPacket.Action.INSERT, false, 0, ItemStack.EMPTY));
            helper.assertTrue(stock.get(iron) == 200 && held(session.second, Items.IRON_INGOT) == 0,
                    "the carried stack still goes back into the warehouse");
        }
        helper.succeed();
    }

    /** Vanilla returns the cursor stack when a menu closes; a menu that replaces {@code removed} has to do the same. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 100)
    public static void closingATradeReturnsTheStackOnTheCursor(GameTestHelper helper) {
        try (var session = new TownViewSyncGameTests.Session(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)), null)) {
            ServerPlayer player = session.second;
            player.getInventory().clearContent();
            player.containerMenu = new FHVillagerData(null).createMenu(7, player.getInventory(), player);
            player.containerMenu.setCarried(new ItemStack(Items.IRON_INGOT, 32));
            player.doCloseContainer();
            helper.assertTrue(held(player, Items.IRON_INGOT) == 32,
                    "closing the trade screen must return the carried stack, got " + held(player, Items.IRON_INGOT));
        }
        helper.succeed();
    }

    /** Priorities and limits are the whole edit: nothing else in the town changes before the player quits. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 100)
    public static void warehouseRulesAloneMakeTheTownWorthSaving(GameTestHelper helper) {
        try (var session = new TownViewSyncGameTests.Session(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)), null)) {
            var server = helper.getLevel().getServer();
            var record = session.holder.recordState();
            server.saveAllChunks(true, true, true);
            helper.assertTrue(!record.isDirty(), "the fixture starts saved");
            var coal = BuiltInRegistries.ITEM.getKey(Items.COAL);
            send(session.second, new TownDemandPacket(TownDemand.FUEL, Optional.of(List.of(coal))));
            helper.assertTrue(session.data.resources.demands.order(TownDemand.FUEL).isPresent(), "the priority is applied");
            helper.assertTrue(record.isDirty(), "a changed fuel priority must be saved");
            server.saveAllChunks(true, true, true);
            helper.assertTrue(!record.isDirty(), "the priority is on disk");
            send(session.second, new TownItemLimitPacket(coal, 500, false));
            helper.assertTrue(session.data.resources.itemLimits().get(coal).maximum() == 500, "the limit is applied");
            helper.assertTrue(record.isDirty(), "a changed item limit must be saved");
            server.saveAllChunks(true, true, true);
            // A rolled back change leaves nothing to save.
            try (var tx = session.data.resources.openTransaction()) {
                session.data.resources.configureLimit(coal, 3, false);
            }
            helper.assertTrue(session.data.resources.itemLimits().get(coal).maximum() == 500 && !record.isDirty(),
                    "a rolled back limit is neither kept nor saved");
        }
        helper.succeed();
    }

    /** A pack update can remove items a town still stores; everything else in the warehouse has to survive that. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void stockSurvivesItemsThatNoLongerExist(GameTestHelper helper) {
        TeamTownData town = new TeamTownData((com.teammoeg.chorda.dataholders.SpecialDataHolder) null);
        ItemStack iron = new ItemStack(Items.IRON_INGOT), bread = new ItemStack(Items.BREAD), coal = new ItemStack(Items.COAL);
        try (var tx = town.resources.openTransaction()) {
            town.resources.insert(VirtualResourceType.MAX_CAPACITY.generateAttribute(0), 1000);
            town.resources.insert(iron, 64, false, true);
            town.resources.insert(bread, 20, false, true);
            town.resources.insert(coal, 7, false, true);
            tx.commit();
        }
        CompoundTag saved = encode(town);
        rename(saved, "minecraft:bread", "frostedheart:removed_item_a");
        rename(saved, "minecraft:coal", "frostedheart:removed_item_b");

        TeamTownData loaded = decode(saved);
        helper.assertTrue(loaded.resources.get(iron) == 64,
                "items that still exist must stay, got " + loaded.resources.get(iron) + " iron");
        helper.assertTrue(loaded.resources.getAllItems().size() == 1, "missing items must not turn into something else");
        helper.assertTrue(loaded.resources.getOccupiedCapacity() == 64,
                "missing items must not hold warehouse space, occupied " + loaded.resources.getOccupiedCapacity());
        helper.assertTrue(loaded.resources.getCapacityLeft() == 936, "the warehouse size survives");

        CompoundTag again = encode(loaded);
        helper.assertTrue(again.toString().contains("removed_item_a") && again.toString().contains("removed_item_b"),
                "the entries of missing items must be written back");
        rename(again, "frostedheart:removed_item_a", "minecraft:bread");
        rename(again, "frostedheart:removed_item_b", "minecraft:coal");
        TeamTownData restored = decode(again);
        helper.assertTrue(restored.resources.get(iron) == 64 && restored.resources.get(bread) == 20
                        && restored.resources.get(coal) == 7 && restored.resources.getOccupiedCapacity() == 91,
                "items that come back must be in the warehouse again and take their space");
        helper.succeed();
    }

    /** Saves from before the unified stock map come from the packs most likely to have lost items since. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void oldStockLayoutSurvivesItemsThatNoLongerExist(GameTestHelper helper) throws Exception {
        CompoundTag old = net.minecraft.nbt.TagParser.parseTag("""
                {itemResources:[{itemStack:{itemStack:{id:"minecraft:coal",Count:1b}},amount:3.0d},
                  {itemStack:{itemStack:{id:"frostedheart:removed_item_a",Count:1b}},amount:5.0d},
                  {itemStack:{itemStack:{id:"frostedheart:removed_item_b",Count:1b}},amount:6.0d}],
                 virtualResources:[{virtualKey:{type:"max_capacity"},amount:20.0d}],occupiedCapacity:14.0d}
                """);
        ItemStack coal = new ItemStack(Items.COAL), bread = new ItemStack(Items.BREAD);
        TeamTownResourceHolder stock = TeamTownResourceHolder.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow(false, message -> {});
        helper.assertTrue(stock.get(coal) == 3 && stock.getAllItems().size() == 1 && stock.getCapacityLeft() == 17,
                "the readable old stock stays, got " + stock.getAllItems() + " with " + stock.getCapacityLeft() + " left");
        for (int save = 0; save < 2; save++) {
            CompoundTag again = (CompoundTag) TeamTownResourceHolder.CODEC.encodeStart(NbtOps.INSTANCE, stock).getOrThrow(false, message -> {});
            helper.assertTrue(again.toString().contains("removed_item_a") && again.toString().contains("removed_item_b"),
                    "missing items are written back on save " + save);
            if (save == 1) rename(again, "frostedheart:removed_item_a", "minecraft:bread");
            stock = TeamTownResourceHolder.CODEC.parse(NbtOps.INSTANCE, again).getOrThrow(false, message -> {});
        }
        helper.assertTrue(stock.get(coal) == 3 && stock.get(bread) == 5 && stock.getCapacityLeft() == 12,
                "a returning item joins the migrated stock exactly once");
        helper.succeed();
    }

    private static CompoundTag encode(TeamTownData town) {
        return (CompoundTag) TeamTownData.CODEC.encodeStart(NbtOps.INSTANCE, town).getOrThrow(false, message -> {});
    }

    private static TeamTownData decode(CompoundTag tag) {
        return TeamTownData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow(false, message -> {});
    }

    private static void rename(Tag tag, String from, String to) {
        if (tag instanceof ListTag list) list.forEach(entry -> rename(entry, from, to));
        else if (tag instanceof CompoundTag compound) for (String key : List.copyOf(compound.getAllKeys())) {
            if (compound.contains(key, Tag.TAG_STRING) && compound.getString(key).equals(from)) compound.putString(key, to);
            else rename(compound.get(key), from, to);
        }
    }

    /** Deployers and similar machines place blocks through a player that belongs to no team. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void townBlocksPlacedWithoutATeamStayUnbound(GameTestHelper helper) {
        var level = helper.getLevel();
        FakePlayer machine = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "[TownMachine]"));
        TeamsAPIProvider previous = TeamsAPI.getAPI();
        try {
            TeamsAPI.register(new TeamsAPIProvider() {
                public AbstractTeam getTeamByPlayer(ServerPlayer player) {
                    return player == machine ? null : previous.getTeamByPlayer(player);
                }
                public AbstractTeam getTeamByUuid(UUID id) { return previous.getTeamByUuid(id); }
                public String getProviderName() { return "town-machine-test"; }
            });
            for (Block block : List.of(FHBlocks.HOUSE.get(), FHBlocks.MINE.get(), FHBlocks.WAREHOUSE.get(),
                    FHBlocks.WAREHOUSE_INTERFACE.get(), FHBlocks.WAREHOUSE_LEVEL_EMITTER.get())) {
                BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
                level.setBlockAndUpdate(pos, block.defaultBlockState());
                block.setPlacedBy(level, pos, level.getBlockState(pos), machine, new ItemStack(block));
                helper.assertTrue(level.getBlockState(pos).is(block), "the block is placed");
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        } finally {
            TeamsAPI.register(previous);
        }
        helper.succeed();
    }

    /** Town stock keeps changing while nobody is near a warehouse device; that must not bring its chunk back. */
    @GameTest(template = "phase0a_empty", batch = "town_device_unload", timeoutTicks = 1800)
    public static void unloadedWarehouseDevicesLetGoOfTheTown(GameTestHelper helper) {
        var level = helper.getLevel();
        TeamDataHolder holder = TownBuildingGameTests.newTeam(helper, "device-unload");
        TeamTownData town = holder.getData(FHSpecialDataTypes.TOWN_DATA);
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        TownBuildingGameTests.buildEnclosedRoom(helper, origin);
        var core = (WarehouseBlockEntity) TownBuildingGameTests.placeCore(helper, holder, origin.offset(3, 0, 3), FHBlocks.WAREHOUSE.get());
        WarehouseBuilding warehouse = core.getBuilding().orElseThrow();
        core.refresh_safe(warehouse);
        warehouse.setConnectivityWorkable(true);
        town.prepareView(level, holder);

        BlockPos emitterPos = new BlockPos(12008, 90, 12008), interfacePos = emitterPos.east(3);
        ChunkPos chunk = new ChunkPos(emitterPos);
        level.setChunkForced(chunk.x, chunk.z, true);
        var emitter = (WarehouseLevelEmitterBlockEntity) device(helper, holder, emitterPos, FHBlocks.WAREHOUSE_LEVEL_EMITTER.get());
        var stockInterface = (WarehouseInterfaceBlockEntity) device(helper, holder, interfacePos, FHBlocks.WAREHOUSE_INTERFACE.get());
        SimpleItemKey iron = new SimpleItemKey(Items.IRON_INGOT, null);
        emitter.setFilter(iron);
        stockInterface.setTarget(0, WarehouseInterfaceTarget.fromStack(new ItemStack(Items.IRON_INGOT, 16)));
        helper.assertTrue(town.resources.exactIndex.getOrDefault(iron, java.util.Set.of()).size() == 2,
                "both devices watch the town stock while loaded");

        helper.startSequence()
                .thenIdle(5)
                .thenExecute(() -> level.setChunkForced(chunk.x, chunk.z, false))
                // The chunk stops being served a few ticks before its block entities are released.
                .thenWaitUntil(() -> helper.assertTrue(unloaded(helper, chunk) && emitter.isRemoved() && stockInterface.isRemoved(),
                        "wait for the device chunk to unload"))
                .thenExecute(() -> {
                    try (var tx = town.resources.openTransaction()) {
                        town.resources.insert(new ItemStack(Items.IRON_INGOT), 40, false, true);
                        tx.commit();
                    }
                    helper.assertTrue(unloaded(helper, chunk), "a stock change must not load the emitter's chunk");
                    warehouse.setCapacity(warehouse.getCapacity() + 100);
                    town.prepareView(level, holder);
                    helper.assertTrue(unloaded(helper, chunk), "a warehouse change must not load the devices' chunk");
                    helper.assertTrue(town.resources.exactIndex.isEmpty(), "unloaded devices must stop watching the stock");
                    level.setChunkForced(chunk.x, chunk.z, true);
                })
                .thenWaitUntil(() -> helper.assertTrue(!unloaded(helper, chunk)
                                && level.getBlockEntity(emitterPos) instanceof WarehouseLevelEmitterBlockEntity back
                                && back != emitter && back.isEmitterOn() && back.getLastKnownStock() == 40,
                        "the reloaded emitter reads the current stock"))
                .thenExecute(() -> {
                    helper.assertTrue(town.resources.exactIndex.getOrDefault(iron, java.util.Set.of()).size() == 2,
                            "only the reloaded devices watch the stock");
                    level.setBlockAndUpdate(emitterPos, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(interfacePos, Blocks.AIR.defaultBlockState());
                    level.setChunkForced(chunk.x, chunk.z, false);
                    holder.removeData(FHSpecialDataTypes.TOWN_DATA);
                })
                .thenSucceed();
    }

    /** Adding a storage rack and moving items can fall into one tick; the stock notice then arrives before the new size. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 100)
    public static void stockNoticesSurviveAWarehouseChangeInTheSameTick(GameTestHelper helper) {
        var level = helper.getLevel();
        TeamDataHolder holder = TownBuildingGameTests.newTeam(helper, "same-tick-capacity");
        TeamTownData town = holder.getData(FHSpecialDataTypes.TOWN_DATA);
        BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        TownBuildingGameTests.buildEnclosedRoom(helper, origin);
        var core = (WarehouseBlockEntity) TownBuildingGameTests.placeCore(helper, holder, origin.offset(3, 0, 3), FHBlocks.WAREHOUSE.get());
        WarehouseBuilding warehouse = core.getBuilding().orElseThrow();
        core.refresh_safe(warehouse);
        warehouse.setConnectivityWorkable(true);
        town.prepareView(level, holder);
        var emitter = (WarehouseLevelEmitterBlockEntity) device(helper, holder, origin.offset(3, 5, 3), FHBlocks.WAREHOUSE_LEVEL_EMITTER.get());
        emitter.setFilter(new SimpleItemKey(Items.IRON_INGOT, null));
        town.needsRuntimeRepair = false;
        double capacity = warehouse.getCapacity() + 512;
        warehouse.setCapacity(capacity);
        try (var tx = town.resources.openTransaction()) {
            town.resources.insert(new ItemStack(Items.IRON_INGOT), 5, false, true);
            tx.commit();
        }
        helper.assertTrue(emitter.isEmitterOn() && emitter.getLastKnownStock() == 5, "the emitter hears about the delivery");
        helper.assertTrue(!town.needsRuntimeRepair, "an ordinary delivery must not leave the town needing repair");
        town.prepareView(level, holder);
        helper.assertTrue(town.resources.get(VirtualResourceType.MAX_CAPACITY.generateAttribute(0)) == capacity,
                "the new warehouse size arrives with the next town update");
        holder.removeData(FHSpecialDataTypes.TOWN_DATA);
        helper.succeed();
    }

    /** Every room change rebinds the town; the residents a player is looking at must not disappear for that. */
    @GameTest(template = "phase0a_empty", batch = "town_resident_rebind", timeoutTicks = 600)
    public static void rebindingTheTownKeepsVisibleResidents(GameTestHelper helper) {
        var level = helper.getLevel();
        var session = new TownViewSyncGameTests.Session(level, helper.absolutePos(new BlockPos(2, 2, 2)), null);
        try {
            Resident resident = new Resident("Visible", "Resident", UUID.randomUUID());
            helper.assertTrue(session.data.createTeamTown().addResident(resident), "the house takes a resident");
            var sync = com.teammoeg.frostedheart.content.town.citizen.sim.CitizenSimScheduler.get(level).sync;
            // Waiting for the first road scan as well leaves no unfinished scan to slow down the next batch.
            helper.startSequence().thenWaitUntil(() -> helper.assertTrue(resident.getSimId() > 0
                            && sync.isTracked(session.second, resident.getSimId())
                            && session.scanWorks(session.housePos, session.warehousePos), "wait until the player sees the resident"))
                    .thenExecute(() -> session.data.needsRuntimeRepair = true)
                    .thenExecuteFor(30, () -> {
                        if (!sync.isTracked(session.second, resident.getSimId())) {
                            session.close();
                            helper.fail("the resident disappeared while the town was rebound");
                        }
                    })
                    .thenExecute(() -> {
                        helper.assertTrue(!session.data.needsRuntimeRepair, "the town was rebound");
                        session.close();
                    }).thenSucceed();
        } catch (RuntimeException | Error failure) { session.close(); throw failure; }
    }

    private static boolean unloaded(GameTestHelper helper, ChunkPos chunk) {
        return helper.getLevel().getChunkSource().getChunkNow(chunk.x, chunk.z) == null;
    }

    /** Places a warehouse device already owned by the team, as a saved one is after loading. */
    private static BlockEntity device(GameTestHelper helper, TeamDataHolder holder, BlockPos pos, Block block) {
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        BlockEntity device = helper.getLevel().getBlockEntity(pos);
        CompoundTag owned = device.saveWithoutMetadata();
        owned.put("townProvider", new TeamTownProvider(holder.getId()).toNBT());
        device.load(owned);
        device.onLoad();
        return device;
    }
}
