---
navigation:
    title: Noctis
    icon: railgun_turret
    parent: turrets/index.md
    position: 2
item_ids:
  - railgun_turret
---

# *Noctis* A/DS 炮塔

<GameScene zoom={4} interactive={false}>
<Block id="mesh_block" y="0" />
<Block id="railgun_turret" y="-1" />
<BlockAnnotation x="0" y="-1" z="0" color="#8bd1f0">
物品与能量只能连接到该方块！
</BlockAnnotation>
</GameScene>

## 属性
- 水平搜索半径：25.0
- 垂直搜索半径：25.0
- 目标搜索间隔：4 秒
- 仅限单一目标
- 磁轨弹伤害：200.0

## 默认目标

带有 `#ltxi:targets/high_threat` 标签的实体，例如远古守卫者、末影龙、凋灵、监守者
