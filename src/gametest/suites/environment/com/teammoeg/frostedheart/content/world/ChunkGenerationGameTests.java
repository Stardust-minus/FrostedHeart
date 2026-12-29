package com.teammoeg.frostedheart.content.world;

import com.teammoeg.frostedheart.util.ChunkBiomeManager;
import com.teammoeg.frostedheart.util.NoiseCells;
import com.teammoeg.frostedheart.util.SurfaceBlocks;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumSet;
import java.util.List;

/** The chunk generation shortcuts must give the blocks and biomes of the original per-block code. */
@GameTestHolder("frostedheart_chunk_generation")
@PrefixGameTestTemplate(false)
public final class ChunkGenerationGameTests {
    private static final int CELLS_XZ = 4, CELL_WIDTH = 4;

    /**
     * A beardifier without a declared range makes every cell bound infinite, so the second chunk evaluates
     * each block and shares nothing. Both must agree on the blocks and on which fluids get an update.
     */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void uniformCellsMatchBlockEvaluation(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var random = RandomSource.create(20261229L);
        int[] cells = new int[3];
        for (long seed = 0; seed < 4; seed++) {
            var state = RandomState.create(settings, access.lookupOrThrow(Registries.NOISE), seed);
            for (int i = 0; i < 6; i++) {
                // Neighbouring chunks reuse each other's surface levels, so visit them in pairs.
                int chunkX = random.nextInt(4000) - 2000, chunkZ = random.nextInt(4000) - 2000;
                compareChunk(helper, settings, state, new ChunkPos(chunkX, chunkZ), DensityFunctions.BeardifierMarker.INSTANCE, cells);
                compareChunk(helper, settings, state, new ChunkPos(chunkX + 1, chunkZ), DensityFunctions.BeardifierMarker.INSTANCE, cells);
            }
        }
        helper.assertTrue(cells[NoiseCells.SOLID] > 1000 && cells[NoiseCells.AIR] > 1000 && cells[NoiseCells.MIXED] > 1000,
                "Every kind of cell must be covered: " + cells[0] + ", " + cells[1] + ", " + cells[2]);
        helper.succeed();
    }

    private static void compareChunk(GameTestHelper helper, NoiseGeneratorSettings settings, RandomState state, ChunkPos chunk,
                                     DensityFunctions.BeardifierOrMarker structures, int[] cells) {
        NoiseChunk fast = noiseChunk(settings, state, chunk, structures);
        NoiseChunk reference = noiseChunk(settings, state, chunk, new Unbounded(structures));
        int cellHeight = settings.noiseSettings().getCellHeight(), minCellY = Math.floorDiv(settings.noiseSettings().minY(), cellHeight);
        fast.initializeForFirstCellX();
        reference.initializeForFirstCellX();
        for (int cellX = 0; cellX < CELLS_XZ; cellX++) {
            fast.advanceCellX(cellX);
            reference.advanceCellX(cellX);
            for (int cellZ = 0; cellZ < CELLS_XZ; cellZ++) {
                for (int cellY = settings.noiseSettings().height() / cellHeight - 1; cellY >= 0; cellY--) {
                    fast.selectCellYZ(cellY, cellZ);
                    reference.selectCellYZ(cellY, cellZ);
                    cells[((NoiseCells) fast).fh$selectedCell()]++;
                    helper.assertTrue(((NoiseCells) reference).fh$selectedCell() == NoiseCells.MIXED, "The reference must evaluate every block");
                    for (int block = 0; block < CELL_WIDTH * CELL_WIDTH * cellHeight; block++) {
                        int x = chunk.getMinBlockX() + cellX * CELL_WIDTH + (block & 3), z = chunk.getMinBlockZ() + cellZ * CELL_WIDTH + (block >> 2 & 3);
                        int inCellY = block >> 4, y = (minCellY + cellY) * cellHeight + inCellY;
                        BlockState expected = sample(reference, x, y, z, (double) inCellY / cellHeight);
                        BlockState actual = sample(fast, x, y, z, (double) inCellY / cellHeight);
                        boolean fluid = expected != null && !expected.getFluidState().isEmpty();
                        if (expected != actual || fluid && reference.aquifer().shouldScheduleFluidUpdate() != fast.aquifer().shouldScheduleFluidUpdate()) {
                            helper.fail("Chunk " + chunk + " block " + x + " " + y + " " + z + ": expected " + expected + " but got " + actual);
                        }
                    }
                }
            }
            fast.swapSlices();
            reference.swapSlices();
        }
    }

    /** Structures only shape the terrain near their pieces; cells out of reach may still be skipped. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void structureTerrainMatchesBlockEvaluation(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var state = RandomState.create(settings, access.lookupOrThrow(Registries.NOISE), 5L);
        var random = RandomSource.create(5L);
        int[] cells = new int[3];
        for (TerrainAdjustment adjustment : TerrainAdjustment.values()) {
            var chunk = new ChunkPos(random.nextInt(4000) - 2000, random.nextInt(4000) - 2000);
            int x = chunk.getMinBlockX() + 12, y = 60 + random.nextInt(20), z = chunk.getMinBlockZ() - 6;
            var pieces = ObjectArrayList.of(new Beardifier.Rigid(new BoundingBox(x, y, z, x + 9, y + 7, z + 12), adjustment, 1));
            var junctions = ObjectArrayList.of(new JigsawJunction(x - 20, y + 3, z + 20, 0, StructureTemplatePool.Projection.RIGID));
            var structures = new Beardifier(pieces.iterator(), junctions.iterator());
            compareChunk(helper, settings, state, chunk, structures, cells);
            helper.assertTrue(structures.compute(new DensityFunction.SinglePointContext(x + 4, y + 1, z + 6)) != 0.0D || adjustment == TerrainAdjustment.NONE,
                    "The piece must change the terrain");
        }
        helper.assertTrue(cells[NoiseCells.SOLID] > 100 && cells[NoiseCells.AIR] > 100 && cells[NoiseCells.MIXED] > 100, "Every kind of cell must be covered");
        helper.succeed();
    }

    /** Same density without any declared range or reach. */
    private record Unbounded(DensityFunction density) implements DensityFunctions.BeardifierOrMarker {
        @Override
        public double compute(DensityFunction.FunctionContext context) {
            return density.compute(context);
        }

