---
navigation:
    title: Ionos
    icon: arc_turret
    parent: turrets/index.md
    position: 0
item_ids:
  - arc_turret
---

# *Ionos* A/DS 炮塔

<GameScene zoom={4} interactive={false}>
<Block id="mesh_block" y="0" />
<Block id="arc_turret" y="-1" />
<BlockAnnotation x="0" y="-1" z="0" color="#8bd1f0">
物品与能量只能连接到该方块！
</BlockAnnotation>
</GameScene>

## 属性
- 水平搜索半径：30.0
- 垂直搜索半径：20.0
- 目标搜索间隔：1.5 秒
- 基础伤害：2.0 / 刻

## 默认目标

任何具有**中立敌对**或更高敌对度的实体。

## 简介

*Ionos* 在一次**搜索**操作中最多选择 16 个目标。它会选择最近的目标作为主目标，然后持续攻击，直到目标死亡或离开范围。之后它会从队列中选择下一个有效目标，否则返回**搜索**模式。
