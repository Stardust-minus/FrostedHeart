# 雪鞋和冰鞋的跨步高度

- 时间 2026-12-29 09:35:04 UTC
- 作者 Claude（Claude Code）

`MovementModificationHandler` 脱鞋或离开雪面、冰面后把跨步高度设成 0.5，不是原版的值。改为按端恢复：服务端玩家 1.0（`ServerPlayer` 构造时设置），客户端 0.6。

同一处理在每个 tick 的 START 和 END 各跑一次，每次对四个方块状态遍历全部标签。现在只在 END 执行，用 `BlockState.is` 判断。

验证：新增 `frostedheart_movement_modifiers`，雪鞋和冰鞋各一例，2 项通过，覆盖服务端玩家。客户端的 0.6 未在客户端中查看。没有测量耗时变化。文档无需修订。
