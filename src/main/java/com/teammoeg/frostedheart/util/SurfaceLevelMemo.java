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

import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Preliminary surface levels already found for a world seed.
 *
 * <p>The level of a column depends only on the seed, and the aquifers of neighbouring chunks sample the
 * same columns. Entries are immutable and may be replaced by any other column at any time; a lost entry
 * is computed again.</p>
 */
public final class SurfaceLevelMemo {
    private static final int SIZE = 1 << 15;

    /** @param found whether {@code level} is the surface; otherwise there is none at or above {@code level} */
    public record Entry(long column, int level, boolean found) {
    }

    /** Implemented by {@code RandomState}. */
    public interface Holder {
        SurfaceLevelMemo fh$surfaceLevels();
    }

    private final AtomicReferenceArray<Entry> entries = new AtomicReferenceArray<>(SIZE);

    public Entry find(long column) {
        Entry entry = entries.getAcquire(slot(column));
        return entry != null && entry.column == column ? entry : null;
    }

    public void put(long column, int level, boolean found) {
        entries.setRelease(slot(column), new Entry(column, level, found));
    }

    private static int slot(long column) {
        long hash = column * 0x9E3779B97F4A7C15L;
        return (int) (hash >>> 64 - 15);
    }
}
