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

package com.teammoeg.frostedheart.mixin.client.jeresources;

import java.lang.ref.SoftReference;

import net.minecraft.core.HolderLookup;
import net.minecraft.data.registries.VanillaRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Looks up all vanilla biomes of Just Enough Resources in one registry set.
 *
 * <p>The helper rebuilds every vanilla data registry, including the biome climate
 * trees, for each biome. {@code BiomeRestriction} asks for 16 biomes while JEI
 * starts, which froze the client for over a second when it first entered a world.
 */
@Pseudo
@Mixin(targets = "jeresources.api.util.BiomeHelper", remap = false)
public class BiomeHelperMixin_SharedLookup {
	@Unique
	private static SoftReference<HolderLookup.Provider> frostedheart$lookup = new SoftReference<>(null);

	@Redirect(method = { "getAllBiomes", "getBiome", "getBiomes" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/data/registries/VanillaRegistries;createLookup()Lnet/minecraft/core/HolderLookup$Provider;", remap = true))
	private static HolderLookup.Provider frostedheart$shareLookup() {
		HolderLookup.Provider lookup = frostedheart$lookup.get();
		if (lookup == null) {
			lookup = VanillaRegistries.createLookup();
			frostedheart$lookup = new SoftReference<>(lookup);
		}
		return lookup;
	}
}