        @Override
        public void fillArray(double[] values, DensityFunction.ContextProvider provider) {
            provider.fillAllDirectly(values, this);
        }

        @Override
        public double minValue() {
            return Double.NEGATIVE_INFINITY;
        }

        @Override
        public double maxValue() {
            return Double.POSITIVE_INFINITY;
        }
    }

    private static NoiseChunk noiseChunk(NoiseGeneratorSettings settings, RandomState state, ChunkPos chunk, DensityFunctions.BeardifierOrMarker beardifier) {
        var lava = new Aquifer.FluidStatus(-54, Blocks.LAVA.defaultBlockState());
        var water = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
        return new NoiseChunk(CELLS_XZ, state, chunk.getMinBlockX(), chunk.getMinBlockZ(), settings.noiseSettings(), beardifier, settings,
                (x, y, z) -> y < -54 ? lava : water, Blender.empty());
    }

    private static BlockState sample(NoiseChunk noise, int x, int y, int z, double yFraction) {
        noise.updateForY(y, yFraction);
        noise.updateForX(x, (double) (x & 3) / CELL_WIDTH);
        noise.updateForZ(z, (double) (z & 3) / CELL_WIDTH);
        return noise.getInterpolatedState();
    }

    @GameTest(template = "empty")
    public static void chunkBiomeManagerMatchesOriginal(GameTestHelper helper) {
        List<Holder.Reference<Biome>> biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME).holders().toList();
        for (int patch : new int[]{1, 3, 8}) {
            // Patches of one, three and eight biome cells cover mixed as well as uniform neighbourhoods.
            BiomeManager.NoiseBiomeSource source = (x, y, z) -> biomes.get(Math.floorMod(
                    Math.floorDiv(x, patch) * 7 + Math.floorDiv(y, patch) * 13 + Math.floorDiv(z, patch) * 31, Math.min(5, biomes.size())));
            for (ChunkPos chunk : List.of(new ChunkPos(0, 0), new ChunkPos(-1, 7), new ChunkPos(-12345, 6789))) {
                var original = new BiomeManager(source, BiomeManager.obfuscateSeed(patch * 31L + chunk.toLong()));
                var cached = new ChunkBiomeManager(original, chunk, helper.getLevel());
                var pos = new BlockPos.MutableBlockPos();
                int minY = helper.getLevel().getMinBuildHeight() - 6, maxY = helper.getLevel().getMaxBuildHeight() + 6;
                // One block beyond every side also covers the fallback.
                for (int x = chunk.getMinBlockX() - 1; x <= chunk.getMaxBlockX() + 1; x++) {
                    for (int z = chunk.getMinBlockZ() - 1; z <= chunk.getMaxBlockZ() + 1; z++) {
                        for (int y = minY; y <= maxY; y++) {
                            pos.set(x, y, z);
                            if (original.getBiome(pos) != cached.getBiome(pos)) {
                                helper.fail("Biome differs at " + pos.toShortString());
                            }
                        }
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void surfaceBlocksMatchChunkAccess(GameTestHelper helper) {
        var level = helper.getLevel();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        BlockState[] palette = {Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(), Blocks.AIR.defaultBlockState(),
                Blocks.WATER.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.LAVA.defaultBlockState()};
        var types = EnumSet.of(Heightmap.Types.OCEAN_FLOOR_WG, Heightmap.Types.WORLD_SURFACE_WG);
        var expected = new ProtoChunk(new ChunkPos(3, -5), UpgradeData.EMPTY, level, biomes, null);
        var actual = new ProtoChunk(new ChunkPos(3, -5), UpgradeData.EMPTY, level, biomes, null);
        for (ProtoChunk chunk : List.of(expected, actual)) {
            for (BlockPos pos : BlockPos.betweenClosed(48, level.getMinBuildHeight(), -80, 63, 40, -65)) {
                chunk.setBlockState(pos, Blocks.STONE.defaultBlockState(), false);
            }
            Heightmap.primeHeightmaps(chunk, types);
        }
        var blocks = new SurfaceBlocks(actual);
        var random = RandomSource.create(77L);
        for (int i = 0; i < 200_000; i++) {
            BlockPos pos = new BlockPos(48 + random.nextInt(16), level.getMinBuildHeight() - 2 + random.nextInt(140), -80 + random.nextInt(16));
            BlockState state = palette[random.nextInt(palette.length)];
            expected.setBlockState(pos, state, false);
            blocks.set(pos, state);
            helper.assertTrue(expected.getBlockState(pos) == blocks.get(pos), "Read after write differs at " + pos);
        }
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
            for (Heightmap.Types type : types) {
                helper.assertTrue(expected.getHeight(type, x, z) == actual.getHeight(type, x, z), "Height map " + type + " differs");
            }
            for (int y = level.getMinBuildHeight(); y < 100; y++) {
                BlockPos pos = new BlockPos(48 + x, y, -80 + z);
                helper.assertTrue(expected.getBlockState(pos) == actual.getBlockState(pos), "Block differs at " + pos);
            }
        }
        helper.succeed();
    }
}
