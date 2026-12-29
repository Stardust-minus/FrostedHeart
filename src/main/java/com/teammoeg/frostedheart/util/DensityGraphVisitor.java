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


package com.teammoeg.frostedheart.util;

import it.unimi.dsi.fastutil.objects.Reference2ReferenceOpenHashMap;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Visitor a {@code NoiseChunk} uses to instantiate its private copy of the noise router.
 *
 * <p>The router is a graph: one named density function is referenced from many places. Vanilla
 * {@code mapAll} walks it as a tree, so every reference is copied again and the copies are merged
 * afterwards by hashing whole subtrees. This visitor remembers the copy of each shared node by
 * identity, so a node is copied once per {@code NoiseChunk}.</p>
 *
 * <p>{@code RandomState} has already merged structurally equal nodes when it wired the seed into the
 * router. Identity therefore finds the same shared nodes as vanilla's structural lookup, and the
 * resulting interpolators and caches are the same.</p>
 */
public final class DensityGraphVisitor implements DensityFunction.Visitor {
    private final DensityFunction.Visitor wrapper;
    private final Reference2ReferenceOpenHashMap<DensityFunction, DensityFunction> copies = new Reference2ReferenceOpenHashMap<>(256);

    /** @param wrapper replaces one already copied node, {@code NoiseChunk.wrapNew} */
    public DensityGraphVisitor(DensityFunction.Visitor wrapper) {
        this.wrapper = wrapper;
    }

    @Override
    public DensityFunction apply(DensityFunction function) {
        return wrapper.apply(function);
    }

    /** Copies a node behind a shared reference, or returns the copy made for an earlier reference. */
    public DensityFunction copyShared(DensityFunction source) {
        DensityFunction copy = copies.get(source);
        if (copy == null) {
            copy = source.mapAll(this);
            copies.put(source, copy);
        }
        return copy;
    }

    /** Returns the copy already made for {@code source}, or null. */
    public DensityFunction findCopy(DensityFunction source) {
        return copies.get(source);
    }

    public DensityFunction rememberCopy(DensityFunction source, DensityFunction copy) {
        copies.put(source, copy);
        return copy;
    }
}
