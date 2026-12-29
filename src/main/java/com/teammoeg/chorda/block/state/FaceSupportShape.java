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

import javax.annotation.Nullable;

/**
 * Remembers on a {@link net.minecraft.world.phys.shapes.VoxelShape} which faces
 * support what. The answer depends only on the immutable shape, but the block
 * state cache asks for all 18 combinations of every block state each time data
 * packs are loaded.
 */
public interface FaceSupportShape {
	/**
	 * The {@code faceSturdy} content for a block with this support shape, or null
	 * when not computed yet. Shared by block states, never modified.
	 */
	@Nullable
	boolean[] chorda$getFaceSupport();

	void chorda$setFaceSupport(boolean[] support);
}
