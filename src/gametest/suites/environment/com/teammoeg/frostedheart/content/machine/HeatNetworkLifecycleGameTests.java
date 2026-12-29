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

package com.teammoeg.frostedheart.content.machine;

import com.teammoeg.chorda.multiblock.CMultiblockHelper;
import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.bootstrap.common.FHCapabilities;
import com.teammoeg.frostedheart.bootstrap.common.FHMultiblocks;
import com.teammoeg.frostedheart.content.climate.block.generator.t2.T2GeneratorState;
import com.teammoeg.frostedheart.content.steamenergy.ClientHeatNetworkData;
import com.teammoeg.frostedheart.content.steamenergy.HeatEndpoint;
import com.teammoeg.frostedheart.content.steamenergy.HeatNetwork;
import com.teammoeg.frostedheart.content.steamenergy.HeatNetworkResponseS2CPacket;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Real towers, pipes and consumers across the ways a player takes a tower away and brings it back. */
@GameTestHolder("frostedheart_heat_network")
@PrefixGameTestTemplate(false)
public final class HeatNetworkLifecycleGameTests {
    private static final String TEMPLATE = "phase0a_empty";
    /** The T2 outlet leaves the middle of the bottom layer on the side facing away from the player. */
    private static final BlockPos OUTLET = new BlockPos(1, 0, 3);

    private HeatNetworkLifecycleGameTests() {}

    public static BlockPos form(GameTestHelper h, TemplateMultiblock structure, BlockPos origin) {
        ServerLevel level = h.getLevel();
        for (var block : structure.getStructure(level)) level.setBlockAndUpdate(origin.offset(block.pos()), block.state());
        h.assertTrue(structure.createStructure(level, origin.offset(structure.getTriggerOffset()), Direction.SOUTH,
                FakePlayerFactory.getMinecraft(level)), "the multiblock must form");
        return origin.offset(structure.getMasterFromOriginOffset());
    }

    private static T2GeneratorState tower(ServerLevel level, BlockPos master) {
        return (T2GeneratorState) CMultiblockHelper.getBEHelper(level, master).getState();
    }

