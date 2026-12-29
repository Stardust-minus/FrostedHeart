# 气候随机刻的方块索引与红外自然温度取值

- Time: `2026-12-29 14:20:00 UTC`
- Author: `Claude`
- Status: `done`（整包专用服和 GameTest 已验证，未在客户端验证）
- Scope: `ClimateBlockUpdates`、`ClimateTickFlags`、`ClimateTickBlocks`、`ClimateTickSection`、`ClimatePassContext`、`BrickBiomeCells`、`WorldTemperature.naturalBiome`、`InfraredCapture`、`ServerTickCostGameTests`、[服务端 tick 开销](../docs/climate/server-tick-cost.md)、[红外](../docs/climate/infrared-view.md)

## 问题

整包专用服只有 1 个静止玩家时，气候随机刻占主线程采样的三分之一，是最大的一项。每 tick 处理 208 个区块、1,320 个 Section、3,960 次抽样，其中只有 257 次抽到有规则的方块。其余 94% 只是把方块读出来再丢掉，读取又大多不在 CPU 缓存里。命中的抽样里，一半时间花在查群系上。

## 改动

- 每个被 tick 过的 Section 用位图记下有规则的方块和数量。抽样先用一个随机数判断是否命中，没命中就不读方块。每个方块被抽中的概率不变，仍是每次抽样 1/4096。
- 每 tick 最多给 8 个 Section 建位图，没建好的仍按原来的方式抽样。
- 每个区块记下各 Brick 中心在原版群系混合里落到哪个群系格。这只取决于种子和坐标，不会过期。群系本身每次仍从区块读取。
- 红外合成解析热场时，维度和群系项每个 Brick 只算一次，气候取本次请求已经备好的表。

## 验证

同一份存档、同一位置，改前改后交替各 3 轮。整包 0.7.0、Forge 47.4.0、视距 10、模拟距离 8、`-Xmx6G`、8 个可见处理器。气候随机刻的时间由临时探针直接计时，没有提交。

| 项目 | 改前 | 改后 |
|---|---:|---:|
| 气候随机刻，晴天，每 tick 平均 | 1.34 ms（1.30 至 1.39） | 0.94 ms（0.82 至 1.00） |
| 气候随机刻，暴风雪，每 tick 平均 | 1.94 ms（1.78 至 2.02） | 1.47 ms（1.34 至 1.53） |
| 红外请求，24 格半径的能量塔热场，每次中位数 | 17.0 ms（14.4 至 26.2，4 轮） | 3.7 ms（3.2 至 4.3，3 轮） |

红外的数字来自 `realGeneratorFieldHeatsDisplayWithoutPhysicsAndClearsItsOldRange` 自带的计时，预热 256 次后取 100 次。改前改后的回复都是 4,262,500 和 4,036,400 字节，与逐块取值时一样多。玩家开着红外时每 40 tick 请求一次。

- 新增 GameTest 检查位图与逐格扫描一致、每个方块被抽中的次数符合期望、重载后位图作废，以及 Brick 群系与 `Level.getBiome` 在每个高度上一致，包括中途换掉群系之后。
- `frostedheart_server_tick` 14/14 通过。
- 气候、积雪、热模拟、红外等 33 个命名空间共 308 项，改后失败 12 项。改前的代码同样失败这 12 项，另外还失败 2 项新增的蔓延测试。

## 未完成

- 每 tick 仍要读一遍 208 个区块的全部 Section 对象头，约占主线程采样的 7%。可以在区块上再存一份需要处理的 Section 位图，本次没有做。
- 暴风雪时约四成时间在 `SnowAccumulationRules.tryAccumulateExtraSnow`，没有改动。
