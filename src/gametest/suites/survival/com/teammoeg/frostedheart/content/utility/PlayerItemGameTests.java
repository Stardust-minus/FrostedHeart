/* Copyright (c) 2026 TeamMoeg */
package com.teammoeg.frostedheart.content.utility;

import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.bootstrap.common.FHItems;
import com.teammoeg.frostedheart.bootstrap.reference.FHTags;
import com.teammoeg.frostedheart.content.TestPlayer;
import com.teammoeg.frostedheart.content.utility.gunpowderbarrel.GunpowderBarrelBlock;
import com.teammoeg.frostedheart.content.utility.gunpowderbarrel.GunpowderBarrelBlockEntity;
import com.teammoeg.frostedheart.content.utility.gunpowderbarrel.GunpowderBarrelEntity;
import com.teammoeg.frostedheart.content.utility.handstoves.CoalHandStove;
import com.teammoeg.frostedheart.content.utility.handstoves.FuelingRecipe;
import com.teammoeg.frostedheart.content.utility.oredetect.CoreSpade;
import com.teammoeg.frostedheart.content.utility.oredetect.ProspectorPick;
import com.teammoeg.frostedheart.content.utility.recipe.ModifyDamageRecipe;
import com.teammoeg.frostedheart.content.water.capability.WaterLevelCapability;
import com.teammoeg.frostedheart.gametest.thermal.BiomeFill;
import com.teammoeg.frostedheart.infrastructure.config.FHConfig;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Player tools must not eat unrelated items, contents or their own last use. */
@GameTestHolder("frostedheart_player_items")
@PrefixGameTestTemplate(false)
public final class PlayerItemGameTests {
    private static final BlockPos CENTER = new BlockPos(3, 3, 3);

    private PlayerItemGameTests() {
    }

