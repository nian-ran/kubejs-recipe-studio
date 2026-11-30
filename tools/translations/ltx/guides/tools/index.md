---
navigation:
    title: 工具
    icon: ltx_drill
    position: 30
---

# ε 系列工具

ε（epsilon）系列是我们的标准工具产品线。所有工具都不可损坏，使用<Color id="energy">能量</Color>运行，并且[可升级](../fundamentals/upgrade_system.md)。

## 采掘工具

### 模块化

<ItemGrid>
<ItemIcon id="ltx_drill" />
<ItemIcon id="ltx_shovel" />
<ItemIcon id="ltx_axe" />
<ItemIcon id="ltx_hoe" />
</ItemGrid>

钻头、锹、斧和锄属于*模块化采掘工具*。切换装备模式会在 5 种基础采掘速度间循环：

- **关闭**：禁用方块破坏，创造模式也不例外。
- **缓慢**：3.0
- **正常**：9.0
- **快速**：20.0
- **极速**：75.0

升级系统可以提升采掘等级（上限），并扩展工具有效的方块范围。锹、斧和锄分别对相应材料有效。为了方便采掘，钻头同时对*镐*和*锹*可采掘的材料有效。

> ε 系列锹的默认升级模块会赋予精准采集。

### 非模块化

<ItemGrid>
<ItemIcon id="ltx_shears" />
<ItemIcon id="ltx_wrench" />
</ItemGrid>

扳手和剪刀没有可变速度，也无法通过升级系统改变有效方块。它们仍然支持附魔升级模块。

> ε 系列扳手的默认升级模块会将 `ltxi:wrench_breakable` 方块的掉落物直接收入你的背包！

## 近战武器

<ItemGrid>
<ItemIcon id="ltx_sword" />
<ItemIcon id="ltx_axe" />
</ItemGrid>

剑和斧属于*近战武器*。它们与[招牌系列武器](../weapons/index.md)共享某些升级模块，包括附魔模块（利刃和抢夺）以及目标过滤器。

> [装备伤害修正](../fundamentals/damage_modifiers.md)系统对所有 ε 系列近战武器生效。

## 杂项工具

<ItemGrid>
<ItemIcon id="ltx_fishing_rod" />
<ItemIcon id="ltx_brush" />
<ItemIcon id="ltx_lighter" />
</ItemGrid>

这些工具目前除了基础功能外没有额外能力。不过考虑到它们更低的制造成本，仍然推荐获取。
