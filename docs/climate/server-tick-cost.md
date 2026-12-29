# Server Tick Cost Of Climate Random Ticks And Far Chunks

- Scope: the per-tick work of the climate pass on chunks near players, and the vanilla loops over all loaded chunks.
- Code:
  - Climate pass (`com.teammoeg.frostedheart.content.climate`): `ClimateBlockUpdates`, `ClimatePassContext`, `ClimateTickFlags`, `ClimateTickBlocks`, `ClimateTickCache`, `ClimateTickSection`, `BrickBiomeCells`
  - Mixins for the pass (`mixin.minecraft.climate`): `BlockStateBaseMixin_ClimateTick`, `LevelChunkSectionMixin_ClimateTick`; entry point `mixin.minecraft.thermal.ServerLevelMixin_TemperatureUpdate`
  - Mixins for far chunks (`mixin.minecraft.misc`): `ServerChunkCacheMixin_IdleChunks`, `ChunkHolderMixin_PendingBroadcast`, `LevelTicksMixin_DistantChunks`, `ChunkMapMixin_SaveSweep` with `util.mixin.ChunkSaveSweep` and `util.mixin.ActiveChunkHolders`
- Tests: `ServerTickCostGameTests` (namespace `frostedheart_server_tick`)

## 1. Climate Pass

`ClimateBlockUpdates.tickAfterThunder` picks `randomTickSpeed` random blocks in each section that can have work. Most picks hit a block without any rule.

- **Flags per block state:** `ClimateTickFlags.of(BlockState)` caches which rules a state can trigger: `TRANSITION`, `SNOWABLE_LEAF`, `ICICLE_ROOT`, `PLANT`, `RANDOM_BLOCK`, `RANDOM_FLUID`. A pick with no flags ends after the block read.
- **Flags per section:** `ClimateTickFlags.of(LevelChunkSection)` caches the union over the section's palette. A section is visited when it has vanilla random ticks or one of the `SECTION_ELIGIBLE` flags.
  - `setBlockState` adds the flags of the new state. Removing a block does not remove flags, which matches a palette scan, because the palette also keeps states that are no longer used.
  - `recalcBlockCounts` clears the cached value.
  - A section with the global palette (more than `256` states) always counts as eligible.
- **Invalidation:** every cached value carries an epoch. `ClimateTickFlags.invalidate()` starts a new epoch, and each value is computed again on its next use. It runs after the recipe caches are rebuilt (`FHRecipeCachingReloadListener.buildRecipeLists`) and after tags are bound (`MinecraftThermalEvents.onTagsUpdated`). New code that changes what a rule reads must call it as well.
- **Block index per section:** `ClimateTickBlocks` stores one bit for every block with flags, and their count. A pick draws one number below `4096`. Numbers below the count stand for the blocks with flags, and all other numbers end the pick without reading a block. Every block keeps the chance of one in `4096` per pick.
  - `ClimatePassContext.SECTIONS_INDEXED_PER_TICK` limits the indexing to `8` sections per level tick. A section without an index reads one block per pick.
  - `setBlockState` updates the bit of the changed block. `recalcBlockCounts` and an invalidation drop the index.
  - An index takes about `560` bytes and exists only for sections that were ticked.
- **Biome of a brick center:** `WorldTemperature.naturalBiome` reads the biome at the center of a 4-block brick. `BrickBiomeCells` stores for each brick of a chunk which biome cell the blending of vanilla picks there. The pick depends only on the seed and the position, so it is never invalidated. The biome itself is read from the chunk on every call.
- **Weather and configuration:** `ClimatePassContext` holds them for one level tick. Each `ServerLevel` owns one. The overload without a context reads them on every call.
- **Order of rules for one pick:** transition or managed snow, snowable leaf, plant temperature, icicle root, vanilla block tick, fluid tick. The first three end the pick when they handle the block.

A mod that writes to a section's palette without `setBlockState` or `recalcBlockCounts` leaves the cached flags and the block index stale. Vanilla's own counters of ticking blocks have the same limit.

## 2. Far Chunks

A server with view distance `24` loads several thousand chunks, and only those near a player are ticked. These loops no longer visit every loaded chunk on every tick:

- **Chunk ticks (`ServerChunkCache.tickChunks`):** `ActiveChunkHolders.collect` replaces the walk over all loaded chunks. It looks up the chunks near a player (`DistanceManager.naturalSpawnChunkCounter`), the chunks with a ticket that forces ticks (`DistanceManager.forcedTickets`), and the chunks with changes to send. All other loaded chunks are not read, so their number does not add to the cost.
  - A `ChunkHolder` queues itself when `blockChanged` or `sectionLightChanged` gives it something to send. Code that marks a holder for a broadcast in another way must queue it as well.
  - Chunks forced through `ForgeChunkManager` with `ticking = true` keep their random ticks.
  - A change that a chunk without pending changes receives during the loop itself is sent one tick later. Changes in a chunk that has stopped ticking are sent when it ticks again.
- **Scheduled ticks (`LevelTicks.sortContainersToTick`):** a chunk whose scheduled ticks are due but out of range is checked again after `10` to `25` ticks. Chunks in range are not delayed. After a chunk comes into range, its overdue ticks run within `25` ticks, or together with the next tick that is scheduled in it.
- **Autosave (`ChunkMap.processUnloads`):** once per second `ChunkSaveSweep` splits the loaded chunks into `20` slices, and each tick checks one slice. Each chunk is therefore checked once per second. A chunk loaded in between joins the next split. Vanilla waits at least `10` seconds between two saves of the same chunk. Unloading a chunk and closing the world do not use this loop.
