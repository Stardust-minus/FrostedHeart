# 区块生成的等价捷径

- 状态：与当前源码一致
- 核对日期：2026-12-29
- 范围：FH 对原版噪声地形、地表规则和群系查询的加速。只减少计算，不改变生成结果
- 代码入口：`FastNoiseEngine`、`mixin/minecraft/worldgen/`、`DensityGraphVisitor`、`DensityCellBound`、`NoiseCells`、`SurfaceLevelMemo`、`ChunkBiomeManager`、`SurfaceBlocks`

地形、群系和矿物由 TWR 的 `kubejs/data/` 决定，本页不说明那些数据。

## 约束

同一种子、同一区块生成顺序下，方块、群系、高度图、方块实体、待处理液体和结构必须与原版算法逐项相同。改这些类之后按[验证](#验证)重新对比。

## 各阶段

| 阶段 | 原版做法 | 现在的做法 | 等价条件 |
| --- | --- | --- | --- |
| 创建 `NoiseChunk` | 每个引用都重新复制一遍噪声路由，再按整棵子树的哈希去重 | `DensityGraphVisitor` 按对象身份记住副本，每个节点只复制一次 | `RandomState` 已把结构相同的节点合并成同一对象 |
| 填充噪声 | 每个 4×4×4 单元逐方块求密度、含水层和矿脉 | `DensityCellBound` 用八个角算出整格密度的上下界，能定号的单元整格处理 | 见下节 |
| 含水层 | 每个区块重新从世界顶部向下找每个采样列的初步地表 | `SurfaceLevelMemo` 在同一种子内共享结果；高空中心只查到够用的高度 | 只在没有旧区块混合、没有结构地形修正时共享 |
| 结构地形修正 | 每次采样遍历全部部件 | `BeardifierMixin_Reach` 记录影响范围，范围外直接为 0 | 原版贡献在 12 格外恒为 0 |
| 地表规则 | 每个实心方块重算一次带随机偏移的群系选择，并新建一个同步的缓存对象 | `ChunkBiomeManager` 按 4×4×4 群系单元缓存；八个候选相同时直接返回 | 群系已在 `BIOMES` 阶段定下，之后不变 |
| 地表读写 | 经 `ProtoChunk` 加锁并更新高度图 | `SurfaceBlocks` 直接读写区段；可能影响高度图、空区段或越界时走原路径 | 低于首个空位两格的写入不影响高度图 |
| 装饰 | 每次群系判断都重算 | `WorldGenRegion` 在 `FEATURES` 阶段使用 `ChunkBiomeManager` | 同地表规则 |

`ChunkAccessMixin_HeightRange` 让区块记住自己的高度范围，不再每次访问方块都查询维度类型。

## 整格处理的条件

`NoiseChunkMixin_UniformCells.fh$classifyCell` 在选中单元时判断：

- 密度下界大于 0，且单元不在矿脉高度内，或 `vein_toggle` 的绝对值上界小于 0.4：整格是默认方块。密度为正时原版含水层返回空，之后只有矿脉规则能换掉方块。矿脉高度取自原版 `OreVeinifier`：铜 0..50，铁 -60..-8。
- 密度上界小于 0，且这些方块能选到的所有含水层中心都是同一种全局流体、液面不高于单元底部：整格是空气。
- 其余单元逐方块计算。

`DensityCellBound` 不认识的密度函数使用它声明的最小值和最大值。新增自定义密度函数时，若它直接出现在 `final_density` 的插值之外，应像 `DepositDensity.passesThrough` 那样说明在哪里不改变输入，否则所有单元都会退回逐方块计算。结果仍然正确，只是变慢。

## 验证

- `./gradlew runGameTestServer -PgameTestNamespaces=frostedheart_chunk_generation -PgameTestDirectory=build/chunk-generation-gametest`：用原版噪声设置把整格结果与逐方块计算对比，并检查群系缓存和地表读写。
- 完整整合包：用修改前后的 JAR 和同一种子各生成一份存档，再运行 `python3 Scripts/compare_region_blocks.py <存档A> <存档B> <区块X> <区块Z> <边长>`。相邻区块的装饰互相覆盖，结果取决于装饰顺序，因此两次都要按固定顺序逐个请求 `FEATURES`，否则基线自己也会有少量差异。
