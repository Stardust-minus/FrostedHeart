# Forge GameTest sources

This directory contains reusable Forge GameTest cases, test-only observers, catalogue fixtures and resources. They use the `gameTest` source set and are excluded from the ordinary production JAR.

Production source and data under `src/main/` and `src/generated/` define implemented behaviour. These tests describe the checks they perform; successful cases do not prove untested loads.

Start with the relevant system in [docs/README.md](../../docs/README.md). The `gameTest` source set and `runGameTestServer` task are configured in [build.gradle](../../build.gradle); temperature behaviour and configuration are described in [the thermal runtime contract](../../docs/climate/thermal-runtime-control.md).

Thermal tests retain input/source ownership, query and save lifecycle, quality recovery, gameplay integration, and current two-base/scattered/overload fixtures. One-off recording clients, retired capacity variants and duplicate entry wrappers were removed; their history is recorded in [the thermal consolidation](../../diary/2026-10-29_23-38-00_thermal-development-history.md#retired-validation-tools). Other systems' test code and fixture data are separate from that cleanup.

Use Java 17 and compile the test source set with `./gradlew compileGameTestJava` (`.\gradlew.bat compileGameTestJava` on Windows). For example, select the compact-storage checks with `./gradlew runGameTestServer -PgameTestNamespaces=frostedheart_compact_storage`. Runtime worlds, logs and profiling recordings are generated outputs and stay outside Git; test source and deliberate fixtures stay versioned.

For town staffing and housing queues, use `-I Scripts/town-scheduling-validation.init.gradle` and namespace `frostedheart_town_scheduling`. The same init file provides `runTownSchedulingClient`, which creates a disposable world and checks the rendered Mayor's Seal with actual management packets and mouse events; its JSON result must pass for the task to succeed. The [town synchronization reference](../../docs/town/persistence-and-runtime.md#验证入口) owns the scenarios, evidence and controlled temperature.

That client entry also calls `TownEditorClientChecks` for controlled component reply sequences. The returned `editorReplyChecks` list records completed checks; earlier result files without that field do not cover them. These added checks are prepared but unrun as of 2026-11-09, following the user's instruction not to build this change.

Player heating equipment checks use namespace `frostedheart_equipment_heating`:
real item capabilities, sustained body curves, stacked devices, fuel cadence and
reload, vest demand, reservoir energy conservation and the actual player tick.
Their gameplay contract and validation scope belong to
[player temperature](../../docs/climate/player-temperature.md).

For the shared thermal comparison baseline, run [`scripts/run-thermal-baseline.ps1`](../../scripts/run-thermal-baseline.ps1). The [baseline reference](../../docs/climate/thermal-validation-baseline.md) owns its scene list, recorded configuration, clocks and result interpretation.

The focused generator heating checks use `-PgameTestNamespaces=frostedheart_generator_heat`.
They cover the smooth center boost, unchanged boundary, overlap, player/crop/town/phase queries,
infrared updates, item caches, real T1/T2 production, four horizontal outlets across Chunk boundaries,
blocked/reopened outlets, physical enclosure heating, phase acknowledgements and tower lifecycle.
The real T1/T2 cases also check per-target power at temperature levels `10` and `1`,
fixed `2,000 W` radiation and discovery of both generator profile IDs. The formed
T2 warm-up check compares an exact steam dose with a short dose.
The [temperature composition reference](../../docs/climate/world-climate-and-temperature.md#7-analytic-control-fields)
owns the formula and units.

The heat-network check uses `-PgameTestNamespaces=frostedheart_heat_pipe_revalidation,frostedheart_t2_pressure`.
It covers fallback visits on real pipes, merge/removal/reconnect callbacks,
an actual absent/reloaded adjacent chunk, and the independent T2 pressure ledger.

The machine lifecycle checks use `-PgameTestNamespaces=frostedheart_heat_network,frostedheart_machine_state`.
`HeatNetworkLifecycleGameTests` forms real T2 towers and covers dismantling through a corner block, a tower chunk
that unloads while its consumer stays in memory, two towers on one pipeline, serving order in a shortage and the
goggles answer for an unconnected pipe. `TowerUpgradeGameTests` upgrades a T1 in place. `MachineStateGameTests`
rebuilds machines from their save data, checks that removed machines release their automation ports, and lands a
loaded contraption inside solid ground.

For infrared transport and actual GL display, run [`Scripts/run-infrared-network-e2e.py`](../../Scripts/run-infrared-network-e2e.py) with Java 17. It starts an isolated dedicated server, two rendering clients and an ordered TCP delay/rate proxy; the [infrared reference](../../docs/climate/infrared-view.md) owns its scenarios, invocation and verification limits.

The memory-lifecycle regressions use namespaces `frostedheart_preparation_retention`,
`frostedheart_geometry_input_order`, `frostedheart_checkpoint_boundary`, and
`frostedheart_persistence_overload`; `frostedheart_concurrent_save` covers accepted
and unaccepted input during a running solve. Their separate GameTest batches permit a
combined run without closing another test's live thermal runtime. They check
collection of completed builders before closing a heated world, actual adjacent
Page publication order when fair selection first visits the later input, incoming
geometry holds during unload-job cleanup, connecting Pages that are announced but
not yet installed, and a real flushed chunk save with every
thermal worker paused. The last test also reads disk NBT to check pending heat and
the changed block's material identity.

These focused checks complement the ordinary dedicated-server source/chunk
workload in [`Scripts/run-thermal-oom-repro.py`](../../Scripts/run-thermal-oom-repro.py).
The [memory evidence reference](../../docs/climate/thermal-server-memory-evidence.md)
records the confirmed reference defect, heap analysis, configuration differences,
and limits on attributing the original remote OOM.


Town connectivity and citizen road navigation checks use namespaces `frostedheart_town_connectivity,frostedheart_citizen_roads`:
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_town_connectivity,frostedheart_citizen_roads -PgameTestDirectory=build/citizen-road-gametest`.
The 28 cases cover component policy, entrance radii, building-port transfers, server-side vertical movement and dynamic obstacles,
local support/headroom checks, ladders, stairs and packet metadata. With the opt-in agent client bridge, create a disposable empty
singleplayer town and use `roads setup`, `roads populate`, `roads status` for a rendered fixture and observations.
The [citizen rendering contract](../../docs/town/citizen-rendering-at-scale.md#客户端道路站位与攀爬2026-11-13) owns the behavior and validation limits.


Section snapshot TTL checks use `frostedheart_section_cache`. Run it with the existing road suites:
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_town_connectivity,frostedheart_citizen_roads,frostedheart_section_cache -PgameTestDirectory=build/town-section-cache-gametest`.
The deterministic clock cases cover fresh/grace/hard-expiry boundaries, dirty deadlines, FIFO deduplication, coalesced cold readers,
capacity eviction, invalidation, failure and rollback. Two real-level cases exercise the state-write mixin and section-edge dirty propagation.

温度传感器验证使用命名空间 `frostedheart_temperature_sensor`，入口：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_temperature_sensor -PgameTestDirectory=build/temperature-sensor-gametest`。
覆盖真实世界中的阈值等号、反转、六面强/弱输出、负小数配置 NBT 恢复和定时重算；GUI 需客户端验收。

菜单数值与交易请求使用 `frostedheart_player_packets`，FTB 队伍变更后的数据归属使用 `frostedheart_team_change`，已移除产物的读档使用 `frostedheart_output_buffer`。

作物肥料验证使用命名空间 `frostedheart_fertilizer`：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_fertilizer -PgameTestDirectory=build/fertilizer-gametest`。
覆盖生长增产记账、成熟后施肥、预览、NBT 恢复、重置清理、多层根部及 Create 公共破坏掉落路径。行为与验证边界见[作物肥料](../../docs/climate/crop-fertilization.md)。

独立栽培橡树原型验证使用 `frostedheart_cultivated_oak` 命名空间；配置、试用方式和验证范围见[栽培橡树](../../docs/climate/cultivated-oak.md)。

口渴结算使用 `frostedheart_water_tick`：用真实玩家逐 tick 推进，与 `fixtures/water-two-phase-baseline.json` 对比水分、血量、饱食度和效果。该基线由两个阶段都执行的旧代码录制，改动口渴数值时需要同步更新。
玩家物品使用 `frostedheart_player_items`：合成格无关物品、火药桶掉落与引信、死亡保留、勘探工具、水分同步。
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_water_tick,frostedheart_player_items -PgameTestDirectory=build/player-gametest`。

物品守恒与方块掉落回归使用命名空间 `frostedheart_world_items`：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_world_items -PgameTestDirectory=build/world-items-gametest`。
覆盖雪袋的拖拽、合成取出、数字键、槽位对象替换、放置事件与客户端菜单雪量同步，雪铲中途损坏，衣柜两个半格的破坏（含创造模式）、关闭菜单与存盘标记，
双层压实雪台阶、施肥耕地、火药桶炸潜影盒的掉落，好奇心 Boss 被岩浆击杀的结算，以及植物枯死对下方方块的影响。界面操作需客户端验收。

玩家报告过的问题用命名空间 `frostedheart_reported_issues` 复查，每个用例的注释写明 TheWinterRescue 的 issue 编号：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_reported_issues -PgameTestDirectory=build/reported-issues-gametest`。
覆盖可可豆受冻后的朝向、Tetra 暴击后原木仍可继续砍，以及专用服务端右键村民打开交易菜单。暴击分别发生在挥斧开始、挥斧结束和一击即碎时，三种都用镶绿宝石的 Tetra 斧走真实的挖掘流程。TreeChop 不在 GameTest 运行环境中，用例以监听器代替：取消破坏并留下原木，同一刻的第二次破坏不取消，对应 `preventChopRecursion`。

方块状态共享数据验证使用命名空间 `frostedheart_block_state_data`，入口：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_block_state_data -PgameTestDirectory=build/block-state-gametest`。
覆盖全部已注册方块和流体的逐属性相邻状态、非法属性与取值、每个状态 18 项朝向支撑与逐项重算一致，以及点对点终端的形状复用。

区块生成捷径的等价性验证使用命名空间 `frostedheart_chunk_generation`：
`./gradlew --offline runGameTestServer -PgameTestNamespaces=frostedheart_chunk_generation -PgameTestDirectory=build/chunk-generation-gametest`。
使用原版噪声设置，将整格判断与逐方块计算对比，并覆盖结构地形修正、群系缓存和地表读写。整合包地形需用存档对比，方法见[区块生成的等价捷径](../../docs/worldgen/chunk-generation.md)。
