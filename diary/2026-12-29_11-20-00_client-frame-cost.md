# 客户端帧耗时与内存分配

- 时间：`2026-12-29 11:20:00 +00:00`
- 作者：`Claude`

## 改动

- **HUD。** `FrostedHud.renderSetup` 由每个覆盖层事件执行一次改为每帧一次，与自绘 HUD 无关的覆盖层直接返回。`PrimaryLayer.render` 在第一次 `StencilHelper.pushStencil()` 时才重置并清空模板缓冲，没有裁剪内容的层树不产生 GL 调用；清空时临时关闭裁剪矩形。`KeyHintOverlay` 每个客户端 tick 收集一次。
- **护目镜。** `HeatNetworkOverlayInformation` 对同一目标每 5 tick 请求一次热网数据，原来是每帧一次，每次回包都带整张网络的端点。默认图标共用一个物品堆。
- **天气声音。** `AcousticProbe.isProbeDue`：静止时每 4 tick 探测一次，移动时每 2 tick 一次；附近方块变化、出入流体、瞬移和首次仍立即探测。主音量或天气音量为 0 时不探测、不合成。
- **灯光场和雪场。** `LampLightCascade.fillBox` 整行复制没有光的行。`SnowField.moveTo` 按三个进入的面片标记未读格子，砖块脏标记按砖处理。
- **原版环境粒子。** `ClientLevel.doAnimateTick` 每 tick 对一千多个方块查模糊群系，只为找带环境粒子的群系。`AmbientParticleChunks` 记录哪些已加载区块有这种群系，一个都没有时跳过查询。
- **FTB 小地图。** `MapRegionData.write` 每 60 秒在渲染线程上用 `BufferedImage.setRGB` 填五张 512×512 图。`MapRegionDataMixin_FastImages` 换成 `IntArrayImage`，直接写像素数组。

## 为什么这样做

先用无头客户端（Xvfb、llvmpipe、完整 0.7.0 整合包）取样，再按渲染线程占比动手。天空、雾、雪的绘制代码每帧零分配，也有画质档位，没有改。软件渲染的帧率不代表真实显卡，下面只比较 CPU 侧耗时、分配量和取样占比。

`MixinCTeamManager` 所在的 `mixin.ftb` 包由 `FrostedHeartMixinPlugin.classPresent` 判断是否启用，这个判断会提前加载目标类，所以小地图的 mixin 放在 `mixin.client.ftbchunks`。

## 验证

- 新旧代码执行同一组随机操作后，灯光级联、雪场和灯光场的全部状态哈希一致。独立进程计时：雪场每移动一格，沿 x 从约 305 µs 降到 185 µs，沿 y、z 从约 240 µs 降到 16～25 µs。
- 五张地图图像的 PNG 字节与 `BufferedImage` 写出的一致；每个区域的分配从 36.7 MB 降到 5.2 MB。
- GameTest `frostedheart_weather,frostedheart_weather_sound,frostedheart_calculated_sky` 共 377 项通过，新增 `filledBoxesMatchCellsWrittenOneByOne`、`movesMarkWhatEnteredUnread`、`probesFollowTheListenersMovement`。
- 完整整合包客户端里检查了 HUD、按键提示、护目镜读数和图标、提示弹窗、任务日志、带滚动裁剪的提示编辑器，并用 `/fillbiome` 切换诡异森林，确认环境粒子出现和消失。没有听过声音，也没有在真实显卡上测帧率。
- 前后数据、方法和低配配置见交付报告。

## 文档

更新 `docs/chorda-cui.md`、`docs/climate/goggles-overlay.md`、`docs/climate/weather-sound.md`。

## 剩余

- 晴天时灯光场和雪场仍跟着玩家更新，为下一场雪做准备。按预报提前若干小时再开始可以省下这部分，需要先确认起雾时不会露出未就绪的画面。
- `FrostedHeartMixinPlugin.classPresent` 使 `MixinCTeamManager` 在生产环境没有生效，未在本次修改。
