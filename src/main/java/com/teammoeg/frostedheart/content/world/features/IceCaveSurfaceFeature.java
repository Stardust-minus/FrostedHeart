package com.teammoeg.frostedheart.content.world.features;

import com.mojang.serialization.Codec;
import com.teammoeg.frostedheart.bootstrap.common.FHBlocks;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraftforge.common.Tags;

/** One pass per chunk, including its edges: floors, high walls, ceilings and ordinary lake tops. */
public final class IceCaveSurfaceFeature extends Feature<NoneFeatureConfiguration> {
    public IceCaveSurfaceFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        long seed = level.getSeed();
        int minX = context.origin().getX() & ~15;
        int minZ = context.origin().getZ() & ~15;
        if (!IceCaveTerrain.reachesChunk(level, minX, minZ)) return false;
        SimplexNoise cover = new SimplexNoise(RandomSource.create(level.getSeed() ^ 0x1ceca7eL));
        SimplexNoise material = new SimplexNoise(RandomSource.create(level.getSeed() ^ 0x57a1beL));
        SimplexNoise lake = new SimplexNoise(RandomSource.create(level.getSeed() ^ 0x1a4e1ceL));
        Long2ObjectOpenHashMap<BlockState> changes = new Long2ObjectOpenHashMap<>();
        LongOpenHashSet surfaces = new LongOpenHashSet();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Nothing is written before the scan ends, so every block is read and classified once.
        Snapshot blocks = new Snapshot(level, minX, minZ);
        for (int x = minX; x < minX + 16; x++) for (int z = minZ; z < minZ + 16; z++) {
            int top = blocks.top(x, z);
            for (int y = blocks.minY; y <= top; y++) {
                byte kind = blocks.kind(x, y, z);
                boolean water = (kind & WATER) != 0 && (blocks.kind(x, y + 1, z) & AIR) != 0;
                boolean rock = (kind & ROCK) != 0;
                boolean air = (kind & AIR) != 0;
                if (!(water || rock && blocks.touches(x, y, z, AIR) || air && blocks.touches(x, y, z, ORE))) continue;
                if (!IceCaveTerrain.inBiome(level, pos.set(x, y, z))) continue;
                if (water) {
                    // The entire ordinary water surface is sealed, irrespective of the wall coverage mask.
                    double n = lake.getValue(x * .16, z * .16);
                    changes.put(pos.asLong(), n > .45
                            ? (n > .62 ? Blocks.PACKED_ICE : Blocks.ICE).defaultBlockState()
                            : IceCaveThinIce.surface(seed, x, z));
                    continue;
                }
                double n = cover.getValue(x * .075, y * .075, z * .075);
                if (n > .42) continue;
                if (rock) {
                    if (IceCaveTerrain.springNearby(level, pos)) continue;
                    BlockState ice = Blocks.ICE.defaultBlockState();
                    changes.put(pos.asLong(), ice);
                    surfaces.add(pos.asLong());
                    // A second inward layer varies shell depth without filling narrow passage air or consuming ore.
                    if (n < -.35) for (Direction side : Direction.values()) {
                        BlockPos inner = pos.relative(side);
                        if ((inner.getX() & ~15) == minX && (inner.getZ() & ~15) == minZ
                                && (blocks.kind(inner.getX(), inner.getY(), inner.getZ()) & ROCK) != 0
                                && IceCaveTerrain.inBiome(level, inner) && !IceCaveTerrain.springNearby(level, inner)) {
                            changes.put(inner.asLong(), ice);
                        }
                    }
                } else {
                    // Four original free cells leave two even when both opposite ore faces receive a shell.
                    for (Direction side : Direction.values()) {
                        if ((blocks.kind(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ()) & ORE) != 0
                                && level.getBlockState(pos.relative(side.getOpposite())).isAir()
                                && level.getBlockState(pos.relative(side.getOpposite(), 2)).isAir()
                                && level.getBlockState(pos.relative(side.getOpposite(), 3)).isAir()
                                && !IceCaveTerrain.springNearby(level, pos)) {
                            changes.put(pos.asLong(), Blocks.ICE.defaultBlockState());
                            surfaces.add(pos.asLong());
                            break;
                        }
                    }
                }
            }
        }
        applyBands(material, seed, surfaces, changes);
        // Read the original surface before writing, so the scan cannot grow its own next layer recursively.
        changes.long2ObjectEntrySet().forEach(entry -> level.setBlock(BlockPos.of(entry.getLongKey()), entry.getValue(), 2));
        return !changes.isEmpty();
    }

    private static final byte AIR = 1, ROCK = 2, ORE = 4, WATER = 8;

    /** Block kinds of one chunk and the blocks touching it, from the bottom of the scan to one above the highest column. */
    private static final class Snapshot {
        private static final int WIDTH = 18;
        private final int minX, minZ, minY;
        private final int[] tops = new int[16 * 16];
        private final byte[] kinds;

        Snapshot(WorldGenLevel level, int minX, int minZ) {
            this.minX = minX;
            this.minZ = minZ;
            this.minY = Math.max(IceCaveTerrain.MIN_Y, level.getMinBuildHeight() + 1);
            int highest = minY - 1;
            for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                int top = Math.min(IceCaveTerrain.MAX_Y, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, minX + x, minZ + z) - 6);
                tops[x << 4 | z] = top;
                highest = Math.max(highest, top);
            }
            int height = highest - minY + 3;
            kinds = new byte[WIDTH * WIDTH * height];
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            Reference2ByteOpenHashMap<BlockState> known = new Reference2ByteOpenHashMap<>();
            known.defaultReturnValue((byte) -1);
            for (int y = 0, index = 0; y < height; y++) for (int z = 0; z < WIDTH; z++) for (int x = 0; x < WIDTH; x++, index++) {
                BlockState state = level.getBlockState(pos.set(minX - 1 + x, minY - 1 + y, minZ - 1 + z));
                byte kind = known.getByte(state);
                if (kind == -1) known.put(state, kind = classify(state));
                kinds[index] = kind;
            }
        }

        private static byte classify(BlockState state) {
            return (byte) ((state.isAir() ? AIR : 0) | (IceCaveTerrain.stone(state) ? ROCK : 0)
                    | (state.is(Tags.Blocks.ORES) ? ORE : 0) | (state.is(Blocks.WATER) ? WATER : 0));
        }

        int top(int x, int z) {
            return tops[x - minX << 4 | z - minZ];
        }

        byte kind(int x, int y, int z) {
            return kinds[index(x, y, z)];
        }

        boolean touches(int x, int y, int z, byte kind) {
            int i = index(x, y, z);
            return ((kinds[i - 1] | kinds[i + 1] | kinds[i - WIDTH] | kinds[i + WIDTH]
                    | kinds[i - WIDTH * WIDTH] | kinds[i + WIDTH * WIDTH]) & kind) != 0;
        }

        private int index(int x, int y, int z) {
            return ((y - minY + 1) * WIDTH + z - minZ + 1) * WIDTH + x - minX + 1;
        }
    }

    static void applyBands(SimplexNoise noise, long seed, LongOpenHashSet surfaces,
            Long2ObjectOpenHashMap<BlockState> changes) {
        Long2ObjectOpenHashMap<BlockState> candidates = new Long2ObjectOpenHashMap<>();
        BlockState[] columns = new BlockState[16 * 16];
        for (long packed : surfaces) {
            BlockPos pos = BlockPos.of(packed);
            int column = (pos.getX() & 15) * 16 + (pos.getZ() & 15);
            BlockState material = columns[column];
            if (material == null) {
                material = bandMaterial(noise, pos.getX(), pos.getZ());
                if (material.is(FHBlocks.THIN_ICE_BLOCK.get())) {
                    material = IceCaveThinIce.surface(seed, pos.getX(), pos.getZ());
                }
                columns[column] = material;
            }
            if (!material.is(Blocks.ICE)) candidates.put(packed, material);
        }
        // Count only actual exposed shell blocks, never the buried second layer. A candidate
        // clipped by terrain or this chunk must still contain at least four connected cells.
        while (!candidates.isEmpty()) {
            long start = candidates.keySet().iterator().nextLong();
            BlockState material = candidates.remove(start);
            List<BlockPos> group = new ArrayList<>();
            group.add(BlockPos.of(start));
            for (int i = 0; i < group.size(); i++) for (Direction direction : Direction.values()) {
                BlockPos neighbor = group.get(i).relative(direction);
                if (candidates.get(neighbor.asLong()) == material) {
                    candidates.remove(neighbor.asLong());
                    group.add(neighbor);
                }
            }
            if (group.size() >= 4) for (BlockPos pos : group) changes.put(pos.asLong(), material);
        }
    }

    private static BlockState bandMaterial(SimplexNoise noise, int x, int z) {
        // Broad, slowly varying ribbons, restricted to fewer regions. Absolute coordinates
        // keep their material mask continuous across chunks and vertical along high walls.
        if (noise.getValue(x * .008 + 417, z * .008 - 831) < .25) return Blocks.ICE.defaultBlockState();
        double n = noise.getValue(x * .018, z * .018);
        if (n > .35 && n < .55) return Blocks.PACKED_ICE.defaultBlockState();
        if (n > -.65 && n < -.50) return Blocks.BLUE_ICE.defaultBlockState();
        if (n > -.15 && n < .05) return FHBlocks.THIN_ICE_BLOCK.get().defaultBlockState();
        return Blocks.ICE.defaultBlockState();
    }
}
