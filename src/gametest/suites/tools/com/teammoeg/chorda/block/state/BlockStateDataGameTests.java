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

package com.teammoeg.chorda.block.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import com.teammoeg.frostedheart.content.town.transport.device.P2PTerminalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The shared block state data must answer exactly like the per state tables and joins it replaces. */
@GameTestHolder("frostedheart_block_state_data")
@PrefixGameTestTemplate(false)
public final class BlockStateDataGameTests {
    private BlockStateDataGameTests() {
    }

    @GameTest(template = "phase0a_empty", batch = "block_state_neighbours", timeoutTicks = 200)
    public static void everyNeighbourDiffersInOneProperty(GameTestHelper helper) {
        int[] checked = new int[1];
        BuiltInRegistries.BLOCK.forEach(block -> checked[0] += checkNeighbours(helper, block.getStateDefinition()));
        BuiltInRegistries.FLUID.forEach(fluid -> checked[0] += checkNeighbours(helper, fluid.getStateDefinition()));
        helper.assertTrue(FHBlocks.HEAT_PIPE.get().getStateDefinition().getPossibleStates().size() == 1 << 14,
                "The heat pipe is the reason for this test; update it when its states change");
        helper.assertTrue(checked[0] > 1 << 18, "Too few neighbours were checked: " + checked[0]);
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", batch = "block_state_neighbours", timeoutTicks = 20)
    public static void foreignPropertiesAndValuesAreRejected(GameTestHelper helper) {
        BlockState furnace = Blocks.FURNACE.defaultBlockState();
        assertRejected(helper, () -> furnace.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.UP));
        assertRejected(helper, () -> furnace.setValue(BlockStateProperties.WATERLOGGED, true));
        assertRejected(helper, () -> furnace.trySetValue(BlockStateProperties.HORIZONTAL_FACING, Direction.UP));
        helper.assertTrue(furnace.trySetValue(BlockStateProperties.WATERLOGGED, true) == furnace,
                "trySetValue must keep the state when it lacks the property");
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", batch = "block_state_face_support", timeoutTicks = 200)
    public static void sharedFaceSupportMatchesTheSupportShape(GameTestHelper helper) {
        for (BlockState state : Block.BLOCK_STATE_REGISTRY)
            for (Direction face : Direction.values())
                for (SupportType type : SupportType.values()) {
                    boolean expected = type.isSupporting(state, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face);
                    helper.assertTrue(state.isFaceSturdy(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, face, type) == expected,
                            state + " must answer " + expected + " for " + type + " on " + face);
                }
        helper.succeed();
    }

    @GameTest(template = "phase0a_empty", batch = "block_state_face_support", timeoutTicks = 20)
    public static void terminalShapeIsStablePerFacing(GameTestHelper helper) {
        for (Block block : BuiltInRegistries.BLOCK)
            if (block instanceof P2PTerminalBlock)
                for (BlockState state : block.getStateDefinition().getPossibleStates())
                    helper.assertTrue(shape(state) == shape(state), state + " must not build a shape per call");
        helper.succeed();
    }

    private static Object shape(BlockState state) {
        return state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    private static <S extends StateHolder<?, S>> int checkNeighbours(GameTestHelper helper, StateDefinition<?, S> definition) {
        Set<S> states = Set.copyOf(definition.getPossibleStates());
        List<Property<?>> properties = new ArrayList<>(definition.getProperties());
        int checked = 0;
        for (S state : definition.getPossibleStates())
            for (Property<?> changed : properties)
                for (Comparable<?> value : changed.getPossibleValues()) {
                    S neighbour = with(state, changed, value);
                    if (!states.contains(neighbour))
                        helper.fail(state + " left its definition with " + changed + "=" + value);
                    for (Property<?> property : properties)
                        if (!neighbour.getValue(property).equals(property == changed ? value : state.getValue(property)))
                            helper.fail(state + " with " + changed + "=" + value + " became " + neighbour);
                    checked++;
                }
        return checked;
    }

    @SuppressWarnings("unchecked")
    private static <S extends StateHolder<?, S>, T extends Comparable<T>> S with(S state, Property<T> property, Comparable<?> value) {
        return state.setValue(property, (T) value);
    }

    private static void assertRejected(GameTestHelper helper, Runnable change) {
        try {
            change.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        helper.fail("An impossible property change must be rejected");
    }
}
