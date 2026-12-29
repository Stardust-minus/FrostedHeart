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

import com.teammoeg.frostedheart.util.DensityCellBound;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Knows the box outside which every piece and junction adds exactly zero. */
@Mixin(Beardifier.class)
public abstract class BeardifierMixin_Reach implements DensityCellBound.StructureDensity {
    /** {@code getBeardContribution} is zero from 12 blocks on, {@code getBuryContribution} from 6, or 12 vertically. */
    @Unique
    private static final int FH$REACH = 12;

    @Shadow
    @Final
    protected ObjectListIterator<Beardifier.Rigid> pieceIterator;
    @Shadow
    @Final
    protected ObjectListIterator<JigsawJunction> junctionIterator;

    @Unique
    private int fh$minX = Integer.MAX_VALUE, fh$minY = Integer.MAX_VALUE, fh$minZ = Integer.MAX_VALUE;
    @Unique
    private int fh$maxX = Integer.MIN_VALUE, fh$maxY = Integer.MIN_VALUE, fh$maxZ = Integer.MIN_VALUE;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void fh$measureReach(ObjectListIterator<Beardifier.Rigid> pieces, ObjectListIterator<JigsawJunction> junctions, CallbackInfo ci) {
        while (this.pieceIterator.hasNext()) {
            Beardifier.Rigid piece = this.pieceIterator.next();
            if (piece.terrainAdjustment() != TerrainAdjustment.NONE) {
                BoundingBox box = piece.box();
                int ground = box.minY() + piece.groundLevelDelta();
                this.fh$include(box.minX(), Math.min(ground, box.minY()), box.minZ(), box.maxX(), Math.max(ground, box.maxY()), box.maxZ());
            }
        }
        this.pieceIterator.back(Integer.MAX_VALUE);
        while (this.junctionIterator.hasNext()) {
            JigsawJunction junction = this.junctionIterator.next();
            int x = junction.getSourceX(), y = junction.getSourceGroundY(), z = junction.getSourceZ();
            this.fh$include(x, y, z, x, y, z);
        }
        this.junctionIterator.back(Integer.MAX_VALUE);
    }

    @Unique
    private void fh$include(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.fh$minX = Math.min(this.fh$minX, minX - FH$REACH);
        this.fh$minY = Math.min(this.fh$minY, minY - FH$REACH);
        this.fh$minZ = Math.min(this.fh$minZ, minZ - FH$REACH);
        this.fh$maxX = Math.max(this.fh$maxX, maxX + FH$REACH);
        this.fh$maxY = Math.max(this.fh$maxY, maxY + FH$REACH);
        this.fh$maxZ = Math.max(this.fh$maxZ, maxZ + FH$REACH);
    }

    @Override
    public boolean fh$reaches(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return maxX >= this.fh$minX && minX <= this.fh$maxX && maxY >= this.fh$minY && minY <= this.fh$maxY
                && maxZ >= this.fh$minZ && minZ <= this.fh$maxZ;
    }

    @Inject(method = "compute", at = @At("HEAD"), cancellable = true)
    private void fh$zeroOutOfReach(DensityFunction.FunctionContext context, CallbackInfoReturnable<Double> cir) {
        int x = context.blockX(), y = context.blockY(), z = context.blockZ();
        if (!this.fh$reaches(x, y, z, x, y, z)) {
            cir.setReturnValue(0.0D);
        }
    }
}
