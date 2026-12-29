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

package com.teammoeg.frostedheart.content.climate;

import javax.annotation.Nullable;

/** Climate tick storage of a chunk section, used on the server thread only. */
public interface ClimateTickSection extends ClimateTickCache {
    /** Follows every block change while the flags of the section are cached. Null until the section has been indexed. */
    @Nullable
    ClimateTickBlocks frostedheart$getClimateTickBlocks();

    void frostedheart$setClimateTickBlocks(@Nullable ClimateTickBlocks blocks);
}
