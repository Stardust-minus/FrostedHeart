package com.teammoeg.frostedheart.mixin.supplementaries;

import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;

/**
 * Keeps the server ticking while a freshly generated road sign looks for the nearest villages.
 * <p>
 * Supplementaries runs that search on its own thread, but {@code Level.getChunk} hands every candidate chunk back to
 * the server thread and blocks it until the chunk is ready, which froze the game for several seconds per sign.
 * The same chunks are now requested through the chunk source's future and only the search thread waits for them.
 */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.supplementaries.common.worldgen.StructureLocator", remap = false)
public abstract class StructureLocatorMixin_AsyncChunks {
    /** The request ticket lives for one tick, so an unlucky request may have to be repeated before the chunk is ready. */
    private static final int FH$MAX_REQUESTS = 20;

    @Redirect(method = "getStructuresAtChunkPos", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelReader;getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;",
            remap = true))
    private static ChunkAccess fh$waitOffServerThread(LevelReader level, int x, int z, ChunkStatus status)
            throws Exception {
        if (level instanceof ServerLevel world && !world.getServer().isSameThread()) {
            for (int request = 0; request < FH$MAX_REQUESTS; request++) {
                var future = world.getChunkSource().getChunkFuture(x, z, status, true);
                while (!future.isDone()) {
                    // The server thread stops answering once the world closes; do not keep the world alive by waiting.
                    if (!world.getServer().isRunning()) throw new CancellationException("World closed during structure search");
                    try {
                        future.get(1, TimeUnit.SECONDS);
                    } catch (TimeoutException ignored) {
                        // Check again whether the world is still open.
                    }
                }
                var chunk = future.join().left();
                if (chunk.isPresent()) return chunk.get();
            }
        }
        return level.getChunk(x, z, status);
    }
}
