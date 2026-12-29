# 热场自行蔓延与边界反复增删的修复

- Time: `2026-12-29 13:40:00 UTC`
- Author: `Claude`
- Status: `done`（整包专用服和 GameTest 已验证，未在客户端验证，未做多人和数小时长测）
- Scope: `SectionResidencyManager`、`TiledThermalField.ResidencyAnalysis`、`ThermalClimateSpreadGameTests`、`ThermalHeadlessValidationMain`、[运行合同](../docs/climate/thermal-runtime-control.md)

## 问题

2026-12-27 解耦气候以后，气候变化不再改动活跃格的焓。活跃的地面保留旧温度，和新的自然温度相差超过 3°C，于是请求邻格。邻格在下一次气候变化后又落后，再请求下一圈。没有任何热源时也会这样，起点只需要一次自然相变的接纳请求。

另有一处反复增删。边界外的固体邻格升温很慢，3 次维护内达不到 0.2°C，被当作已冷却删除，下一次维护又被请求。每秒 16 次接纳和约 14 次释放的预算一直用满，全部在主线程上。

## 改动

- 只向距热源所在 Section 不超过 `HEAT_SPREAD_SECTIONS = 2` 的 Section 扩张。正在相变的 Brick 在任何位置都仍可外扩一格。
- 邻面温差仍达到扩张阈值时，已接纳的 Brick 不再计入冷却。

## 验证

整包 0.7.0、Forge 47.4.0、专用服、1 个无头客户端、视距 10、模拟距离 8，新世界，气候在 4 分钟内降到约 -50°C，再按正常速度推进。计时来自临时探针，没有提交。

| 场景 | 版本 | 活动 Section | 活动格 | 每次维护（主线程） | 工作线程每秒 |
|---|---|---:|---:|---:|---:|
| 无热源，第 17399 tick | 改前 | 136 | 200,192 | 5.1 ms | 70 ms |
| 无热源，第 17399 tick | 改后 | 20 | 4,096 | 0.04 ms | 1.9 ms |
| 4 个篝火的木屋，第 12599 tick | 改前 | 176 | 289,216 | 8.7 ms | 131 ms |
| 4 个篝火的木屋，第 12599 tick | 改后 | 114 | 232,128 | 2.4 ms | 96 ms |

- 改前无热源的场景继续运行到第 25199 tick 时，已有 388 个 Section、912,000 格，每次维护 8.6 ms，工作线程每秒 276 ms，仍在增长。
- 木屋场景每 30 次维护里，超过 5 ms 的从 30 次降到 1 次。增删次数从 480 和 448 降到 16 和 8。
- 室内空气两版都是 42.45°C，地板相差 0.03°C，地下和屋外 5 到 20 格处最多相差 0.6°C。
- 上限取 1 个 Section 时工作线程更省（每秒 44 ms），但地下温度相差可达 4.5°C，所以取 2。
- 两项新 GameTest 在改后的代码上 2 轮全过，在改前的代码上 2 轮全失败：应只有 1 个 Brick 却有 6 个，已加入的 Brick 又被删掉（`200272` 变成 `20`）。
- `validateThermalInvariants` 23/23 通过，摘要与逐格扫描的对照加入了 `phaseMask`。

## 未完成

- 停火后的区域仍可能长期不退出，因为气候一直在变，温差很少低于 0.2°C。范围已有上限，退出条件没有改。
- `frostedheart_thermal_behavior` 有 4 项在改前就失败，都是按旧的休眠衰减默认值写的：`dormantEditAndInfraredMatchPerRecordHalfLife`、`dormantPermafrostAndOldCascadeAirDoNotRestartCascadeOnReload`、`phaseMaterialsAndMidTransitionRecordsCoolOnShortHalfLife`、`unloadedCabinAirAndDirtFloorRetainWarmthOnLongHalfLife`。
