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

import com.teammoeg.frostedheart.util.NoiseCells;
import com.teammoeg.frostedheart.util.OpenSkyAquifer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class AquiferMixin_OpenSky implements OpenSkyAquifer {
    /** A centre more than this far above the preliminary surface always holds the global fluid ({@code computeFluid}). */
    @Unique
    private static final int FH$SURFACE_CLEARANCE = 20;
    @Unique
    private static final Aquifer.FluidStatus FH$MIXED = new Aquifer.FluidStatus(0, Blocks.AIR.defaultBlockState());

    @Shadow
    @Final
    private NoiseChunk noiseChunk;
    @Shadow
    @Final
    private PositionalRandomFactory positionalRandomFactory;
    @Shadow
    @Final
    private Aquifer.FluidPicker globalFluidPicker;
    @Shadow
    @Final
    protected Aquifer.FluidStatus[] aquiferCache;
    @Shadow
    @Final
    protected long[] aquiferLocationCache;
    @Shadow
    @Final
    protected int minGridX;
    @Shadow
    @Final
    protected int minGridY;
    @Shadow
    @Final
    protected int minGridZ;
    @Shadow
    @Final
    protected int gridSizeX;
    @Shadow
    @Final
    protected int gridSizeZ;

    /** Common fluid of each layer of centres, {@link #FH$MIXED} if there is none, null if not looked at yet. */
    @Unique
    private Aquifer.FluidStatus[] fh$layers;

    @Shadow
    protected abstract int getIndex(int gridX, int gridY, int gridZ);

    @Inject(method = "computeFluid", at = @At("HEAD"), cancellable = true)
    private void fh$skipSurfaceSearch(int x, int y, int z, CallbackInfoReturnable<Aquifer.FluidStatus> cir) {
        if (((NoiseCells) this.noiseChunk).fh$isSurfaceBelow(x, z, y - FH$SURFACE_CLEARANCE)) {
            cir.setReturnValue(this.globalFluidPicker.computeFluid(x, y, z));
        }
    }

    @Override
    public boolean fh$isOpenSky(int bottomY, int topY) {
        // The same centre layers computeSubstance visits: the layer of the block and its neighbours.
        int firstLayer = Math.floorDiv(bottomY + 1, 12) - 1, lastLayer = Math.floorDiv(topY + 1, 12) + 1;
        Aquifer.FluidStatus fluid = this.fh$layer(firstLayer);
        for (int layer = firstLayer + 1; layer <= lastLayer; layer++) {
            if (this.fh$layer(layer) != fluid) {
                return false;
            }
        }
        if (fluid == FH$MIXED || fluid.at(bottomY) != Blocks.AIR.defaultBlockState()) {
            return false;
        }
        for (int y = bottomY; y <= topY; y++) {
            if (this.globalFluidPicker.computeFluid(this.minGridX * 16, y, this.minGridZ * 16).at(y).is(Blocks.LAVA)) {
                return false;
            }
        }
        return true;
    }

    @Unique
    private Aquifer.FluidStatus fh$layer(int gridY) {
        if (this.fh$layers == null) {
            this.fh$layers = new Aquifer.FluidStatus[this.aquiferCache.length / (this.gridSizeX * this.gridSizeZ)];
        }
        Aquifer.FluidStatus common = this.fh$layers[gridY - this.minGridY];
        if (common == null) {
            this.fh$layers[gridY - this.minGridY] = common = this.fh$findCommonFluid(gridY);
        }
        return common;
    }

    /** Stops at the first centre near or below the surface, so it never starts the expensive surroundings search. */
    @Unique
    private Aquifer.FluidStatus fh$findCommonFluid(int gridY) {
        Aquifer.FluidStatus common = null;
        for (int gridZ = this.minGridZ; gridZ < this.minGridZ + this.gridSizeZ; gridZ++) {
            for (int gridX = this.minGridX; gridX < this.minGridX + this.gridSizeX; gridX++) {
                int index = this.getIndex(gridX, gridY, gridZ);
                Aquifer.FluidStatus fluid = this.aquiferCache[index];
                if (fluid == null) {
                    long centre = this.fh$centre(index, gridX, gridY, gridZ);
                    int x = BlockPos.getX(centre), y = BlockPos.getY(centre), z = BlockPos.getZ(centre);
                    if (!((NoiseCells) this.noiseChunk).fh$isSurfaceBelow(x, z, y - FH$SURFACE_CLEARANCE)) {
                        return FH$MIXED;
                    }
                    this.aquiferCache[index] = fluid = this.globalFluidPicker.computeFluid(x, y, z);
                }
                if (common != null && common != fluid) {
                    return FH$MIXED;
                }
                common = fluid;
            }
        }
        return common;
    }

    /** Position of a centre, from the same random sequence and cache as {@code computeSubstance}. */
    @Unique
    private long fh$centre(int index, int gridX, int gridY, int gridZ) {
        long centre = this.aquiferLocationCache[index];
        if (centre == Long.MAX_VALUE) {
            RandomSource random = this.positionalRandomFactory.at(gridX, gridY, gridZ);
            centre = BlockPos.asLong(gridX * 16 + random.nextInt(10), gridY * 12 + random.nextInt(9), gridZ * 16 + random.nextInt(10));
            this.aquiferLocationCache[index] = centre;
        }
        return centre;
    }
}
