---
navigation:
    title: "分子重构机"
    icon: molecular_reconstructor
    parent: machines/index.md
    position: 31
item_ids:
    - molecular_reconstructor
---

# 分子重构机

<GameScene zoom={4} interactive={false}>
<Block id="mesh_block" y="0" />
<Block id="molecular_reconstructor" y="-1" />
<BlockAnnotation x="0" y="-1" z="0" color="#8bd1f0">
物品与能量只能连接到该方块！
</BlockAnnotation>
</GameScene>

我们的 ε 工具系列采用尖端技术，仅靠能量就能永久运行，但你其他的工具和小玩意儿可没这个待遇。

这时候就需要*分子重构机*。这台便利的机器利用能量在原子层面修复物品耐久。将需要修复的物品放入输入槽（左侧），物品修复完成后会自动移动到输出槽。

## 兼容性
带有 `#ltxi:repair_blacklist` 标签的物品无法修复，使用非标准耐久机制的物品同样无法修复。
