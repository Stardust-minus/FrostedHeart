# 联机、队伍数据和剧情的缺陷修复

- 时间 2026-12-29 10:05:00 +00:00
- 作者 Claude

## 修复

- FTB 服务器队伍：管理员执行 `/ftbteams server create` 时，`FTBTeamsEvents.syncDataWhenTeamCreated` 把他的研究和城镇迁给了服务器队伍。现在服务器队伍的创建和删除都不迁移数据。
- 踢出离线成员：`PlayerChangedTeamEvent.getPlayer()` 为空，后续同步在专用服务器上加载客户端类并中断 FTB 的命令，队伍解散不了。现在只为在线玩家发布 `PlayerTeamChangedEvent`。
- 单机和局域网房主的研究线索：客户端收到研究目录后重装了与服务端共用的静态目录，进行中研究的击杀、进度监听被清空，要换一次研究才恢复。`FHResearch.acceptSyncedCatalog` 在有本地服务端时只校验，不重装。
- 菜单数值：原版菜单数据包每个值 16 位，专用服务器上超过 32767 的数会显示成负数或错误值，单机不编码所以正常。`CCustomMenuSlot` 的数值槽统一拆成高低两个数据槽。
- 死亡重生后的剧情：能力浅拷贝后，Act、上下文和 `ObjectiveManager` 仍指向旧的 `ScenarioConductor`，它的节点预算不再补充，累计约 1000 个节点后剧情停住。`adoptStories` 把归属改到新实例。`PlayerTriggers` 的会话在弱引用表里仍以旧实体为键，重生后改用新实体，避免旧实体被回收时丢失等待项。
- 读档：`CodecUtil.mapCodec` 逐条读取，跳过坏条目并记录日志。以前一条失败或两种物品同时被移除，会让整张表读不出来。`TownOutputBuffer` 跳过已移除的物品，采矿和狩猎建筑不再被永久堵住。
- 交易：负数订单会被当成付款，`TradeContainer.setOrder` 忽略非正数。
- 请求热网数据和开始观察前先检查区块已加载、位置够得着，不再按客户端给的坐标加载区块。

## 验证

新增用例先在未修复的代码上运行，确认失败，再修复。命名空间 `frostedheart_team_change`、`frostedheart_player_packets`、`frostedheart_output_buffer`、`frostedheart_scenario`、`frostedresearch`。连同城镇、存档、工坊等 15 个命名空间共 127 项通过。`ThermalDormantCoolingGameTests` 有两项失败，未改动的 `master` 上同样失败。

无头客户端加完整整合包，修复前后各测一次。修复前用 0.7.0 组合包里的 CI 构建：

- 单机重进存档后击杀野羊，进行中的 `animal_cage` 研究线索，修复前不完成，修复后完成。
- 专用服务器上管理员建立服务器队伍后，自己的灵感值，修复前从 500 变成 1（新建的空记录），修复后仍是 500。
- 专用服务器上仓库发信器阈值 40000 的界面，修复前显示 1，修复后显示 40000。

剧情重生、踢出离线成员、交易和读档只由 GameTest 覆盖。

研究目录、菜单数值、剧情重生、队伍变更和读档行为的说明已同步到 `docs/`。

## 未处理

- 整份队伍记录读取失败后会新建一份空记录，两份记录指向同一队伍，下次启动以文件名排序靠后的为准。目前没有找到会触发读取失败的实际数据。
- 交易的“近期让利”好感从不增加，`commitTrade` 用扣完物品后重算的 `poffer` 计算让利。修复会改变好感数值，留给维护者决定。
