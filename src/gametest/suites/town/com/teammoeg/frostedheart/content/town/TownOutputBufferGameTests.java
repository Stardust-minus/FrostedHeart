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

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.teammoeg.chorda.io.CodecUtil;
import com.teammoeg.frostedheart.content.town.building.TownOutputBuffer;
import com.teammoeg.frostedheart.content.town.resource.ItemStackResourceKey;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** Saved goods whose item was removed by a mod or pack update. */
@GameTestHolder("frostedheart_output_buffer")
@PrefixGameTestTemplate(false)
public final class TownOutputBufferGameTests {
    private TownOutputBufferGameTests() {}

    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void removedProductsDoNotStopTheBuilding(GameTestHelper helper) {
        var saved = Map.of(new ItemStackResourceKey(Items.COAL), 2.5, new ItemStackResourceKey(Items.STICK), 3.0,
                new ItemStackResourceKey(Items.PAPER), 4.0);
        for (int removed = 0; removed <= 2; removed++) {
            Tag tag = TownOutputBuffer.CODEC.encodeStart(NbtOps.INSTANCE, saved).result().orElseThrow();
            String text = tag.toString();
            if (removed > 0) text = text.replace("minecraft:stick", "gametest_removed:stick");
            if (removed > 1) text = text.replace("minecraft:paper", "gametest_removed:paper");
            var loaded = TownOutputBuffer.CODEC.parse(NbtOps.INSTANCE, list(text)).result();
            helper.assertTrue(loaded.isPresent(), removed + " removed products made the building unreadable");
            helper.assertTrue(loaded.get().size() == 3 - removed
                            && loaded.get().get(new ItemStackResourceKey(Items.COAL)) == 2.5
                            && !loaded.get().containsKey(new ItemStackResourceKey(Items.AIR)),
                    removed + " removed products left " + loaded.get());
        }
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", timeoutTicks = 40)
    public static void oneBadEntryKeepsTheOthers(GameTestHelper helper) {
        var codec = CodecUtil.mapCodec("id", Codec.STRING, "value", Codec.INT);
        var loaded = codec.parse(NbtOps.INSTANCE, list("[{id:'a',value:1},{id:'b',value:'broken'},{id:'c',value:3},{id:'a',value:4}]")).result();
        helper.assertTrue(loaded.isPresent() && loaded.get().equals(Map.of("a", 4, "c", 3)), "loaded " + loaded);
        helper.assertTrue(codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, loaded.get()).result().orElseThrow())
                .result().orElseThrow().equals(loaded.get()), "the map survives another save");
        helper.succeed();
    }

    private static Tag list(String text) {
        try {
            return TagParser.parseTag("{list:" + text + "}").get("list");
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
