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

package com.teammoeg.frostedheart.mixin.client;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.apache.commons.lang3.tuple.Pair;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shares the baked parts of a multipart model between the states of its block.
 *
 * <p>Vanilla bakes the model once per block state and every time builds the same
 * list of conditions and parts again. The heat pipe has 16384 states and 47 parts,
 * which left more than a hundred megabytes of identical conditions in memory.
 * Every state still gets its own {@link MultiPartBakedModel}, because that object
 * caches the parts of its state without synchronization.
 *
 * <p>A {@link MultiPart} lives for one resource reload, and so does this list.
 */
@Mixin(MultiPart.class)
public class MultiPartMixin_SharedParts {
	@Unique
	private List<Pair<Predicate<BlockState>, BakedModel>> frostedheart$parts;

	@Inject(method = "bake", at = @At("HEAD"), cancellable = true)
	private void frostedheart$reuseParts(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state,
			ResourceLocation location, CallbackInfoReturnable<BakedModel> cir) {
		if (frostedheart$parts != null)
			cir.setReturnValue(new MultiPartBakedModel(frostedheart$parts));
	}

	@Inject(method = "bake", at = @At("RETURN"))
	private void frostedheart$rememberParts(ModelBaker baker, Function<Material, TextureAtlasSprite> sprites, ModelState state,
			ResourceLocation location, CallbackInfoReturnable<BakedModel> cir) {
		if (frostedheart$parts == null && cir.getReturnValue() instanceof MultiPartBakedModelAccessor model)
			frostedheart$parts = model.getSelectors();
	}
}
