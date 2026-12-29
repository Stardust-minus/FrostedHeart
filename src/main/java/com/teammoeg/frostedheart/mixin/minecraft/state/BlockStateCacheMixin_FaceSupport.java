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

import com.teammoeg.chorda.block.state.FaceSupportShape;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Takes the 18 face support answers of a block state from its support shape.
 *
 * <p>Vanilla recomputes them with voxel shape joins for every state on each data
 * pack load ({@code Blocks.rebuildCache()}), although most states share a few
 * shapes. {@link SupportType} looks at nothing but
 * {@link BlockState#getBlockSupportShape}, so the result belongs to the shape.
 */
@Mixin(targets = "net.minecraft.world.level.block.state.BlockBehaviour$BlockStateBase$Cache")
public class BlockStateCacheMixin_FaceSupport {
	@Unique
	private static final SupportType[] frostedheart$TYPES = SupportType.values();
	@Unique
	private static final Direction[] frostedheart$FACES = Direction.values();

	@Shadow
	@Final
	@Mutable
	private boolean[] faceSturdy;

	@Shadow
	private static int getFaceSupportIndex(Direction face, SupportType type) {
		throw new AssertionError();
	}

	/**
	 * The constructor walks faces and types in enum order. The first question fills
	 * the whole array, the others read back what is already there.
	 */
	@Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/SupportType;isSupporting(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"))
	private boolean frostedheart$isSupporting(SupportType type, BlockState state, BlockGetter level, BlockPos pos, Direction face) {
		int index = getFaceSupportIndex(face, type);
		if (index == 0) {
			FaceSupportShape shape = (FaceSupportShape) state.getBlockSupportShape(level, pos);
			boolean[] support = shape.chorda$getFaceSupport();
			if (support == null) {
				support = new boolean[faceSturdy.length];
				for (Direction f : frostedheart$FACES)
					for (SupportType t : frostedheart$TYPES)
						support[getFaceSupportIndex(f, t)] = t.isSupporting(state, level, pos, f);
				shape.chorda$setFaceSupport(support);
			}
			faceSturdy = support;
		}
		return faceSturdy[index];
	}
}
