---
navigation:
    title: 幽暗菇
    position: 1
    icon: gloom_shroom
    parent: resources/index.md
---

# 幽暗菇

## 简介

<ItemImage id="gloom_shroom" scale="2" />

阴森的深暗之域看起来与你熟悉的所有生命都不相容。然而，如果你深入这些幽暗的洞穴，就会发现一种奇异而美丽的<Color id="blue">幽暗菇</Color>，它们以幽匿方块中的灵魂能量为食。

## 自然生成

幽暗菇稀疏地生成在深暗之域生物群系的幽匿方块顶部。每区块大约只会生成 1 到 2 个。看到它们你就能认出来。它们具有生物发光性，但不会向周围发光。

## 种植

幽暗菇可以用手瞬间破坏，不需要特殊工具或附魔。

### 适宜环境

幽暗菇只能种植在幽匿方块顶部。此外，它们不能暴露在天空光照下，否则会掉落。

### 繁殖

<GameScene zoom={2} interactive={true}>
<ImportStructure src="gloom_shroom_farm.nbt" />
<Block id="gloom_shroom" y="1" />
</GameScene>

这些渴求生命的蘑菇不会自然生长或扩散，骨粉也无效。要繁殖更多，首先收集一个幽匿催发体和一些幽匿方块，然后把初始的幽暗菇种在催发体附近。当幽匿催发体激活、幽匿能量穿过幽暗菇时，有 33% 的概率在它周围 *3x3x3 区域*内扩散出 1 个新幽暗菇。目标位置必须是空气或流动水之类的可替换方块。

## 用途

你可以在[电离心机](../machines/gpm/electrocentrifuge.md)中用少量[翠绿酸](vitriol_berries.md)溶剂处理幽暗菇。这会产出 1 瓶回响血清，并有小概率得到一小瓶蘑菇那阴森的神经抑制剂。

### 回响血清

<ItemImage id="sculk_chemical" scale="2" />

回响血清是幽暗菇数百年来吸收的幽匿方块精华的提纯物。你的机器可以方便地提取、纯化并装瓶。它用于制作与幽匿方块共鸣的科技，以及自相矛盾的[真实虚拟电路](circuits.md)。

### 神经抑制剂

<ItemImage id="neuro_chemical" scale="2" />

幽暗菇的防御机制会唤起深暗之域监守者的削弱之力。我们会称它为毒素，但它并不符合任何已知的毒素分类标准。它可用于制作*花火*的[神经弹种](../weapons/hanabi.md#neuro)。

用*花火*的[酸蚀弹种](../weapons/hanabi.md#acid)击杀监守者，**或**在其受到[腐蚀](../fundamentals/mob_effects.md#corroding)效果影响时击杀，必定掉落 1 瓶神经抑制剂。
