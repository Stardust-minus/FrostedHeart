# 合并修复与性能分支

- 时间 2026-12-29 17:23:37 UTC
- 作者 Claude（Claude Code）

把 13 个修复和性能分支合并到 `integration/fork-0.7.0`，用于整合包 0.7.0-fork.1。

合并时另外处理了四件事：

- ModernFix 的 `perf.worldgen_allocation` 会改写 `SurfaceRules.Context.updateY`，`SurfaceContextMixin` 找不到注入点，生成世界时崩溃。现在找不到时让位，整合包也关掉了这一项。
- 没有催化剂的孵化配方在 JEI 里显示不出；“不消耗”提示的条件写反。
- `CCustomMenuSlot` 的单值槽不再是 `DataSlot`，两个营养用例改用 `ContainerData` 读取。
- 炉子供热用例假设热模拟在游戏时间的 20 倍数上结算，实际从运行时启动算起。改为按真实结算时刻等待。

验证：全部 GameTest 命名空间分组运行，并用同样的分组跑 `master`。仍失败的用例在 `master` 上也失败过，其中栽培橡树用例会让测试服务端崩溃，区块卸载和冻土 veto 的几项时好时坏。整合包配置加 ModernFix、FerriteCore、Radium 生成 1792 个区块，和 `master` 逐方块一致。完整整合包的服务端、无头客户端、联机和两个旧存档都能正常进出。没有在真实显卡上验证。
