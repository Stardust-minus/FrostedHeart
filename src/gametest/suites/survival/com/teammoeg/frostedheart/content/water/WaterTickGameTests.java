/* Copyright (c) 2026 TeamMoeg */
package com.teammoeg.frostedheart.content.water;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.teammoeg.frostedheart.bootstrap.common.FHMobEffects;
import com.teammoeg.frostedheart.content.TestPlayer;
import com.teammoeg.frostedheart.content.climate.player.PlayerTemperatureData;
import com.teammoeg.frostedheart.content.water.capability.WaterLevelCapability;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Thirst settles once per tick and keeps the amounts it had while it still ran in both tick phases.
 *
 * <p>{@code fixtures/water-two-phase-baseline.json} was recorded with this class from the handler that still ran in
 * both phases, at commit c3e1de4ec.</p>
 */
@GameTestHolder("frostedheart_water_tick")
@PrefixGameTestTemplate(false)
public final class WaterTickGameTests {
    private static final String[] COLUMNS = {"tick", "water", "saturation", "water exhaustion", "health", "food",
            "food exhaustion", "weakness", "slowness"};
    /** Vanilla turns exhaustion into hunger inside the tick, so a settlement needs a few ticks to show completely. */
    private static final int SETTLED = 5;
    private static final BlockPos STAND = new BlockPos(3, 3, 3);

    private static JsonObject baseline;

    private WaterTickGameTests() {
    }

