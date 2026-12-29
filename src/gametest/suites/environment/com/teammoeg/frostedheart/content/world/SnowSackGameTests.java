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
import com.teammoeg.frostedheart.bootstrap.common.FHItems;
import com.teammoeg.frostedheart.item.snowsack.SnowSackItem;
import com.teammoeg.frostedheart.item.snowsack.ui.SnowSackMenu;
import com.teammoeg.frostedheart.item.snowsack.ui.SnowSackMenuProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Snow stored in a sack plus loose snow must stay constant under every inventory click. */
@GameTestHolder("frostedheart_world_items")
@PrefixGameTestTemplate(false)
public final class SnowSackGameTests {
    private static final int SNOWBALL_SLOT = 0;
    private static final int SNOW_BLOCK_SLOT = 1;
    /** First main inventory slot of the sack menu; it maps to inventory index 9. */
    private static final int FIRST_INVENTORY_SLOT = 2;
    private static final int HOTBAR_START = 36;

    private SnowSackGameTests() {}

    private static ServerPlayer player(GameTestHelper h) {
        return new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "snow-sack"));
    }

    private static ItemStack sack(int snow) {
        ItemStack sack = new ItemStack(FHItems.snow_sack_small.get());
        SnowSackItem.setSnowAmount(sack, snow);
        return sack;
    }

    private static SnowSackMenu open(ServerPlayer player, int hotbar) {
        var menu = (SnowSackMenu) new SnowSackMenuProvider(player, HOTBAR_START + hotbar)
                .createMenu(1, player.getInventory(), player);
        player.containerMenu = menu;
        return menu;
    }

    /** Total snow owned by the player, in snowball units. */
    private static int snow(ServerPlayer player, AbstractContainerMenu menu) {
        int total = value(menu.getCarried());
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            total += value(player.getInventory().getItem(i));
        for (int i = InventoryMenu.CRAFT_SLOT_START; i < InventoryMenu.CRAFT_SLOT_END; i++)
            total += value(player.inventoryMenu.getSlot(i).getItem());
        return total;
    }

    private static int value(ItemStack stack) {
        return stack.getItem() instanceof SnowSackItem ? SnowSackItem.getSnowAmount(stack)
                : SnowSackItem.snowPerItem(stack.getItem()) * stack.getCount();
    }

    private static void drag(AbstractContainerMenu menu, ServerPlayer player, int type, int... slots) {
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(0, type), ClickType.QUICK_CRAFT, player);
        for (int slot : slots)
            menu.clicked(slot, AbstractContainerMenu.getQuickcraftMask(1, type), ClickType.QUICK_CRAFT, player);
        menu.clicked(-999, AbstractContainerMenu.getQuickcraftMask(2, type), ClickType.QUICK_CRAFT, player);
    }

    /** Dragging held snowballs across the snowball slot and an empty slot. */
    @GameTest(template = "phase0a_empty")
    public static void draggingOverTheSnowSlotsConservesSnow(GameTestHelper h) {
        for (int type = 0; type < 2; type++) {
            var player = player(h);
            player.getInventory().setItem(0, sack(100));
            var menu = open(player, 0);
            menu.setCarried(new ItemStack(Items.SNOWBALL, 4));
            int before = snow(player, menu);
            drag(menu, player, type, SNOWBALL_SLOT, FIRST_INVENTORY_SLOT);
            h.assertTrue(snow(player, menu) == before,
                    "drag type " + type + " changed snow from " + before + " to " + snow(player, menu));
        }
        h.succeed();
    }

    /** Right clicking the crafting result with a carried sack must pay the ingredients. */
    @GameTest(template = "phase0a_empty")
    public static void takingACraftingResultPaysIngredients(GameTestHelper h) {
        var player = player(h);
        var menu = player.inventoryMenu;
        for (int i = InventoryMenu.CRAFT_SLOT_START; i < InventoryMenu.CRAFT_SLOT_END; i++)
            menu.getSlot(i).set(new ItemStack(Items.SNOWBALL));
        menu.slotsChanged(menu.getCraftSlots());
        h.assertTrue(menu.getSlot(InventoryMenu.RESULT_SLOT).getItem().is(Items.SNOW_BLOCK), "fixture crafts a snow block");
        menu.setCarried(sack(0));
        menu.clicked(InventoryMenu.RESULT_SLOT, 1, ClickType.PICKUP, player);
        h.assertTrue(SnowSackItem.getSnowAmount(menu.getCarried()) == 4, "the sack takes the result");
        h.assertTrue(snow(player, menu) == 4, "four snowballs became " + snow(player, menu) + " snow");
        h.succeed();
    }

    /** The creative inventory replaces the stack object in the slot after the menu has been opened. */
    @GameTest(template = "phase0a_empty")
    public static void menuFollowsTheStackInTheSlot(GameTestHelper h) {
        var player = player(h);
        player.getInventory().setItem(0, sack(100));
        var menu = open(player, 0);
        player.inventoryMenu.getSlot(HOTBAR_START).setByPlayer(player.getInventory().getItem(0).copy());
        int before = snow(player, menu);
        menu.clicked(SNOW_BLOCK_SLOT, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().is(Items.SNOW_BLOCK), "snow blocks were taken");
        h.assertTrue(snow(player, menu) == before, "taking 25 blocks from 100 snow left " + snow(player, menu));
        menu.toggleAutoPickup();
        h.assertTrue(SnowSackItem.isAutoPickupEnabled(player.getInventory().getItem(0)), "the toggle reaches the owned sack");
        h.succeed();
    }

    /** Number keys address the hotbar directly and used to pull a locked sack out of its slot. */
    @GameTest(template = "phase0a_empty")
    public static void numberKeysCannotMoveTheOpenSack(GameTestHelper h) {
        var player = player(h);
        player.getInventory().setItem(0, sack(100));
        var menu = open(player, 0);
        menu.clicked(FIRST_INVENTORY_SLOT, 0, ClickType.SWAP, player);
        h.assertTrue(player.getInventory().getItem(0).getItem() instanceof SnowSackItem, "the open sack stays in its slot");
        menu.clicked(SNOWBALL_SLOT, 3, ClickType.SWAP, player);
        h.assertTrue(player.getInventory().getItem(3).getCount() == 16, "a number key still takes snowballs");
        h.assertTrue(snow(player, menu) == 100, "number keys conserve snow: " + snow(player, menu));
        h.succeed();
    }

    /** Ordinary clicks, shift clicks, dropping one item and collecting by double click. */
    @GameTest(template = "phase0a_empty")
    public static void ordinaryClicksConserveSnow(GameTestHelper h) {
        var player = player(h);
        player.getInventory().setItem(0, sack(1000));
        player.getInventory().setItem(9, new ItemStack(Items.SNOW_BLOCK, 64));
        player.getInventory().setItem(10, new ItemStack(Items.SNOWBALL, 3));
        var menu = open(player, 0);
        int before = snow(player, menu);
        menu.clicked(FIRST_INVENTORY_SLOT, 0, ClickType.QUICK_MOVE, player);
        h.assertTrue(menu.getSnowAmount() == 1024, "only the free 24 snow fits, stored " + menu.getSnowAmount());
        h.assertTrue(player.getInventory().getItem(9).getCount() == 58, "58 blocks remain");
        h.assertTrue(snow(player, menu) == before, "shift insert conserves snow");
        menu.clicked(SNOWBALL_SLOT, 0, ClickType.QUICK_MOVE, player);
        h.assertTrue(snow(player, menu) == before, "shift take conserves snow");
        menu.clicked(SNOWBALL_SLOT, 1, ClickType.PICKUP, player);
        menu.clicked(SNOWBALL_SLOT, 0, ClickType.PICKUP_ALL, player);
        h.assertTrue(snow(player, menu) == before, "split and double click conserve snow");
        menu.clicked(SNOW_BLOCK_SLOT, 0, ClickType.PICKUP, player);
        h.assertTrue(snow(player, menu) == before, "inserting held snowballs through the block slot conserves snow");
        h.succeed();
    }

    /** A second menu that only learns what the server menu sends, like the one behind the client's screen. */
    private static SnowSackMenu mirror(SnowSackMenu server, ServerPlayer viewer, int sackSlot) {
        var client = new SnowSackMenu(server.containerId, viewer.getInventory(), sackSlot);
        server.setSynchronizer(new ContainerSynchronizer() {
            @Override
            public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> slots, ItemStack carried, int[] data) {
                client.initializeContents(menu.getStateId(), slots.stream().map(ItemStack::copy).toList(), carried.copy());
                for (int i = 0; i < data.length; i++) client.setData(i, data[i]);
            }

            @Override
            public void sendSlotChange(AbstractContainerMenu menu, int slot, ItemStack stack) {
                client.setItem(slot, menu.getStateId(), stack.copy());
            }

            @Override
            public void sendCarriedChange(AbstractContainerMenu menu, ItemStack stack) {
                client.setCarried(stack.copy());
            }

            @Override
            public void sendDataChange(AbstractContainerMenu menu, int id, int value) {
                client.setData(id, value);
            }
        });
        return client;
    }

    private static void assertSameSnow(GameTestHelper h, String when, int snow, SnowSackMenu server, SnowSackMenu client) {
        String expected = snow + " snow, " + Math.min(16, snow) + " balls, " + Math.min(64, snow / 4) + " blocks";
        for (var menu : List.of(server, client)) {
            String shown = menu.getSnowAmount() + " snow, " + menu.getSlot(SNOWBALL_SLOT).getItem().getCount() + " balls, "
                    + menu.getSlot(SNOW_BLOCK_SLOT).getItem().getCount() + " blocks";
            h.assertTrue(shown.equals(expected) && SnowSackItem.getSnowAmount(menu.getSnowSack()) == snow,
                    when + ": " + (menu == client ? "client" : "server") + " shows " + shown + " and its sack holds "
                            + SnowSackItem.getSnowAmount(menu.getSnowSack()) + ", expected " + expected);
        }
    }

    /**
     * Auto pickup fills the sack while its screen is open. The offhand slot is not part of this menu, so its sack stack
     * never reaches the client; only the snow amount does.
     */
    @GameTest(template = "phase0a_empty")
    public static void clientMenuFollowsSnowPickedUpByTheServer(GameTestHelper h) {
        for (int sackSlot : new int[]{HOTBAR_START, InventoryMenu.SHIELD_SLOT}) {
            var player = player(h);
            var viewer = player(h);
            for (var owner : List.of(player, viewer)) {
                var sack = sack(0);
                SnowSackItem.setAutoPickup(sack, true);
                owner.inventoryMenu.getSlot(sackSlot).set(sack);
            }
            var server = (SnowSackMenu) new SnowSackMenuProvider(player, sackSlot).createMenu(1, player.getInventory(), player);
            player.containerMenu = server;
            var client = mirror(server, viewer, sackSlot);
            int snow = 0;
            for (var picked : List.of(new ItemStack(Items.SNOWBALL, 5), new ItemStack(Items.SNOWBALL, 10),
                    new ItemStack(Items.SNOW_BLOCK, 5), new ItemStack(Items.SNOW_BLOCK, 64), new ItemStack(Items.SNOWBALL, 1))) {
                snow += value(picked);
                var entity = new ItemEntity(h.getLevel(), player.getX(), player.getY(), player.getZ(), picked);
                MinecraftForge.EVENT_BUS.post(new EntityItemPickupEvent(player, entity));
                assertSameSnow(h, "slot " + sackSlot + " after picking up " + snow, snow, server, client);
            }
            // The client predicts the click on its own sack before the server answers.
            client.clicked(SNOWBALL_SLOT, 0, ClickType.PICKUP, viewer);
            server.clicked(SNOWBALL_SLOT, 0, ClickType.PICKUP, player);
            h.assertTrue(client.getCarried().is(Items.SNOWBALL) && client.getCarried().getCount() == 16,
                    "slot " + sackSlot + " predicted taking " + client.getCarried());
            server.broadcastChanges();
            assertSameSnow(h, "slot " + sackSlot + " after taking 16", snow - 16, server, client);
            h.assertTrue(ItemStack.matches(server.getCarried(), client.getCarried()), "both hold the same snowballs");
        }
        h.succeed();
    }

    /** Right clicking the open sack itself with loose snow, then the full resend a lagging client asks for. */
    @GameTest(template = "phase0a_empty")
    public static void insertingThroughTheLockedSlotUpdatesTheAmount(GameTestHelper h) {
        var player = player(h);
        var viewer = player(h);
        for (var owner : List.of(player, viewer)) owner.getInventory().setItem(0, sack(100));
        var server = open(player, 0);
        var client = mirror(server, viewer, HOTBAR_START);
        server.setCarried(new ItemStack(Items.SNOWBALL, 16));
        int openSackSlot = FIRST_INVENTORY_SLOT + 27;
        server.clicked(openSackSlot, 1, ClickType.PICKUP, player);
        h.assertTrue(server.getCarried().isEmpty(), "the open sack takes held snowballs");
        server.broadcastChanges();
        assertSameSnow(h, "after inserting 16", 116, server, client);
        server.broadcastFullState();
        assertSameSnow(h, "after a full resend", 116, server, client);
        h.succeed();
    }

    /** Placing a snow block costs four snow, and a claim or spawn protection can refuse it. */
    @GameTest(template = "phase0a_empty")
    public static void placingSnowRespectsPlaceEvents(GameTestHelper h) {
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(8, 3, 8));
        level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
        var player = player(h);
        player.moveTo(ground.getX() + 0.5, ground.getY() + 2.2, ground.getZ() + 0.5, 0, 90);
        var sack = sack(8);
        player.setItemInHand(InteractionHand.MAIN_HAND, sack);
        Consumer<BlockEvent.EntityPlaceEvent> refuse = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(refuse);
        try {
            sack.use(level, player, InteractionHand.MAIN_HAND);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(refuse);
        }
        h.assertTrue(level.getBlockState(ground.above()).isAir() && SnowSackItem.getSnowAmount(sack) == 8,
                "a refused placement changes nothing: " + level.getBlockState(ground.above()));
        sack.use(level, player, InteractionHand.MAIN_HAND);
        h.assertTrue(level.getBlockState(ground.above()).is(Blocks.SNOW_BLOCK) && SnowSackItem.getSnowAmount(sack) == 4,
                "an allowed placement costs four snow, left " + SnowSackItem.getSnowAmount(sack));
        h.succeed();
    }

    /** The 3x3x2 sweep stops when the tool breaks instead of clearing the rest without drops. */
    @GameTest(template = "phase0a_empty")
    public static void brokenShovelStopsClearing(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(8, 3, 8));
        for (var pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1)))
            level.setBlockAndUpdate(pos, Blocks.SNOW_BLOCK.defaultBlockState());
        var player = player(h);
        player.moveTo(center.getX() + 0.5, center.getY() + 1, center.getZ() + 2.5, 180, 45);
        var shovel = new ItemStack(FHItems.snow_shovel.get());
        shovel.setDamageValue(shovel.getMaxDamage() - 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        shovel.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(center), Direction.UP, center, false)));
        int left = 0;
        for (var pos : BlockPos.betweenClosed(center.offset(-1, 0, -1), center.offset(1, 0, 1)))
            if (level.getBlockState(pos).is(Blocks.SNOW_BLOCK)) left++;
        h.assertTrue(shovel.isEmpty() && left == 7, "two uses clear two blocks, " + left + " left");
        h.succeed();
    }

    /** A carried sack and a sack in a slot exchange loose snow in both directions. */
    @GameTest(template = "phase0a_empty")
    public static void sackAbsorbsLooseSnow(GameTestHelper h) {
        var player = player(h);
        var menu = player.inventoryMenu;
        player.getInventory().setItem(9, new ItemStack(Items.SNOW_BLOCK, 64));
        menu.setCarried(sack(1000));
        menu.clicked(9, 1, ClickType.PICKUP, player);
        h.assertTrue(SnowSackItem.getSnowAmount(menu.getCarried()) == 1024
                && player.getInventory().getItem(9).getCount() == 58, "a carried sack takes what fits");
        player.getInventory().setItem(10, sack(0));
        menu.setCarried(new ItemStack(Items.SNOWBALL, 16));
        menu.clicked(10, 1, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty()
                && SnowSackItem.getSnowAmount(player.getInventory().getItem(10)) == 16, "a sack in a slot takes held snow");
        var overflowing = sack(1024);
        SnowSackItem.setDeleteOverflow(overflowing, true);
        menu.setCarried(overflowing);
        menu.clicked(9, 1, ClickType.PICKUP, player);
        h.assertTrue(player.getInventory().getItem(9).isEmpty()
                && SnowSackItem.getSnowAmount(menu.getCarried()) == 1024, "delete overflow still discards the excess");
        h.succeed();
    }
}
