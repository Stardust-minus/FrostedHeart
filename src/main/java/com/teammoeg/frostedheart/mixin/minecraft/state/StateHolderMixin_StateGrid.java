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

package com.teammoeg.frostedheart.mixin.minecraft.state;

import java.util.Map;

import com.google.common.collect.Table;
import com.teammoeg.chorda.block.state.StateGrid;
import net.minecraft.world.level.block.state.StateHolder;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Takes the neighbour table from the {@link StateGrid} of the state definition. */
@Mixin(StateHolder.class)
public class StateHolderMixin_StateGrid {
	@Shadow
	private Table<Property<?>, Comparable<?>, Object> neighbours;

	@SuppressWarnings({ "rawtypes", "unchecked" })
	@Inject(method = "populateNeighbours", at = @At("HEAD"), cancellable = true)
	private void frostedheart$neighboursFromGrid(Map<Map<Property<?>, Comparable<?>>, Object> states, CallbackInfo ci) {
		if (neighbours == null && states instanceof StateGrid grid) {
			neighbours = grid.neighboursOf((StateHolder) (Object) this);
			ci.cancel();
		}
	}
}
