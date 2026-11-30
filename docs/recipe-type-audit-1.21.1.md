# Minecraft 1.21.1 配方类型核对

核对范围：本编辑器已支持的模组。依据本地模组 JAR 中的配方序列化器、配方类型注册表及数据包实例；不以 JEI 展示分类数量代替可注册配方类型数量。生成方式保持 `event.custom(...)`，不增加 KubeJS 联动附属依赖。Lychee 保留用户指定的原写法。

| 模组及核对版本 | 本轮补充入口 | 说明 |
| --- | ---: | --- |
| Create 6.0.10 | 1 | 本次补上通用工作盆配方 `basin`；前次已补齐另外 6 种 |
| Mekanism 10.7.19.85 | 14 | 补齐 13 种机器/转换序列化器；回旋式转换拆成气化、冷凝两个编辑入口 |
| Modern Industrialization 2.5.12 | 1 | 锻锤；原有 24 种机器配方保留 |
| Immersive Engineering 12.4.2-194 | 3 | 工程师锤粉碎、热电源属性、风车生物群系倍率 |
| Eidolon Repraised 0.5.0.8 | 4 | 祷言转化、已有火盆仪式、祷言定义、命令祷言 |
| Applied Energistics 2 19.2.18 | 4 | 石英切割、合成单元升级、存储元件升级、存储元件拆解 |
| Create Diesel Generators 1.3.15 | 0 | 前次已覆盖 7 种原生配方 |
| PneumaticCraft 8.2.24 | 0 | 11 种可配置配方/属性已覆盖；联合钻孔激光为游戏组合生成类别，无独立配方序列化器 |
| LTX Industries 0.30.1 | 10 | 1.21.1 的全部 10 种 LimaCore 配方序列化器：研磨、材料熔合、电离心、混合、充能、化学反应、装配、制造、地质合成、花园模拟 |
| AE2 Crystal Science 1.2.1 | 5 | 电路蚀刻器、晶能聚合器、晶能粉碎机，以及谐振样板升级、谐振绑定器清除两个特殊合成 |
| Botania Revived 2.0.4 | 13 | 魔力灌注、精灵交易、白雏菊/状态复制、植物酿造、花瓣炼制、符文祭坛（含头颅）、泰拉凝聚板、凝矿兰、炎矿兰、异构花、精灵交易辞典 |
| Lychee 6.7.2 | 0 | 不改动。核对发现 `entity_ticking` 尚无编辑入口，详见下文 |

此前一轮增加 32 个编辑入口；本轮另补 Create 通用工作盆入口、LTX Industries 的全部 10 种 1.21.1 配方序列化器、AE2 Crystal Science 的全部 5 种序列化器，以及 Botania Revived 的 13 种机器/花朵配方。对照安装的 1.21.1 模组注册表及编辑器入口后，没有发现其他可按普通固定输入/输出表单编辑的机器配方类型缺口。未覆盖的特殊序列化器逐项列在下文；它们需要专用数据/控件或不接受常规配方事件注册。实现按模组运行时检测，不绑定 ATM10 或某个整合包。新增类型保留默认省略外部配方 ID 的行为；祷言自身 ID 等原生格式必填字段仍在表单中填写。

## 特殊序列化器及未增加入口的条目

以下并非本轮已完成的新编辑器。需要依照其特殊规则单独设计，不能当作普通固定输入/输出机器配方添加占位入口：