    /** Places a straight run of pipes ending in an incubator and returns the incubator position. */
    private static BlockPos line(ServerLevel level, BlockPos origin, int pipes) {
        BlockPos start = origin.offset(OUTLET);
        for (int i = 0; i < pipes; i++)
            level.setBlockAndUpdate(start.south(i), FHBlocks.HEAT_PIPE.get().getAxisState(Direction.Axis.Z));
        BlockPos consumer = start.south(pipes);
        level.setBlockAndUpdate(consumer, FHBlocks.HEAT_INCUBATOR.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return consumer;
    }

    private static HeatEndpoint endpoint(ServerLevel level, BlockPos consumer) {
        return level.getBlockEntity(consumer).getCapability(FHCapabilities.HEAT_EP.capability(), Direction.NORTH)
                .orElseThrow(IllegalStateException::new);
    }

    /** Breaking any outer block takes the tower down, so every one of them must also retire its network. */
    @GameTest(template = TEMPLATE, batch = "heat_network_corner", timeoutTicks = 300)
    public static void consumersMoveToTheTowerRebuiltAfterItsCornerWasBroken(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(3, 3, 3));
        BlockPos master = form(h, FHMultiblocks.GENERATOR_T2, origin);
        BlockPos consumer = line(level, origin, 4);
        tower(level, master).endpoint.addHeat(1000);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(endpoint(level, consumer).getHeat() > 0,
                "the first tower heats the incubator")).thenExecute(() -> {
            level.destroyBlock(origin, false);
            h.assertTrue(!(level.getBlockEntity(master) instanceof IMultiblockBE<?>), "breaking a corner disassembles the tower");
            endpoint(level, consumer).setHeat(0);
            form(h, FHMultiblocks.GENERATOR_T2, origin);
            tower(level, master).endpoint.addHeat(1000);
        }).thenExecuteAfter(60, () -> h.assertTrue(endpoint(level, consumer).getHeat() > 0,
                "the rebuilt tower heats the same incubator, heat=" + endpoint(level, consumer).getHeat())).thenSucceed();
    }

    /**
     * Walking away drops the chunks one row after another. Turning back in between reloads the tower
     * while its consumer, one chunk nearer to the player, is still the old block entity.
     */
    @GameTest(template = TEMPLATE, batch = "heat_network_unload", timeoutTicks = 1200)
    public static void retainedConsumerIsHeatedAgainAfterTheTowerChunkReloads(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos anchor = h.absolutePos(new BlockPos(1, 4, 1)).east(2048);
        ChunkPos near = new ChunkPos(anchor);
        // A forced chunk keeps everything within 14 chunks in memory: the consumer's, not the tower's.
        int guard = near.z + 15;
        level.setChunkForced(near.x, near.z, true);
        level.setChunkForced(near.x, near.z + 1, true);
        BlockPos origin = new BlockPos(near.getMinBlockX() + 4, anchor.getY(), near.getMinBlockZ() + 8);
        BlockPos master = form(h, FHMultiblocks.GENERATOR_T2, origin);
        BlockPos consumer = line(level, origin, 8);
        h.assertTrue(new ChunkPos(consumer).z == near.z + 1, "the consumer stands in the next chunk");
        tower(level, master).endpoint.addHeat(4000);
        BlockEntity firstTower = level.getBlockEntity(master), incubator = level.getBlockEntity(consumer);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(endpoint(level, consumer).getHeat() > 0,
                "the tower heats the incubator")).thenExecute(() -> {
            level.setChunkForced(near.x, guard, true);
            level.setChunkForced(near.x, near.z, false);
            level.setChunkForced(near.x, near.z + 1, false);
        }).thenWaitUntil(() -> h.assertTrue(firstTower.isRemoved(), "the tower chunk unloads")).thenExecute(() -> {
            h.assertTrue(!incubator.isRemoved(), "the consumer chunk is still in memory");
            level.setChunkForced(near.x, near.z, true);
            level.setChunkForced(near.x, near.z + 1, true);
            level.setChunkForced(near.x, guard, false);
            h.assertTrue(level.getBlockEntity(consumer) == incubator && level.getBlockEntity(master) != firstTower,
                    "only the tower was rebuilt from its save");
            endpoint(level, consumer).setHeat(0);
            tower(level, master).endpoint.addHeat(4000);
        }).thenExecuteAfter(200, () -> {
            float heat = endpoint(level, consumer).getHeat();
            level.setChunkForced(near.x, near.z, false);
            level.setChunkForced(near.x, near.z + 1, false);
            h.assertTrue(heat > 0, "the reloaded tower heats the retained consumer, heat=" + heat);
        }).thenSucceed();
    }

    /** Two towers on one pipeline share a network; the survivor must take the pipeline over. */
    @GameTest(template = TEMPLATE, batch = "heat_network_takeover", timeoutTicks = 300)
    public static void secondTowerTakesOverWhenTheFirstIsDismantled(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos left = h.absolutePos(new BlockPos(3, 3, 3)), right = left.east(5);
        BlockPos row = left.offset(OUTLET);
        for (int x = 0; x <= 6; x++) level.setBlockAndUpdate(row.east(x), FHBlocks.HEAT_PIPE.get().defaultBlockState());
        BlockPos consumer = row.east(3).south();
        level.setBlockAndUpdate(consumer, FHBlocks.HEAT_INCUBATOR.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        BlockPos first = form(h, FHMultiblocks.GENERATOR_T2, left);
        BlockPos second = form(h, FHMultiblocks.GENERATOR_T2, right);
        tower(level, first).endpoint.addHeat(1000);
        h.startSequence().thenExecuteAfter(60, () -> {
            h.assertTrue(endpoint(level, consumer).getHeat() > 0, "the shared pipeline is hot");
            h.assertTrue(tower(level, second).endpoint.getNetwork() == tower(level, first).endpoint.getNetwork(),
                    "both towers feed one network");
            level.destroyBlock(left.above(), false);
            endpoint(level, consumer).setHeat(0);
            tower(level, second).endpoint.setHeat(1000);
        }).thenExecuteAfter(60, () -> {
            float heat = endpoint(level, consumer).getHeat();
            level.destroyBlock(right, false);
            h.assertTrue(heat > 0, "the remaining tower heats the pipeline, heat=" + heat);
        }).thenSucceed();
    }

    /** A shortage must reach the least important consumers first, whatever order they joined in. */
    @GameTest(template = TEMPLATE)
    public static void shortageStarvesTheLowestPriorityFirst(GameTestHelper h) {
        int[] priorities = {-10, 10, 100, 10, -10, 100, 0};
        int misses = 0;
        for (int rotation = 0; rotation < priorities.length; rotation++) {
            HeatNetwork network = new HeatNetwork();
            network.tick(h.getLevel());
            HeatEndpoint source = HeatEndpoint.provider(0, 16);
            HeatEndpoint[] sinks = new HeatEndpoint[priorities.length];
            List<HeatEndpoint> all = new ArrayList<>(List.of(source));
            for (int i = 0; i < priorities.length; i++) {
                sinks[i] = HeatEndpoint.consumer(priorities[(i + rotation) % priorities.length], 4);
                all.add(sinks[i]);
            }
            network.setEndpoints(all);
            // Two priority-100 consumers take at most 8 each, twice their intake.
            source.setHeat(16);
            network.tick(h.getLevel());
            for (HeatEndpoint sink : sinks) if ((sink.getHeat() > 0) != (sink.getPriority() == 100)) misses++;
        }
        h.assertTrue(misses == 0, "heat went to a less important consumer in " + misses + " cases");
        h.succeed();
    }

    /** Looking at an unconnected pipe with goggles asks for its network; the answer "none" must arrive too. */
    @GameTest(template = TEMPLATE)
    public static void unconnectedPipeAnswersTheGoggles(GameTestHelper h) {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        new HeatNetworkResponseS2CPacket(new ClientHeatNetworkData(BlockPos.ZERO)).encode(buffer);
        new HeatNetworkResponseS2CPacket(buffer);
        h.assertTrue(buffer.readableBytes() == 0, "empty answer is read completely");
        new HeatNetworkResponseS2CPacket(new ClientHeatNetworkData(BlockPos.ZERO, new HeatNetwork())).encode(buffer);
        new HeatNetworkResponseS2CPacket(buffer);
        h.assertTrue(buffer.readableBytes() == 0, "network answer is read completely");
        h.succeed();
    }
}
