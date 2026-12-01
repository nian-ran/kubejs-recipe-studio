# KubeJS Recipe Studio

[English](README.md) | [中文](README_zh.md)

面向 NeoForge 1.21.1 的客户端辅助模组，用来可视化编辑 KubeJS 配方，并生成原生的 `event.custom({...})` 脚本。它能复制与 `/kubejs hand` 同类的物品和流体信息。

## 运行环境

- Minecraft 1.21.1（NeoForge）
- JEI
- LDLib2 2.2.48 或更新版本（客户端，用于绘制工作台界面）
- KubeJS（用于生成并应用脚本）

## 功能

- 为多种科技与魔法模组提供可视化配方编辑器
- 生成原生 `event.custom` 配方，不调用各模组附加 API
- 暂存配方，写入 `kubejs/server_scripts`，并支持在单人世界重载
- 应用能源风格的配方树，便于查看依赖和检查当前生效配方
- 恢复草稿时保留物品组件、概率和机器参数

## 支持的模组

已为下列模组提供原生 `event.custom` 编辑器（共 158 种类型）：

- Create 与 Create: Diesel Generators
- Mekanism
- Applied Energistics 2 与 AE2 Crystal Science
- Eidolon Repraised
- Immersive Engineering
- PneumaticCraft
- Modern Industrialization
- LTX Industries
- Botania Revived
- 可选：mi add / MMCR（71 种机器）

Lychee 配方仍需要 LycheeJS。覆盖范围和排除项见 [docs/recipe-type-audit-1.21.1.md](docs/recipe-type-audit-1.21.1.md)。

已保存的旧脚本不会自动改写。如需改用原生格式，请恢复草稿后重新生成。

## 使用方法

1. 打开物品栏、容器、JEI 材料列表或 JEI 配方界面。
2. 按下 **打开配方编辑器** 快捷键（默认 **K**，可在按键设置中修改）。
3. 选择配方类型，再在 JEI 中点击材料，填入输入和输出槽。
4. 点击 **生成并暂存**，或按 **Ctrl+Enter**，将配方加入暂存区。
5. 使用 **插入到脚本…**，把暂存代码写入 `kubejs/server_scripts` 下的脚本文件。
6. 单人模式可点击 **重载脚本与配方** 执行 `/reload`。联机时需要把脚本放到服务器上，并由管理员重载。

常用操作：

- 滚动滚轮可调整物品数量；指向流体时调整毫桶（Shift 为 100，Ctrl 为 1000）。
- 在支持概率的配方上，Shift+滚轮可设置消耗或产出概率。
- **配方树** 会打开应用能源风格的材料关系图。精确的“新增或已修改”筛选只在单人模式可用，目前不会同步到远程服务器。

暂存内容、收藏、界面缩放和插入位置会保存在配置文件夹中。

## 构建

使用 JDK 21，然后运行：

```bash
./gradlew build
```

生成的 jar 位于 `build/libs/`。替换已安装的 jar 前，请先关闭游戏。

## 许可证

GNU Affero General Public License v3.0，详见 [LICENSE](LICENSE)。
