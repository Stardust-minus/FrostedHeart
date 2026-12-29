# 风力涡轮耐久

状态：当前实现。最后核验：2026-12-29。范围：VAWT 寿命、物品显示、空旷检测与区块重载。
代码锚点：`VAWTItem.getWear/setWear`、`VAWTType.getDurability`、`VAWTBlockEntity.damage`。

寿命以 long 毫秒计量，基础分钟数乘以 60000 和配置 `VAWT.vawtDurability`（默认 1.0，主界面未加载服务端配置时物品提示按默认值计算）。布料、金属、合金基础寿命分别为 120、240、480 分钟；DSP 为 Integer.MAX_VALUE 分钟。保留天气损耗倍率及环境检测优化。

物品使用独立 NBT `VAWTWear` 保存累计损耗，自定义耐久条显示剩余比例，不参与原版耐久系统。旧物品的 `Damage` 仍可读取，下次掉落时写入新格式。方块实体 `damage` 改为 long，兼容旧整数。放置、掉落与克隆只传递损耗及损坏状态，不携带机械动力网络数据。

恢复物品损耗时立即更新实体损坏标志；每次慢速 tick 先更新倍率并扣除寿命，最后发布最终转速。`getGeneratedSpeed` 直接检查剩余寿命，避免损坏状态尚未刷新时接入网络。

每台涡轮按配置 `VAWT.vawtEmptyAreaRange` 各自缓存检测位置，配置改变后每台都在下一次环境检测时按新范围重建。

区块重载后沿用存档中的检测结论和转速，直到第一次慢速 tick 重新检测。机械动力在加载后的第一个 tick 就校验动力源，若此时转速为零，整条传动网络会停转后重启。损耗变化会标记区块需要保存。

用 `-PgameTestNamespaces=frostedheart_vawt,frostedheart_machine_state` 可检查耗尽停转、范围更新和重载。
