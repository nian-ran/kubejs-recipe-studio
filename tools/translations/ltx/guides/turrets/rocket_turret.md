---
navigation:
    title: Atmos
    icon: rocket_turret
    parent: turrets/index.md
    position: 1
item_ids:
  - rocket_turret
---

# *Atmos* A/DS 炮塔

<GameScene zoom={4} interactive={false}>
<Block id="mesh_block" y="0" />
<Block id="rocket_turret" y="-1" />
<BlockAnnotation x="0" y="-1" z="0" color="#8bd1f0">
物品与能量只能连接到该方块！
</BlockAnnotation>
</GameScene>

## 属性
- 水平搜索半径：50.0
- 垂直搜索半径：75.0
- 目标搜索间隔：5 秒
- 每轮齐射最多目标数：4
- 火箭伤害：40.0

## 默认目标

带有 `#ltxi:targets/flying` 标签的实体，例如幻翼、恶魂、烈焰人、旋风人、末影龙、恼鬼、凋灵
