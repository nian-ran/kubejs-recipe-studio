---
navigation:
    title: "制造"
    icon: fabricator
    parent: machines/index.md
    position: 30
item_ids:
    - fabricator
    - auto_fabricator
    - empty_fabrication_blueprint
    - fabrication_blueprint
---

# 科技制造

有些升级和装备过于复杂，无法在通用加工机器或工作台上制作。为此，你需要制造机制造机。制造配方在 LTXI 的所有配方类型中独一无二，请参阅下方的配方规格。

## 配方规格
- 输入：1-16 个物品
- 输出：1 个物品
- 能量消耗：因配方而异，**用来代替加工时间**

由于没有加工时间，制造机的速度只取决于配方能量消耗和机器的**能量消耗**属性，关系非常简单。对这台机器来说，你可以把它理解为一个“越大越好”的属性。

## 制造机
<GameScene zoom={3} interactive={false}>
<Block id="fabricator" y="-1" x="0" />
<Block id="mesh_block" y="-1" x="-1" />
<Block id="mesh_block" y="0" x="0" />
<Block id="mesh_block" y="0" x="-1" />
<BlockAnnotation x="0" y="-1" z="0" color="#8bd1f0">
物品与能量只能连接到该方块的正面、左侧、背面和底部！
</BlockAnnotation>
</GameScene>

它也被称为手动制造机，是你制作的第一台制造设备。你可以在配方查看网格中浏览可用配方。左键单击一次选中配方；选中后再次左键单击即可制作，或右键单击将配方编码进**空白制造蓝图**。这台制造机没有输入槽，它会直接从你的背包中取用材料，省去手动搬运的麻烦。

## 制造蓝图
<ItemGrid>
<ItemIcon id="empty_fabrication_blueprint" />
<ItemIcon id="fabrication_blueprint" />
</ItemGrid>

已编码的**制造蓝图**保存着一条制造配方，可供自动制造机或 AE2 样板供应器使用。查看工具提示时按住 Shift 可显示配方信息。Shift + 右键可清除已编码的配方。

## 自动制造机
<BlockImage id="auto_fabricator" scale="2" />

制造机的更专用版本。它以配方种类较少为代价，换来了极佳的自动化便利性。与普通制造机不同，它有 16 个材料输入槽，且无法从你的背包中取用物品。

### 单蓝图模式

将已编码的制造蓝图放入蓝图槽即可在此模式下运行。你需要通过自己喜欢的物品运输方式提供正确数量的材料。只要材料和能量充足，它就会持续制作蓝图中的配方。

### AE2 样板供应器集成
AE2 的**样板供应器**原生兼容自动制造机和已编码的制造蓝图。**注意！蓝图槽必须为空，否则样板供应器不会把自动制造机识别为有效的合成机器。**

- 蓝图就是样板。直接将它们放入样板供应器的样板槽，无需使用处理样板。
- 默认支持复合材料/标签/替换。
- 不需要阻挡模式，物品与蓝图的输入会自动管理。
- 每次推送样板时都会重新配置物品输入/输出。它会在样板供应器一侧自动输出，并禁用其余方向。
