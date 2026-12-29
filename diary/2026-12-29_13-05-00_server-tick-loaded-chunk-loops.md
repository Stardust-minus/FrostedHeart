# 服务端 tick：已加载区块的遍历

- 作者：Claude（Opus 5.6）
- 时间：2026-12-29 13:05 UTC
- 状态：完成；只在专用服务端测过，未在客户端验证

## 起因

在完整整合包服务端上用 JFR 找每 tick 的热点。场景是空闲、5 名玩家分散站位、有塔和机器的基地、有居民的城镇。FrostedHeart 自己的部分里，气候随机刻占 18% 到 23%，其次是遍历已加载区块的几个循环。队伍遍历、能力查询、方块实体空转都很小：基地里全部 FrostedHeart 方块实体合计约 0.08 ms，67 支队伍约 0.1 ms。

## 改动

- `ActiveChunkHolders` 按坐标查找要 tick 的区块，代替 `ServerChunkCacheMixin_IdleChunks` 对全部 `ChunkHolder` 的逐个判断。原判断本身很轻，慢在每个 holder 都要从内存里读几个分散的对象。有改动要发送的 holder 在 `blockChanged`、`sectionLightChanged` 里排队。
- `ChunkSaveSweep` 每 20 tick 分一次组，不再每 tick 遍历一遍。
- `CitizenSimScheduler.isActive` 比较居民与玩家的 cell 距离，不再每秒为每名玩家建 17161 个 cell 的集合。

## 验证

同一进程内每 60 tick 切换一次新旧代码，成对比较 24 组，数字是服务端线程每 tick 的 CPU 时间：

| 场景 | 已加载区块 | 改前 | 改后 |
|---|---:|---:|---:|
| 空闲，3 次 | 3166 | 1.43 / 1.78 / 2.44 ms | 0.89 / 1.32 / 1.65 ms |
| 基地加 64 名居民的城镇，2 名玩家，3 次 | 约 4800 | 10.87 / 11.80 / 11.93 ms | 9.36 / 10.22 / 10.47 ms |
| 5 名玩家分散，只切换区块查找，3 次 | 约 12700 | 43.90 / 53.23 / 53.36 ms | 38.79 / 47.45 / 47.00 ms |

居民活跃刷新单独计时：5 名玩家时一次 1658 微秒降到 4.7 微秒，每秒一次。

`frostedheart_server_tick` 15 项通过，其中 4 项是新增：区块查找与全量扫描逐个对比、空闲区块的光照改动仍会发送、保存检查在区块加载和卸载时的行为、居民活跃范围与旧 cell 集合对比。`frostedheart_citizen_roads`、`frostedheart_town_connectivity`、`frostedheart_town_scheduling` 通过。`frostedheart`、`frostedheart_icicle`、`frostedheart_thin_ice` 等合跑有 5 项失败，未改动的 `master` 上失败的是同样 5 项。

更新了 `docs/climate/server-tick-cost.md` 和 `docs/town/hybrid-simulation-architecture.md`。

## 试过没有保留

`ThinIceEvents.standing` 改用 `getChunkNow` 读方块，每 tick 变化 -0.16 ± 0.23 ms，看不出效果，已撤回。

## 剩余

- 每秒一次的长 tick 来自 `SectionResidencyManager.maintain`：基地约多 12 ms，5 人分散约多 18 ms。
- 新生成的区块里，沙砾、泥土、黏土靠随机刻逐块变成冻土，基地场景每分钟约 8000 块，约七成的区块重复存盘由它引起。
