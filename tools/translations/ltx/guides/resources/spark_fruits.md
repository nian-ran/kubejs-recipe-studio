---
navigation:
    title: 电火花果
    position: 1
    icon: spark_fruit
    parent: resources/index.md
---

# 电火花果

## 简介

<ItemImage id="spark_fruit" scale="2" />

热带丛林就像是行星的避雷针，是<Color id="electric">原始电能</Color>现象的热点地区。你会在树冠层发现一种奇特的生物——活泼的黄绿色**电火花果**。

## 自然生成

电火花果生成在丛林树叶的底面。成熟的电火花果会发出亮度为 7 的光。试试在夜晚探索丛林，这可能会让你的采集更轻松。

<GameScene zoom={2} interactive={true}>
<ImportStructure src="spark_fruit_tree.nbt" />
</GameScene>

## 种植

电火花果可以用手或任意工具破坏。它们只能种植在丛林树叶的底面。种下的果实会经历 2 个生长阶段后成熟。

- 成熟的果实会掉落 3 个电火花果，可通过<Color id="light_purple">时运</Color>增加数量。
- 未成熟的果实会掉落自身。

## 用途

### 电解液混合物

<ItemImage id="electric_chemical" scale="2" />

使用[研磨机](../machines/gpm/grinder.md)提取电火花果的电容性与导电性果肉。这种材料对于制造高级电子元件和升级至关重要。
