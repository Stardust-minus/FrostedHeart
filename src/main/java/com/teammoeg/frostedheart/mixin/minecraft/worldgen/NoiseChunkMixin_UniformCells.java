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


package com.teammoeg.frostedheart.mixin.minecraft.worldgen;

import com.teammoeg.frostedheart.util.ColumnContext;
import com.teammoeg.frostedheart.util.DensityCellBound;
import com.teammoeg.frostedheart.util.NoiseCells;
import com.teammoeg.frostedheart.util.OpenSkyAquifer;
import com.teammoeg.frostedheart.util.SurfaceLevelMemo;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.material.MaterialRuleList;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Skips the per-block work of interpolation cells whose blocks are all the same.
 *
 * <p>When a cell is selected, the bound of the final density over the cell is known from its corners.
 * A positive density always gives the default block unless an ore vein replaces it, and a negative
 * density always gives air where all reachable aquifer centres hold the same fluid below the cell.
 * Everything else takes the original path, so the generated blocks are unchanged.</p>
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin_UniformCells implements NoiseCells {
    /** {@code OreVeinifier}: veins need a toggle of at least 0.4 and exist only at these heights. */
    @Unique
    private static final double FH$VEIN_THRESHOLD = 0.4D;
    @Unique
    private static final int FH$COPPER_MIN_Y = 0, FH$COPPER_MAX_Y = 50, FH$IRON_MIN_Y = -60, FH$IRON_MAX_Y = -8;
    /** Density from which {@code computePreliminarySurfaceLevel} accepts a height. */
    @Unique
    private static final double FH$SURFACE_DENSITY = 0.390625D;
    @Unique
    private static final int FH$NO_SURFACE = Integer.MAX_VALUE;

    @Shadow
    @Final
    private NoiseSettings noiseSettings;
    @Shadow
    @Final
    int cellWidth;
    @Shadow
    @Final
    int cellHeight;
    @Shadow
    @Final
    int cellNoiseMinY;
    @Shadow
    @Final
    private int firstCellZ;
    @Shadow
    private int cellStartBlockX;
    @Shadow
    int cellStartBlockY;
    @Shadow
    private int cellStartBlockZ;
    @Shadow
    long arrayInterpolationCounter;
    @Shadow
    @Final
    private Aquifer aquifer;
    @Shadow
    @Final
    private NoiseChunk.BlockStateFiller blockStateRule;
    @Shadow
    @Final
    private DensityFunction initialDensityNoJaggedness;
    @Unique
    private DensityFunction fh$cellDensity;
    @Unique
    private DensityFunction fh$veinToggle;
    @Unique
    private DensityCellBound fh$densityBound;
    @Unique
    private DensityCellBound fh$veinBound;
    @Unique
    private final ColumnContext fh$context = new ColumnContext();
    @Unique
    private boolean fh$boundsReady;
    @Unique
    private byte fh$selectedCell;
    /** Shared levels, or null where this chunk's surface differs from the plain one of the seed. */
    @Unique
    private SurfaceLevelMemo fh$surfaceLevels;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fh$shareSurfaceLevels(int cellCountXZ, RandomState random, int firstNoiseX, int firstNoiseZ, NoiseSettings settings,
                                       DensityFunctions.BeardifierOrMarker beardifier, NoiseGeneratorSettings generatorSettings,
                                       Aquifer.FluidPicker fluidPicker, Blender blender, CallbackInfo ci) {
        if (blender == Blender.empty() && beardifier == DensityFunctions.BeardifierMarker.INSTANCE && settings.equals(generatorSettings.noiseSettings())) {
            this.fh$surfaceLevels = ((SurfaceLevelMemo.Holder) (Object) random).fh$surfaceLevels();
        }
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunctions;cacheAllInCell(Lnet/minecraft/world/level/levelgen/DensityFunction;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction fh$captureDensity(DensityFunction density) {
        return this.fh$cellDensity = density;
    }

    @ModifyArg(method = "<init>", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/OreVeinifier;create(Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/DensityFunction;Lnet/minecraft/world/level/levelgen/PositionalRandomFactory;)Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;"))
    private DensityFunction fh$captureVeinToggle(DensityFunction toggle) {
        return this.fh$veinToggle = toggle;
    }

    @Inject(method = "selectCellYZ", cancellable = true, at = @At(value = "FIELD", ordinal = 0, opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;fillingCell:Z"))
    private void fh$classifyCell(int cellY, int cellZ, CallbackInfo ci) {
        this.fh$selectedCell = MIXED;
        if (!this.fh$prepareBounds()) {
            return;
        }
        int bottomY = (cellY + this.cellNoiseMinY) * this.cellHeight, topY = bottomY + this.cellHeight - 1;
        int startZ = (this.firstCellZ + cellZ) * this.cellWidth;
        this.fh$context.set(this.cellStartBlockX, bottomY, startZ);
        this.fh$densityBound.update(this.fh$context, bottomY, topY);
        if (this.fh$densityBound.isPositive()) {
            this.fh$selectedCell = this.fh$hasVein(bottomY, topY) ? MIXED : SOLID;
        } else if (this.fh$densityBound.isNegative() && ((OpenSkyAquifer) this.aquifer).fh$isOpenSky(bottomY, topY)) {
            this.fh$selectedCell = AIR;
        }
        if (this.fh$selectedCell != MIXED) {
            this.cellStartBlockY = bottomY;
            this.cellStartBlockZ = startZ;
            ++this.arrayInterpolationCounter;
            ci.cancel();
        }
    }

    @Inject(method = "getInterpolatedState", at = @At("HEAD"), cancellable = true)
    private void fh$uniformState(CallbackInfoReturnable<BlockState> cir) {
        if (this.fh$selectedCell != MIXED) {
            // Null means no rule applied; callers place the default block.
            cir.setReturnValue(this.fh$selectedCell == AIR ? Blocks.AIR.defaultBlockState() : null);
        }
    }

    /** Bounds hold for cells no wider than a biome cell and for the block rules vanilla installs. */
    @Unique
    private boolean fh$prepareBounds() {
        if (!this.fh$boundsReady) {
            this.fh$boundsReady = true;
            int expectedRules = this.fh$veinToggle == null ? 1 : 2;
            if (this.cellWidth <= DensityCellBound.MAX_CELL_WIDTH && this.aquifer instanceof OpenSkyAquifer
                    && this.blockStateRule instanceof MaterialRuleList rules && rules.materialRuleList().size() == expectedRules) {
                this.fh$densityBound = DensityCellBound.of(this.fh$cellDensity);
                this.fh$veinBound = this.fh$veinToggle == null ? null : DensityCellBound.of(this.fh$veinToggle);
            }
        }
        return this.fh$densityBound != null;
    }

    @Unique
    private boolean fh$hasVein(int bottomY, int topY) {
        boolean copper = topY >= FH$COPPER_MIN_Y && bottomY <= FH$COPPER_MAX_Y, iron = topY >= FH$IRON_MIN_Y && bottomY <= FH$IRON_MAX_Y;
        if (this.fh$veinBound == null || !copper && !iron) {
            return false;
        }
        this.fh$veinBound.update(this.fh$context, bottomY, topY);
        return !this.fh$veinBound.isWithin(FH$VEIN_THRESHOLD);
    }

    @Override
    public byte fh$selectedCell() {
        return this.fh$selectedCell;
    }

    @Override
    public boolean fh$isSurfaceBelow(int x, int z, int y) {
        int level = this.fh$findSurface(ColumnPos.asLong(QuartPos.toBlock(QuartPos.fromBlock(x)), QuartPos.toBlock(QuartPos.fromBlock(z))), y);
        return level == FH$NO_SURFACE || level < y;
    }

    @Inject(method = "computePreliminarySurfaceLevel", at = @At("HEAD"), cancellable = true)
    private void fh$reuseSurfaceLevel(long column, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(this.fh$findSurface(column, this.noiseSettings.minY()));
    }

    /**
     * The search of {@code computePreliminarySurfaceLevel} from the top of the world, continued from what other
     * chunks found and ended at {@code lowest}. Returns {@link #FH$NO_SURFACE} if there is no surface down to there.
     */
    @Unique
    private int fh$findSurface(long column, int lowest) {
        int minY = this.noiseSettings.minY();
        int top = minY + this.noiseSettings.height();
        SurfaceLevelMemo.Entry known = this.fh$surfaceLevels == null ? null : this.fh$surfaceLevels.find(column);
        if (known != null) {
            if (known.found()) {
                return known.level();
            }
            top = known.level() - this.cellHeight;
        }
        this.fh$context.set(ColumnPos.getX(column), 0, ColumnPos.getZ(column));
        int level = top;
        for (; level >= minY && level >= lowest; level -= this.cellHeight) {
            if (this.initialDensityNoJaggedness.compute(this.fh$context.atY(level)) > FH$SURFACE_DENSITY) {
                this.fh$rememberSurface(column, level, true);
                return level;
            }
        }
        if (level < minY) {
            this.fh$rememberSurface(column, FH$NO_SURFACE, true);
        } else if (level < top) {
            this.fh$rememberSurface(column, level + this.cellHeight, false);
        }
        return FH$NO_SURFACE;
    }

    @Unique
    private void fh$rememberSurface(long column, int level, boolean found) {
        if (this.fh$surfaceLevels != null) {
            this.fh$surfaceLevels.put(column, level, found);
        }
    }
}
