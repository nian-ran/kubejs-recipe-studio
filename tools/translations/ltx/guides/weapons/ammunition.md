---
navigation:
    title: "弹药基础"
    parent: weapons/index.md
    position: 0
---

# 弹药机制

所有招牌系列武器都依靠内置弹匣供弹系统运作。武器有 **3** 种装填来源：物品、<Color id="energy">能量</Color>和<Color id="light_purple">无限</Color>。装填来源可以通过[升级模块](../fundamentals/upgrade_system.md)更改。

> 警告：装填时弹匣中剩余的弹药会**丢失**。避免不必要的装填，尤其是爆破或重型武器！

## 装填来源：物品

<ItemGrid>
<ItemIcon id="lightweight_weapon_energy" />
<ItemIcon id="specialist_weapon_energy" />
<ItemIcon id="explosives_weapon_energy" />
<ItemIcon id="heavy_weapon_energy" />
</ItemGrid>

默认情况下，武器使用特定物品补充弹药。武器能量物品有 25% 的概率从<Color id="red">中立敌对</Color>或更高敌对度的生物身上掉落。**抢夺**每级增加 2.5% 的掉落概率。

### 武器能量分配

| 类型       | 概率   |
|------------|--------|
| **轻型**   | 79.2%  |
| **特种**   | 14.9%  |
| **爆破**   | 4.9%   |
| **重型**   | 1.0%   |

[弹药回收](../enchantments/ammo_scavenger.md)附魔会影响掉落概率分布，以及可掉落的物品数量。更详细的分解请查看该页面。

## 装填来源：能量

武器会消耗<Color id="energy">通用能量</Color>来**为弹匣充能**，而不会直接为武器供能。装填消耗量由装备的**能量消耗**属性决定。

## 装填来源：无限

使用此装填来源时，武器会获得无限弹匣。装备后，即使弹匣显示为空，武器也*始终*可以开火。