    /** Coal stick, charcoal stick and stove together used to match one fuel recipe and swallow the other stick. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void refuellingRejectsUnrelatedItems(GameTestHelper helper) {
        ItemStack stove = new ItemStack(FHItems.hand_stove.get());
        ItemStack coal = new ItemStack(FHItems.coal_stick.get());
        ItemStack charcoal = new ItemStack(FHItems.charcoal_stick.get());
        ItemStack fuelled = craft(helper, coal, stove);
        helper.assertTrue(fuelled.getItem() instanceof CoalHandStove && CoalHandStove.getFuelAmount(fuelled) == 400,
                "one stick still refuels the stove: " + fuelled);
        for (ItemStack[] grid : new ItemStack[][] {{charcoal, coal, stove}, {coal, charcoal, stove},
                {new ItemStack(Items.DIAMOND), coal, stove}, {coal, stove, new ItemStack(Items.DIAMOND)}}) {
            helper.assertTrue(craft(helper, grid).isEmpty(), "would consume an unrelated item: " + List.of(grid));
        }

        var refill = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(ModifyDamageRecipe.class::isInstance).map(ModifyDamageRecipe.class::cast).findFirst().orElseThrow();
        ItemStack pen = refill.tool.getItems()[0].copy();
        pen.setDamageValue(refill.modify);
        ItemStack ink = refill.repair.getItems()[0].copy();
        helper.assertTrue(refill.matches(grid(ink, pen), helper.getLevel()), "the refill itself still works");
        helper.assertTrue(!refill.matches(grid(new ItemStack(Items.DIAMOND), ink, pen), helper.getLevel()),
                "the refill would consume an unrelated item");
        helper.succeed();
    }

    /** Drops are read from the block entity, which no longer exists once the block is removed. */
    @GameTest(template = "phase0a_empty", batch = "player_items_blast", timeoutTicks = 40)
    public static void gunpowderBarrelKeepsStoredContents(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos center = helper.absolutePos(CENTER);
        helper.setBlock(CENTER.east(), Blocks.SHULKER_BOX);
        ((ShulkerBoxBlockEntity) level.getBlockEntity(center.east())).setItem(0, new ItemStack(Items.DIAMOND, 5));
        helper.setBlock(CENTER.west(), Blocks.CHEST);
        ((net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(center.west()))
                .setItem(0, new ItemStack(Items.EMERALD, 7));
        GunpowderBarrelBlock.explode(level, center, 1, 0, true, false, null);
        helper.assertBlockPresent(Blocks.AIR, CENTER.east());
        List<ItemStack> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(6)).stream()
                .map(ItemEntity::getItem).toList();
        int emeralds = drops.stream().filter(s -> s.is(Items.EMERALD)).mapToInt(ItemStack::getCount).sum();
        List<ItemStack> boxes = drops.stream().filter(s -> s.is(Items.SHULKER_BOX)).toList();
        level.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(6)).forEach(ItemEntity::discard);
        helper.assertTrue(emeralds == 7, "the chest scatters its contents once, found " + emeralds);
        helper.assertTrue(boxes.size() == 1, "one shulker box drops, found " + boxes.size());
        var tag = BlockItem.getBlockEntityData(boxes.get(0));
        helper.assertTrue(tag != null && tag.getList("Items", 10).size() == 1
                && ItemStack.of(tag.getList("Items", 10).getCompound(0)).getCount() == 5,
                "the shulker box keeps its 5 diamonds, found " + tag);
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", batch = "player_items_barrel", timeoutTicks = 40)
    public static void barrelRemembersItsFuseAndFallsWithoutAnOwner(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos pos = helper.absolutePos(CENTER);
        helper.setBlock(CENTER, FHBlocks.GUNPOWDER_BARREL.get());
        var barrel = (GunpowderBarrelBlockEntity) level.getBlockEntity(pos);
        barrel.lit();
        for (int i = 0; i < 40; i++) barrel.tick();
        var reloaded = new GunpowderBarrelBlockEntity(pos, barrel.getBlockState());
        reloaded.load(barrel.saveWithoutMetadata());
        helper.assertTrue(reloaded.isLit() && reloaded.getLitTime() == barrel.getLitTime() && barrel.getLitTime() >= 40,
                "fuse after reload " + reloaded.getLitTime() + ", before " + barrel.getLitTime());
        // A barrel put down by a schematic or a command has no owner.
        var falling = GunpowderBarrelEntity.vanillaFall(level, pos, barrel.getBlockState());
        helper.setBlock(CENTER, FHBlocks.GUNPOWDER_BARREL.get());
        FHBlocks.GUNPOWDER_BARREL.get().onLand(level, pos, falling.getBlockState(), Blocks.AIR.defaultBlockState(), falling);
        falling.discard();
        helper.assertBlockPresent(Blocks.AIR, CENTER);
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", batch = "player_items_water", timeoutTicks = 40)
    public static void cannedFoodStopsAtZeroWater(GameTestHelper helper) {
        try (TestPlayer fixture = new TestPlayer(helper, CENTER)) {
            var water = WaterLevelCapability.getCapability(fixture.player).orElseThrow(IllegalStateException::new);
            water.setWaterLevel(4);
            water.setWaterSaturationLevel(3);
            eat(fixture.player, new ItemStack(FHItems.military_rations.get()));
            helper.assertTrue(water.getWaterLevel() == 0 && water.getWaterSaturationLevel() == 0,
                    "water " + water.getWaterLevel() + ", saturation " + water.getWaterSaturationLevel());
        }
        helper.succeed();
    }

    /** weaknessEffectAmplifier = -1 is the documented way to turn these effects off. */
    @GameTest(template = "phase0a_empty", batch = "player_items_water", timeoutTicks = 40)
    public static void thirstEffectsCanBeTurnedOff(GameTestHelper helper) {
        var config = FHConfig.SERVER.NUTRITION.weaknessEffectAmplifier;
        int original = config.get();
        try (TestPlayer fixture = new TestPlayer(helper, CENTER)) {
            var water = WaterLevelCapability.getCapability(fixture.player).orElseThrow(IllegalStateException::new);
            water.setWaterLevel(3);
            water.setWaterSaturationLevel(0);
            helper.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            config.set(-1);
            water.punishment(fixture.player);
            helper.assertTrue(!fixture.player.hasEffect(MobEffects.WEAKNESS)
                    && !fixture.player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "disabled effects were applied");
            config.set(original);
            water.punishment(fixture.player);
            helper.assertTrue(fixture.player.hasEffect(MobEffects.WEAKNESS)
                    && fixture.player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "enabled effects were not applied");
        } finally {
            config.set(original);
        }
        helper.succeed();
    }

    /** The tool is gone after its last use, so its range has to be read before it is damaged. */
    @GameTest(template = "phase0a_empty", batch = "player_items_tools", timeoutTicks = 40)
    public static void prospectingToolsFinishTheirLastUse(GameTestHelper helper) {
        helper.setBlock(CENTER, Blocks.STONE);
        BlockPos pos = helper.absolutePos(CENTER);
        for (var item : new net.minecraft.world.item.Item[] {FHItems.copper_core_spade.get(),
                FHItems.copper_geologists_hammer.get(), FHItems.copper_pro_pick.get()}) {
            try (Listener listener = new Listener(helper)) {
                ItemStack tool = new ItemStack(item);
                tool.setDamageValue(tool.getMaxDamage() - 1);
                listener.player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                use(listener.player, tool, pos);
                helper.assertTrue(tool.isEmpty(), item + " should break on this use");
                helper.assertTrue(!listener.messages.isEmpty(), item + " gave no reading on its last use");
            }
        }
        helper.succeed();
    }

    /**
     * The world continues below height 0, where the scan used to have no depth left.
     *
     * <p>The mod ships empty cave tags for the pack to fill, so the test binds one for its duration.</p>
     */
    @GameTest(template = "phase0a_empty", batch = "player_items_tools", timeoutTicks = 40)
    public static void coreSpadeReadsBelowHeightZero(GameTestHelper helper) throws ReflectiveOperationException {
        var level = helper.getLevel();
        var biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.DRIPSTONE_CAVES);
        var bindTags = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
        bindTags.setAccessible(true);
        var tags = biome.tags().toList();
        BlockPos base = helper.absolutePos(CENTER);
        long found;
        try (Listener listener = new Listener(helper); BiomeFill ignored = BiomeFill.around(level, base, Biomes.DRIPSTONE_CAVES)) {
            bindTags.invoke(biome, Stream.concat(tags.stream(), Stream.of(FHTags.Biomes.IS_CAVE.tag)).toList());
            for (int i = 0; i < 20; i++) {
                CoreSpade.doProspect(listener.player, level, base.offset(i % 5, -20 - base.getY(), i / 5),
                        new ItemStack(FHItems.copper_core_spade.get()), InteractionHand.MAIN_HAND);
            }
            found = listener.messages.stream().filter(message -> message.toString().contains("dripstone_caves")).count();
        } finally {
            bindTags.invoke(biome, tags);
        }
        // A small share of readings misses on purpose.
        helper.assertTrue(found >= 12, "only " + found + " of 20 readings inside a cave biome found it");
        helper.succeed();
    }

