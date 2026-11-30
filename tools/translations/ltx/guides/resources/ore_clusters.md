---
navigation:
    title: 矿石簇
    position: 0
    icon: raw_titanium_cluster
    parent: resources/index.md
---

# 矿石簇

## 简介

有时矿物沉积程度足够高，会在坚固表面形成大块粗矿。形成条件比普通矿石严格得多，矿物块出现的位置甚至可能完全不符合常理。

## 自然生成

<GameScene zoom={2} interactive={true}>
<Block id="minecraft:basalt" x="0" />
<Block id="minecraft:purpur_block" x="1" />
<Block id="raw_titanium_cluster" x="0" y="1" />
<Block id="raw_niobium_cluster" x="1" y="1" />

</GameScene>

不太方便的是，钛和铌的粗矿簇会生成在比[普通矿脉](ores.md)危险得多的地方。

### 钛

- 位置：下界玄武岩三角洲
- 高度范围：任意
- 限制：仅生成在坚固方块的*顶面*

### 铌

- 位置：末地城
- 高度范围：Y=50-150
- 限制：任意坚固方块表面

## 开采

矿石簇的开采要求与普通矿石相同。矿石簇会掉落 3-5 个粗矿物品，且**不受**时运影响。使用<Color id="light_purple">精准采集</Color>开采时，矿石簇会掉落自身。矿石簇物品可以在[研磨机](../machines/gpm/grinder.md)中处理，必定产出 5 个粗矿物品。
