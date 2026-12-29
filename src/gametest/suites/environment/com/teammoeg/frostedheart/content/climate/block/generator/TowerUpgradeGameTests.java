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

package com.teammoeg.frostedheart.content.climate.block.generator;

import com.teammoeg.chorda.multiblock.CMultiblockHelper;
import com.teammoeg.frostedheart.bootstrap.common.FHMenuTypes;
import com.teammoeg.frostedheart.bootstrap.common.FHMultiblocks;
import com.teammoeg.frostedheart.content.climate.block.generator.t1.T1GeneratorContainer;
import com.teammoeg.frostedheart.content.climate.block.generator.t1.T1GeneratorState;
import com.teammoeg.frostedheart.content.machine.HeatNetworkLifecycleGameTests;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The upgrade button of the T1 screen, without its price and research checks. */
@GameTestHolder("frostedheart_heat_network")
@PrefixGameTestTemplate(false)
public final class TowerUpgradeGameTests {
    private TowerUpgradeGameTests() {}

    @GameTest(template = "phase0a_empty", batch = "tower_upgrade", timeoutTicks = 60)
    @SuppressWarnings("unchecked")
    public static void upgradingATowerLeavesNoMissingBlock(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(3, 3, 3));
        BlockPos master = HeatNetworkLifecycleGameTests.form(h, FHMultiblocks.GENERATOR_T1, origin);
        GeneratorContainer<T1GeneratorState, ?> menu = new T1GeneratorContainer(FHMenuTypes.GENERATOR_T1.getType(), 0,
                FakePlayerFactory.getMinecraft(level).getInventory());
        menu.formNextLevel((IMultiblockContext<T1GeneratorState>) CMultiblockHelper.getBEHelper(level, master).getContext());
        StringBuilder missing = new StringBuilder();
        for (var block : FHMultiblocks.GENERATOR_T2.getStructure(level)) {
            BlockPos at = origin.offset(block.pos());
            if (!(level.getBlockEntity(at) instanceof IMultiblockBE<?> be)
                    || be.getHelper().getMultiblock() != FHMultiblocks.Registration.GENERATOR_T2)
                missing.append(block.pos()).append('=').append(level.getBlockState(at)).append(' ');
        }
        h.assertTrue(missing.isEmpty(), "blocks that did not become part of the T2: " + missing);
        h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(master).inflate(8)).isEmpty(),
                "the old tower is replaced, not dropped");
        level.destroyBlock(origin, false);
        h.assertTrue(!(level.getBlockEntity(master) instanceof IMultiblockBE<?>), "the new tower still comes apart as one");
        h.succeed();
    }
}
