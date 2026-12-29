# 区块生成提速，结果逐方块不变

- 作者：Claude
- 时间：2026-12-29 12:40 UTC
- 状态：已完成，未在客户端验证
- 分支：`perf/worldgen`

## 背景

跑图卡顿的一部分来自区块生成。TWR 的噪声路由引用多、地表规则对每个方块查询群系，同机测试每区块约 185 毫秒 CPU，接近原版世界的两倍。

## 改动

- `DensityGraphVisitor`：每个 `NoiseChunk` 对噪声路由的共享节点只复制一次。
- `ChunkBiomeManager`、`SurfaceBiome`、`SurfaceBlocks`：地表和装饰阶段的群系缓存，地表阶段直接读写区段。
- `NoiseChunkMixin_UniformCells`、`DensityCellBound`、`AquiferMixin_OpenSky`：全实心和全空气的单元整格处理。替换从不生效的 `NoiseChunkFastPathMixin`；那个条件若真的启用会丢失矿脉。
- `SurfaceLevelMemo`、`BeardifierMixin_Reach`：相邻区块共享初步地表高度，结构地形修正按范围跳过。
- 冰洞覆冰和装饰特征只读取、分类一次方块；够不到冰洞群系的区块直接返回。
- `ChunkAccessMixin_HeightRange`：区块记住自己的高度范围。

等价条件和新增密度函数时的注意事项写在 `docs/worldgen/chunk-generation.md`。生成内容、频率和数值没有改动。

## 验证

- 完整 TWR 整合包（未装客户端专用模组）的专用服务端，同一种子，8 个处理器，三个区域共 800 个区块，基线与本分支交替各 3 次：每区块 CPU 176–195 → 74–86 毫秒，12.8–13.9 → 33.8–37.8 区块/秒，每区块分配 33 → 13 MB。同机原版 Forge 为 28–34 区块/秒。机器同时有别的任务，绝对值只作参考。
- 用 `Scripts/compare_region_blocks.py` 逐方块对比修改前后的存档：主世界 12 个区域共 1780 个区块、End 208 个、Nether 100 个，方块、群系、高度图、方块实体、结构和计划刻全部一致。两次都按固定顺序逐块装饰；不固定顺序时基线自己也有少量差异。
- GameTest `frostedheart_chunk_generation` 4 个用例通过，冰洞和热液矿床的既有用例通过。默认命名空间里有 3 个用例失败，`master` 上同样失败：`elapsedTimeRefreshesInfraredWithoutEditingStoredEnergy`、`randomEntryConvertsWithoutPageAndCarriesExactEnthalpy`、`sampleConditionalNoiseTerrain`（后者需要预先准备采样资源）。

## 没有采用

- 把噪声梯度表摊平：单独对比没有可分辨的收益，已删除。
- `ColumnCachingBiomeResolver` 只识别 `MultiNoiseBiomeSource`，TWR 使用 `DepositBiomeSource`，主世界不会经过它。本次未改。

## 后续

- 噪声阶段剩余时间主要在角点密度上。高空角点可以先判断正负、需要时再算精确值，尚未实现。
- 在 Gradle 构建缓存命中时，`compileJava` 不带 mixin refmap，打出的 JAR 无法启动。构建发布包时使用 `--no-build-cache`，或在构建脚本里把 refmap 声明为输出。