- Create：本地 `AllRecipeTypes` 有 19 个注册类型，其中 16 个常规配方类型现可编辑；`toolbox_dyeing`、`item_copying` 是染色/物品数据复制规则，不适合通用输入/输出表单。`conversion` 通过特殊转换流程生成，不是常规服务器配方入口；KubeJS Create 文档说明它需在事件外通过反射注册。自动酿造及风扇熔炼等运行时展示类别也不能直接当作同名 JSON 配方注册。
- Mekanism：`mek_data`、`clear_configuration`、`bin_insert`、`bin_extract` 负责原版合成包装、配置清除和容器数据转移；Mekanism Tools 的工具特殊合成不属于本轮的机器配方范围。
- AE2：`facade`、`add_item_upgrade`、`remove_item_upgrade` 涉及外观或升级件数据，不是普通机器配方。
- 幻梦：`dye` 是装备染色规则。
- 沉浸工程：仍未为 `turn_and_copy`、`shaped_fluid`、`shapeless_fluid`、`no_container_item` 等合成包装规则提供专用表单；`revolver_assembly`、`revolver_cycle`、`rgb`、`shader_bag`、`earmuffs`、`powerpack`、`ie_item_repair` 和 `crafting_special_*` 处理特定物品/组件行为。`generated_list` 用于模组运行时生成的配方列表。
- 气动工艺：`pressure_chamber_enchanting`、`pressure_chamber_disenchanting`、`drone_color_crafting`、`drone_upgrade_crafting`、`gun_ammo_potion_crafting`、`crafting_shaped_pressurizable`、`compressor_upgrade_crafting` 涉及附魔、压力或组件继承，未增加普通槽位占位入口。
- Lychee：除 UI 分类元数据、空白等内部类型，发现 `entity_ticking` 尚未提供入口。按“Lychee 不用更改”的要求，本轮仅记录，不修改其生成代码和联动依赖。
- LTX Industries：`ltxi:fabricating` 使用独立编解码器（`ingredients`、单个 `result`、`energy_required`、`group`），已作为单独入口实现，不与其余 9 种的 `item_results` / `fluid_results` 形式混用。其余 9 种共用 LimaCore 的 `LimaRecipeSerializerBuilder` 结构与各自的列表上下限；`craft_time` 省略时使用该类型的默认值（200 刻，装配 400、地质合成 60、花园模拟 600），`mode` 为 `ltxi:recipe_mode` 注册表引用，表单填写模式 ID 并自动补 `ltxi:` 前缀。LimaCore 结果支持 `{min,max}` 数量区间与 `priority`，本编辑器生成固定数量，首个物品结果与首个流体结果为主产物、其余写为 `priority: secondary`；带数量区间、流体标签输入或显式 primary 优先级的配方保留在完整脚本块中，不做有损转换。输入 `consume_chance` 可用 Shift + 滚轮在 0%–100% 间设置，催化输入可标记为不消耗。LTX 26.1 分支新增的 `air_scrubbing`、`arc_smelting`、`pressing`、`sieving` 不属于 1.21.1 序列化器，本轮不提供入口。
- AE2 Crystal Science：3 个机器序列化器共用 NeoForge 扁平 `SizedIngredient` 结构（`input_a`/`input_b`/`input_c` 或单个 `input`、`count`、`result`、可选 `energy_cost`）；电路蚀刻器默认 3200 AE，晶能聚合器与晶能粉碎机默认 200 AE，编辑器总是写出 `energy_cost`（留空则写默认值）。`resonating_pattern_upgrade`、`resonating_linker_clear` 使用原版 `SimpleCraftingRecipeSerializer`，JSON 只有 `type` 与 `category`；原版编解码器对未知 `category` 会静默回退到 `misc`，因此编辑器改为显式校验 `building`/`redstone`/`equipment`/`misc`。AE2 本体的 `inscriber`、`transform`、`entropy` 等配方仍由既有 AE2 入口覆盖；AE2 Crystal Science 数据包中出现的这些类型不是新的序列化器。AE2WTLib 的 `combine`/`upgrade` 属于另一个模组，不在本轮范围内。
- Botania Revived：已覆盖 13 种可表单化的机器/花朵配方；`botania:runic_altar_head` 与 `runic_altar` 共用同一套字段，`botania:elven_trade_lexicon` 为无字段特殊合成。未覆盖的 23 种合成特殊配方（`mana_upgrade`、`mana_upgrade_shapeless`、`armor_upgrade`、`gog_alternation`、`twig_wand`、`laputa_shard_upgrade`、`water_bottle_matching_shaped`、`ancient_will_attach`、`lens_dye`、`composite_lens`、`split_lens`、`mana_gun_*`、`cosmetic_*`、`phantom_ink_apply`、`spell_cloth_apply`、`black_hole_talisman_extract`、`keep_ivy`、`merge_vial`、`aesir_ring_combine`、`terra_pick_tipping`）依赖物品组件/NBT 继承或特殊容器逻辑，继续以完整 JSON 编辑；`botania:module_enabled` 是数据包条件而非配方。`StateIngredient` 编辑器只生成并还原 `block`/`tag` 两种；`state`/`blocks`/`compound`/`tag_excluding` 及带 `properties` 的白雏菊输出保留完整 JSON。植物酿造的 `brew` 是模组运行时注册表 ID，编解码器解析需要已加载的 Brew 注册表；编辑器只校验 ID 形态并原样写入。

## 验证

- 为新增表单生成原生 JSON，并与暂存还原后重新编码的内容完整比较，避免丢失条件、数量和参数。
- 使用已安装版本的原生解析器检查新配方；测试中的化学品及工程师锤注册值仅存在于独立测试 JVM，不写入玩家实例。
- 对所有编辑类型检查输入/输出点击矩形、禁用旧配方控件和多个窗口宽度，防止新增入口重新引入遮挡。
- 未能无损还原的标签、复合谓词或高级条件保留在原脚本代码块中，不转换为错误的具体物品。
- LTX Industries：用 0.30.1 的 10 个原生序列化器（LimaCore 1.18.0）解析编辑器生成的 JSON，校验物品/流体输入输出数量、默认与自定义 `craft_time`、`energy_required`、`mode`、`chance`、`consume_chance` 与 `priority`；暂存还原后再次编码得到完全相同的 JSON。点击矩形在 410–800 宽度下互不重叠，并保持在参数行之上。回归测试位于 `tools/tests/LtxCompatibilityRegression.java`。
- AE2 Crystal Science：用 1.2.1 的 5 个原生序列化器解析生成的 JSON，校验 `input_a`/`input_b`/`input_c` 或 `input` 的数量、`result` 数量、`energy_cost` 与特殊合成的 `category`；暂存还原后再次编码得到相同 JSON，并确认缺少 `input` 的粉碎配方会被原生编解码器拒绝。回归测试位于 `tools/tests/Ae2csCompatibilityRegression.java`。
- Botania Revived：用 2.0.4 的原生序列化器解析生成的 JSON（植物酿造因需要运行时 Brew 注册表而只做结构与往返校验），覆盖魔力、权重、群系加成、转化时间、催化剂、方块状态输出与无序材料列表；暂存还原后再次编码得到相同 JSON。回归测试位于 `tools/tests/BotaniaCompatibilityRegression.java`。