    @GameTest(template = "phase0a_empty", batch = "water_tick", timeoutTicks = 1200)
    public static void waterKeepsItsPace(GameTestHelper helper) throws Exception {
        for (int x = 1; x <= 5; x++) for (int z = 1; z <= 5; z++) helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
        Map<String, Object> results = new LinkedHashMap<>();
        List<String> failures = new ArrayList<>();
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                WaterTickGameTests.class.getResourceAsStream("/fixtures/water-two-phase-baseline.json")), StandardCharsets.UTF_8)) {
            baseline = JsonParser.parseReader(reader).getAsJsonObject();
        }

        // Ground movement, with and without sprinting or the thirst effect.
        run(helper, results, failures, "walk", Difficulty.NORMAL, 12_000, 4000, p -> { }, p -> { });
        run(helper, results, failures, "sprint", Difficulty.NORMAL, 12_000, 4000, p -> { },
                p -> p.setSprinting(true));
        run(helper, results, failures, "walk_thirst", Difficulty.NORMAL, 12_000, 4000,
                p -> effect(p, FHMobEffects.THIRST.get(), 0), p -> { });
        // Water restored by the effect.
        run(helper, results, failures, "restoring", Difficulty.NORMAL, 100, 10, p -> {
            water(p, 3, 0);
            effect(p, FHMobEffects.WATER_RESTORING.get(), 0);
        }, p -> { });
        // Healing paid with water and food, and its shutdown when the player is almost healthy or gets thirsty.
        for (Difficulty difficulty : Difficulty.values()) {
            run(helper, results, failures, "heal_" + difficulty.getKey(), difficulty, 2400, 600,
                    p -> hurt(p, 10), p -> { });
        }
        run(helper, results, failures, "heal_last_point", Difficulty.NORMAL, 600, 600,
                p -> hurt(p, p.getMaxHealth() - 1), p -> { });
        run(helper, results, failures, "heal_until_thirsty", Difficulty.HARD, 1800, 600, p -> {
            hurt(p, 1);
            water(p, 18, 1);
        }, p -> { });
        // Dehydration: one damage and one pair of effects per settlement.
        run(helper, results, failures, "dry_hard", Difficulty.HARD, 1800, 600, p -> water(p, 0, 0), p -> { });
        run(helper, results, failures, "dry_easy", Difficulty.EASY, 1800, 600, p -> water(p, 0, 0), p -> { });
        run(helper, results, failures, "low_normal", Difficulty.NORMAL, 600, 600, p -> water(p, 4, 0), p -> { });
        run(helper, results, failures, "peaceful_restore", Difficulty.PEACEFUL, 360, 60, p -> water(p, 3, 0), p -> { });

        Path output = Path.of("water-tick");
        Files.createDirectories(output);
        Files.writeString(output.resolve("results.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results));
        helper.assertTrue(failures.isEmpty(), String.join("; ", failures));
        helper.succeed();
    }

    private static void run(GameTestHelper helper, Map<String, Object> results, List<String> failures, String name,
                            Difficulty difficulty, int ticks, int sample, Consumer<ServerPlayer> setup,
                            Consumer<ServerPlayer> eachTick) {
        var level = helper.getLevel();
        var server = level.getServer();
        var data = (ServerLevelData) level.getLevelData();
        long gameTime = data.getGameTime();
        Difficulty oldDifficulty = level.getDifficulty();
        boolean oldRegeneration = level.getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        List<double[]> timeline = new ArrayList<>();
        int packets = 0;
        try (TestPlayer fixture = new TestPlayer(helper, STAND)) {
            ServerPlayer player = fixture.player;
            server.setDifficulty(difficulty, true);
            level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(true, server);
            // Land, wear off the login protection and start right after a settlement of every interval.
            long base = Math.floorDiv(gameTime, 1200L) * 1200L + 1201L;
            data.setGameTime(base);
            for (int i = 0; i < 100; i++) {
                calm(player);
                fixture.tick();
            }
            player.setHealth(player.getMaxHealth());
            player.getFoodData().setFoodLevel(15);
            player.getFoodData().setSaturation(0);
            player.getFoodData().setExhaustion(0);
            water(player, 20, 6);
            water(player).setWaterExhaustionLevel(0);
            setup.accept(player);
            fixture.drainCustomPackets();
            for (int i = 1; i <= ticks + SETTLED; i++) {
                data.setGameTime(base - 1 + i);
                calm(player);
                eachTick.accept(player);
                fixture.tick();
                packets += fixture.drainCustomPackets();
                if (i > SETTLED && (i - SETTLED) % sample == 0) timeline.add(state(player, i));
            }
        } finally {
            data.setGameTime(gameTime);
            server.setDifficulty(oldDifficulty, true);
            level.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(oldRegeneration, server);
        }
        results.put(name, Map.of("timeline", timeline, "modPackets", packets));
        var rows = baseline.getAsJsonArray(name);
        if (rows.size() != timeline.size()) failures.add(name + " has " + timeline.size() + " samples");
        for (int row = 0; row < rows.size() && row < timeline.size(); row++) {
            double[] actual = timeline.get(row);
            for (int column = 0; column < actual.length; column++) {
                double before = rows.get(row).getAsJsonArray().get(column).getAsDouble();
                if (Math.abs(before - actual[column]) > 1.0E-3) {
                    failures.add(name + " tick " + (int) actual[0] + " " + COLUMNS[column] + " was " + before + ", now " + actual[column]);
                }
            }
        }
    }

    /** Body temperature is another consumer of water, food and health. */
    private static void calm(ServerPlayer player) {
        PlayerTemperatureData.getCapability(player).ifPresent(PlayerTemperatureData::reset);
    }

    private static double[] state(ServerPlayer player, int tick) {
        WaterLevelCapability water = water(player);
        return new double[] {tick, water.getWaterLevel(), water.getWaterSaturationLevel(), water.getWaterExhaustionLevel(),
                player.getHealth(), player.getFoodData().getFoodLevel(), player.getFoodData().getExhaustionLevel(),
                amplifier(player, MobEffects.WEAKNESS), amplifier(player, MobEffects.MOVEMENT_SLOWDOWN)};
    }

    private static int amplifier(ServerPlayer player, MobEffect effect) {
        var active = player.getEffect(effect);
        return active == null ? -1 : active.getAmplifier();
    }

    private static void effect(ServerPlayer player, MobEffect effect, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, 100_000, amplifier));
    }

    private static void hurt(ServerPlayer player, float health) {
        player.setHealth(health);
    }

    private static WaterLevelCapability water(ServerPlayer player) {
        return WaterLevelCapability.getCapability(player).orElseThrow(IllegalStateException::new);
    }

    private static void water(ServerPlayer player, int level, int saturation) {
        water(player).setWaterLevel(level);
        water(player).setWaterSaturationLevel(saturation);
    }
}