    /** With two ores around, both have to show up over many spots instead of always the same one. */
    @GameTest(template = "phase0a_empty", batch = "player_items_tools", timeoutTicks = 40)
    public static void prospectorPickReportsEveryOre(GameTestHelper helper) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            helper.setBlock(new BlockPos(x, 1, z), Blocks.COAL_ORE);
            helper.setBlock(new BlockPos(x, 2, z), Blocks.IRON_ORE);
        }
        helper.assertTrue(Blocks.COAL_ORE.defaultBlockState().is(FHTags.Blocks.ORES.tag), "coal ore counts as an ore");
        Set<String> found = new HashSet<>();
        try (Listener listener = new Listener(helper)) {
            for (int x = 3; x < 7; x++) for (int y = 3; y < 7; y++) for (int z = 3; z < 7; z++) {
                BlockPos pos = new BlockPos(x, y, z);
                helper.setBlock(pos, Blocks.STONE);
                ItemStack pick = new ItemStack(FHItems.copper_pro_pick.get());
                ProspectorPick.doProspect(listener.player, helper.getLevel(), helper.absolutePos(pos), pick, InteractionHand.MAIN_HAND);
                helper.setBlock(pos, Blocks.AIR);
            }
            for (Component message : listener.messages) {
                String text = message.toString();
                if (text.contains("coal_ore")) found.add("coal");
                if (text.contains("iron_ore")) found.add("iron");
            }
        }
        helper.assertTrue(found.size() == 2, "64 readings next to 9 coal and 9 iron ore only reported " + found);
        helper.succeed();
    }

    /** Tools and important items are held back on death and return on respawn; the rest is dropped. */
    @GameTest(template = "phase0a_empty", batch = "player_items_death", timeoutTicks = 40)
    public static void importantItemsInTheBackpackSurviveDeath(GameTestHelper helper) {
        try (TestPlayer fixture = new TestPlayer(helper, CENTER)) {
            ServerPlayer old = fixture.player;
            old.getInventory().clearContent();
            old.getInventory().setItem(0, new ItemStack(Items.IRON_SWORD));
            old.getInventory().setItem(20, new ItemStack(Items.NETHER_STAR, 3));
            old.getInventory().setItem(21, new ItemStack(Items.DIRT, 5));
            old.setHealth(0);
            old.die(old.damageSources().genericKill());
            fixture.player = old.server.getPlayerList().respawn(old, false);
            var inventory = fixture.player.getInventory();
            helper.assertTrue(inventory.countItem(Items.IRON_SWORD) == 1 && inventory.countItem(Items.NETHER_STAR) == 3
                    && inventory.countItem(Items.DIRT) == 0, "after respawn: " + inventory.items);
        }
        helper.getEntities(net.minecraft.world.entity.EntityType.ITEM, CENTER, 8).forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    /** The client builds a new player on respawn and on travel, so thirst must be sent after that packet. */
    @GameTest(template = "phase0a_empty", batch = "player_items_death", timeoutTicks = 40)
    public static void thirstIsSentAfterTheClientReplacesItsPlayer(GameTestHelper helper) {
        try (TestPlayer fixture = new TestPlayer(helper, CENTER)) {
            var water = WaterLevelCapability.getCapability(fixture.player).orElseThrow(IllegalStateException::new);
            water.setWaterLevel(7);
            water.setWaterSaturationLevel(0);
            water.setWaterExhaustionLevel(1.25F);
            fixture.drain();
            // Returning from the End keeps everything, so the client must not fall back to full water.
            fixture.player = fixture.player.server.getPlayerList().respawn(fixture.player, true);
            helper.assertTrue(waterSentAfterRespawn(fixture.drain()), "no thirst update followed the respawn packet");
            net.minecraftforge.event.ForgeEventFactory.firePlayerChangedDimensionEvent(fixture.player,
                    net.minecraft.world.level.Level.NETHER, net.minecraft.world.level.Level.OVERWORLD);
            helper.assertTrue(fixture.drain().stream().anyMatch(PlayerItemGameTests::isWaterUpdate),
                    "no thirst update followed the dimension change");
        }
        helper.succeed();
    }

    private static boolean waterSentAfterRespawn(List<Object> packets) {
        int respawn = -1;
        for (int i = 0; i < packets.size(); i++)
            if (packets.get(i) instanceof net.minecraft.network.protocol.game.ClientboundRespawnPacket) respawn = i;
        return respawn >= 0 && packets.subList(respawn, packets.size()).stream().anyMatch(PlayerItemGameTests::isWaterUpdate);
    }

    /** One id byte followed by level 7, saturation 0 and exhaustion 1.25. */
    private static boolean isWaterUpdate(Object packet) {
        if (!(packet instanceof net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket payload)) return false;
        var data = payload.getData();
        return data.readableBytes() == 13 && data.getInt(data.readerIndex() + 1) == 7
                && data.getInt(data.readerIndex() + 5) == 0 && data.getFloat(data.readerIndex() + 9) == 1.25F;
    }

    /** An item that left the registry with its mod reads back as air, which must not become a dish. */
    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void vanishedFoodsAreForgotten(GameTestHelper helper) {
        var names = new net.minecraft.nbt.ListTag();
        names.add(net.minecraft.nbt.StringTag.valueOf("minecraft:bread"));
        names.add(net.minecraft.nbt.StringTag.valueOf("gone_mod:gone_food"));
        var saved = new net.minecraft.nbt.CompoundTag();
        saved.put("wantedFoods", names);
        saved.put("foodsEaten", names.copy());
        var kitchen = new com.teammoeg.frostedheart.content.health.dailykitchen.WantedFoodCapability();
        kitchen.load(saved, false);
        helper.assertTrue(kitchen.getWantedFoods().equals(Set.of(Items.BREAD))
                && kitchen.getFoodsEaten().equals(Set.of(Items.BREAD)),
                "wanted " + kitchen.getWantedFoods() + ", eaten " + kitchen.getFoodsEaten());
        helper.succeed();
    }

    private static void use(ServerPlayer player, ItemStack tool, BlockPos pos) {
        tool.useOn(new net.minecraft.world.item.context.UseOnContext(player.level(), player, InteractionHand.MAIN_HAND, tool,
                new net.minecraft.world.phys.BlockHitResult(pos.getCenter(), net.minecraft.core.Direction.UP, pos, false)));
    }

    private static void eat(ServerPlayer player, ItemStack food) {
        player.setItemInHand(InteractionHand.MAIN_HAND, food);
        food.finishUsingItem(player.level(), player);
    }

    private static ItemStack craft(GameTestHelper helper, ItemStack... items) {
        var grid = grid(items);
        CraftingRecipe recipe = helper.getLevel().getRecipeManager()
                .getRecipesFor(RecipeType.CRAFTING, grid, helper.getLevel()).stream()
                .filter(FuelingRecipe.class::isInstance).findFirst().orElse(null);
        return recipe == null ? ItemStack.EMPTY : recipe.assemble(grid, helper.getLevel().registryAccess());
    }

    private static TransientCraftingContainer grid(ItemStack... items) {
        var grid = new TransientCraftingContainer(new AbstractContainerMenu(null, 0) {
            @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
            @Override public boolean stillValid(Player player) { return true; }
        }, 3, 3);
        for (int i = 0; i < items.length; i++) grid.setItem(i, items[i].copy());
        return grid;
    }

    /** A survival player that remembers the chat lines it was shown. */
    private static final class Listener implements AutoCloseable {
        final List<Component> messages = new java.util.ArrayList<>();
        final ServerPlayer player;

        Listener(GameTestHelper helper) {
            var level = helper.getLevel();
            player = new ServerPlayer(level.getServer(), level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "listener")) {
                @Override public void displayClientMessage(Component message, boolean actionBar) { messages.add(message); }
                @Override public boolean isCreative() { return false; }
            };
            player.connection = new net.minecraftforge.common.util.FakePlayer(level, player.getGameProfile()).connection;
        }

        @Override public void close() {
            player.discard();
        }
    }
}
