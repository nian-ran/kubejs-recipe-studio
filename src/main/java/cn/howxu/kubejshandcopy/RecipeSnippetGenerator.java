package cn.howxu.kubejshandcopy;

import net.minecraft.network.chat.Component;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;

public final class RecipeSnippetGenerator {
    private static final int MAX_BASIN_ITEM_INPUTS = 9;
    private static final int MAX_BASIN_FLUID_INPUTS = 2;

    public enum Type {
        SHAPED("shaped"),
        SHAPELESS("shapeless"),
        SMELTING("smelting"),
        BLASTING("blasting"),
        SMOKING("smoking"),
        STONECUTTING("stonecutting"),
        SMITHING("smithing"),
        APPLIED_CHARGER("applied_charger"),
        APPLIED_INSCRIBER_PRESS("applied_inscriber_press"),
        APPLIED_INSCRIBER_INSCRIBE("applied_inscriber_inscribe"),
        APPLIED_TRANSFORM_FLUID("applied_transform_fluid"),
        APPLIED_TRANSFORM_EXPLOSION("applied_transform_explosion"),
        APPLIED_ENTROPY_HEAT("applied_entropy_heat"),
        APPLIED_ENTROPY_COOL("applied_entropy_cool"),
        APPLIED_MATTER_CANNON("applied_matter_cannon"),
        CREATE_PRESSING("create_pressing"),
        CREATE_COMPACTING("create_compacting"),
        CREATE_MECHANICAL("create_mechanical"),
        CREATE_SEQUENCED_ASSEMBLY("create_sequenced_assembly"),
        CREATE_MIXING("create_mixing"),
        CREATE_CRUSHING("create_crushing"),
        CREATE_CUTTING("create_cutting"),
        CREATE_MILLING("create_milling"),
        CREATE_SPLASHING("create_splashing"),
        CREATE_BASIN("create_basin"),
        DIESEL_BASIN_FERMENTING("diesel_basin_fermenting"),
        DIESEL_BULK_FERMENTING("diesel_bulk_fermenting"),
        DIESEL_DISTILLATION("diesel_distillation"),
        DIESEL_CASTING("diesel_casting"),
        DIESEL_COMPRESSION_MOLDING("diesel_compression_molding"),
        DIESEL_HAMMERING("diesel_hammering"),
        DIESEL_WIRE_CUTTING("diesel_wire_cutting"),
        MEK_CRUSHING("mek_crushing"),
        MEK_ENRICHING("mek_enriching"),
        MEK_SMELTING("mek_smelting"),
        MEK_COMBINING("mek_combining"),
        MEK_COMPRESSING("mek_compressing"),
        MEK_PURIFYING("mek_purifying"),
        MEK_INJECTING("mek_injecting"),
        MEK_METALLURGIC_INFUSING("mek_metallurgic_infusing"),
        MEK_SAWING("mek_sawing"),
        MEK_CHEMICAL_INFUSING("mek_chemical_infusing"),
        MEK_CRYSTALLIZING("mek_crystallizing"),
        MEK_DISSOLUTION("mek_dissolution"),
        MEK_ENERGY_CONVERSION("mek_energy_conversion"),
        MI_ASSEMBLER("mi_assembler"),
        MI_CENTRIFUGE("mi_centrifuge"),
        MI_CHEMICAL_REACTOR("mi_chemical_reactor"),
        MI_COMPRESSOR("mi_compressor"),
        MI_CUTTING_MACHINE("mi_cutting_machine"),
        MI_DISTILLERY("mi_distillery"),
        MI_ELECTROLYZER("mi_electrolyzer"),
        MI_FURNACE("mi_furnace"),
        MI_MACERATOR("mi_macerator"),
        MI_MIXER("mi_mixer"),
        MI_PACKER("mi_packer"),
        MI_POLARIZER("mi_polarizer"),
        MI_UNPACKER("mi_unpacker"),
        MI_WIREMILL("mi_wiremill"),
        MI_BLAST_FURNACE("mi_blast_furnace"),
        MI_COKE_OVEN("mi_coke_oven"),
        MI_DISTILLATION_TOWER("mi_distillation_tower"),
        MI_FUSION_REACTOR("mi_fusion_reactor"),
        MI_HEAT_EXCHANGER("mi_heat_exchanger"),
        MI_IMPLOSION_COMPRESSOR("mi_implosion_compressor"),
        MI_OIL_DRILLING_RIG("mi_oil_drilling_rig"),
        MI_PRESSURIZER("mi_pressurizer"),
        MI_QUARRY("mi_quarry"),
        MI_VACUUM_FREEZER("mi_vacuum_freezer"),
        EXTENDED_ALLOY_SMELTER("extended_alloy_smelter"),
        EXTENDED_BENDING_MACHINE("extended_bending_machine"),
        EXTENDED_CANNING_MACHINE("extended_canning_machine"),
        EXTENDED_COMPOSTER("extended_composter"),
        EXTENDED_BREWERY("extended_brewery"),
        EXTENDED_RAINBOWABLE_DYE("extended_rainbowable_dye"),
        OVERDRIVE_PYROLYSE_OVEN("overdrive_pyrolyse_oven"),
        MMCR_MI_ADD_COKE_OVEN("mmcr_mi_add_coke_oven"),
        MMCR_MI_ADD_PRIMITIVE_BLAST_FURNACE("mmcr_mi_add_primitive_blast_furnace"),
        MMCR_MI_ADD_ELECTRIC_BLAST_FURNACE("mmcr_mi_add_electric_blast_furnace"),
        MMCR_MI_ADD_LARGE_CHEMICAL_REACTOR("mmcr_mi_add_large_chemical_reactor"),
        MMCR_MI_ADD_IMPLOSION_COMPRESSOR("mmcr_mi_add_implosion_compressor"),
        MMCR_MI_ADD_PYROLYSE_OVEN("mmcr_mi_add_pyrolyse_oven"),
        MMCR_MI_ADD_MULTI_SMELTER("mmcr_mi_add_multi_smelter"),
        MMCR_MI_ADD_CRACKER("mmcr_mi_add_cracker"),
        MMCR_MI_ADD_DISTILLATION_TOWER("mmcr_mi_add_distillation_tower"),
        MMCR_MI_ADD_VACUUM_FREEZER("mmcr_mi_add_vacuum_freezer"),
        MMCR_MI_ADD_ASSEMBLY_LINE("mmcr_mi_add_assembly_line"),
        MMCR_MI_ADD_PRIMITIVE_PUMP("mmcr_mi_add_primitive_pump"),
        MMCR_MI_ADD_STEAM_GRINDER("mmcr_mi_add_steam_grinder"),
        MMCR_MI_ADD_STEAM_OVEN("mmcr_mi_add_steam_oven"),
        MMCR_MI_ADD_CLEANROOM("mmcr_mi_add_cleanroom"),
        MMCR_MI_ADD_ACTIVE_TRANSFORMER("mmcr_mi_add_active_transformer"),
        MMCR_MI_ADD_POWER_SUBSTATION("mmcr_mi_add_power_substation"),
        MMCR_MI_ADD_CHARCOAL_PILE_IGNITER("mmcr_mi_add_charcoal_pile_igniter"),
        MMCR_MI_ADD_CENTRAL_MONITOR("mmcr_mi_add_central_monitor"),
        MMCR_MI_ADD_LARGE_MACERATION_TOWER("mmcr_mi_add_large_maceration_tower"),
        MMCR_MI_ADD_LARGE_CHEMICAL_BATH("mmcr_mi_add_large_chemical_bath"),
        MMCR_MI_ADD_LARGE_CENTRIFUGE("mmcr_mi_add_large_centrifuge"),
        MMCR_MI_ADD_LARGE_MIXER("mmcr_mi_add_large_mixer"),
        MMCR_MI_ADD_LARGE_ELECTROLYZER("mmcr_mi_add_large_electrolyzer"),
        MMCR_MI_ADD_LARGE_ELECTROMAGNET("mmcr_mi_add_large_electromagnet"),
        MMCR_MI_ADD_LARGE_PACKER("mmcr_mi_add_large_packer"),
        MMCR_MI_ADD_LARGE_ASSEMBLER("mmcr_mi_add_large_assembler"),
        MMCR_MI_ADD_LARGE_CIRCUIT_ASSEMBLER("mmcr_mi_add_large_circuit_assembler"),
        MMCR_MI_ADD_LARGE_ARC_SMELTER("mmcr_mi_add_large_arc_smelter"),
        MMCR_MI_ADD_LARGE_ENGRAVING_LASER("mmcr_mi_add_large_engraving_laser"),
        MMCR_MI_ADD_LARGE_SIFTING_FUNNEL("mmcr_mi_add_large_sifting_funnel"),
        MMCR_MI_ADD_ALLOY_BLAST_SMELTER("mmcr_mi_add_alloy_blast_smelter"),
        MMCR_MI_ADD_LARGE_AUTOCLAVE("mmcr_mi_add_large_autoclave"),
        MMCR_MI_ADD_LARGE_MATERIAL_PRESS("mmcr_mi_add_large_material_press"),
        MMCR_MI_ADD_LARGE_BREWER("mmcr_mi_add_large_brewer"),
        MMCR_MI_ADD_LARGE_CUTTER("mmcr_mi_add_large_cutter"),
        MMCR_MI_ADD_LARGE_DISTILLERY("mmcr_mi_add_large_distillery"),
        MMCR_MI_ADD_LARGE_EXTRACTOR("mmcr_mi_add_large_extractor"),
        MMCR_MI_ADD_LARGE_EXTRUDER("mmcr_mi_add_large_extruder"),
        MMCR_MI_ADD_LARGE_SOLIDIFIER("mmcr_mi_add_large_solidifier"),
        MMCR_MI_ADD_LARGE_WIREMILL("mmcr_mi_add_large_wiremill"),
        MMCR_MI_ADD_MEGA_BLAST_FURNACE("mmcr_mi_add_mega_blast_furnace"),
        MMCR_MI_ADD_MEGA_VACUUM_FREEZER("mmcr_mi_add_mega_vacuum_freezer"),
        MMCR_MI_ADD_RESEARCH_STATION("mmcr_mi_add_research_station"),
        MMCR_MI_ADD_DATA_BANK("mmcr_mi_add_data_bank"),
        MMCR_MI_ADD_NETWORK_SWITCH("mmcr_mi_add_network_switch"),
        MMCR_MI_ADD_HIGH_PERFORMANCE_COMPUTATION_ARRAY("mmcr_mi_add_high_performance_computation_array"),
        MMCR_MI_ADD_BRONZE_LARGE_BOILER("mmcr_mi_add_bronze_large_boiler"),
        MMCR_MI_ADD_STEEL_LARGE_BOILER("mmcr_mi_add_steel_large_boiler"),
        MMCR_MI_ADD_TITANIUM_LARGE_BOILER("mmcr_mi_add_titanium_large_boiler"),
        MMCR_MI_ADD_TUNGSTENSTEEL_LARGE_BOILER("mmcr_mi_add_tungstensteel_large_boiler"),
        MMCR_MI_ADD_LUV_FUSION_REACTOR("mmcr_mi_add_luv_fusion_reactor"),
        MMCR_MI_ADD_ZPM_FUSION_REACTOR("mmcr_mi_add_zpm_fusion_reactor"),
        MMCR_MI_ADD_UV_FUSION_REACTOR("mmcr_mi_add_uv_fusion_reactor"),
        MMCR_MI_ADD_MV_FLUID_DRILLING_RIG("mmcr_mi_add_mv_fluid_drilling_rig"),
        MMCR_MI_ADD_HV_FLUID_DRILLING_RIG("mmcr_mi_add_hv_fluid_drilling_rig"),
        MMCR_MI_ADD_EV_FLUID_DRILLING_RIG("mmcr_mi_add_ev_fluid_drilling_rig"),
        MMCR_MI_ADD_EV_LARGE_MINER("mmcr_mi_add_ev_large_miner"),
        MMCR_MI_ADD_IV_LARGE_MINER("mmcr_mi_add_iv_large_miner"),
        MMCR_MI_ADD_LUV_LARGE_MINER("mmcr_mi_add_luv_large_miner"),
        MMCR_MI_ADD_MV_BEDROCK_ORE_MINER("mmcr_mi_add_mv_bedrock_ore_miner"),
        MMCR_MI_ADD_HV_BEDROCK_ORE_MINER("mmcr_mi_add_hv_bedrock_ore_miner"),
        MMCR_MI_ADD_EV_BEDROCK_ORE_MINER("mmcr_mi_add_ev_bedrock_ore_miner"),
        MMCR_MI_ADD_LARGE_COMBUSTION_ENGINE("mmcr_mi_add_large_combustion_engine"),
        MMCR_MI_ADD_EXTREME_COMBUSTION_ENGINE("mmcr_mi_add_extreme_combustion_engine"),
        MMCR_MI_ADD_STEAM_LARGE_TURBINE("mmcr_mi_add_steam_large_turbine"),
        MMCR_MI_ADD_GAS_LARGE_TURBINE("mmcr_mi_add_gas_large_turbine"),
        MMCR_MI_ADD_PLASMA_LARGE_TURBINE("mmcr_mi_add_plasma_large_turbine"),
        MMCR_MI_ADD_WOODEN_MULTIBLOCK_TANK("mmcr_mi_add_wooden_multiblock_tank"),
        MMCR_MI_ADD_BRONZE_MULTIBLOCK_TANK("mmcr_mi_add_bronze_multiblock_tank"),
        MMCR_MI_ADD_STEEL_MULTIBLOCK_TANK("mmcr_mi_add_steel_multiblock_tank"),
        LYCHEE_ANVIL_CRAFTING("lychee_anvil_crafting"),
        LYCHEE_BLOCK_CLICKING("lychee_block_clicking"),
        LYCHEE_BLOCK_CRUSHING("lychee_block_crushing"),
        LYCHEE_BLOCK_EXPLODING("lychee_block_exploding"),
        LYCHEE_BLOCK_INTERACTING("lychee_block_interacting"),
        LYCHEE_DRIPSTONE_DRIPPING("lychee_dripstone_dripping"),
        LYCHEE_ITEM_BURNING("lychee_item_burning"),
        LYCHEE_ITEM_EXPLODING("lychee_item_exploding"),
        LYCHEE_ITEM_INSIDE("lychee_item_inside"),
        LYCHEE_LIGHTNING_CHANNELING("lychee_lightning_channeling"),
        LYCHEE_RANDOM_BLOCK_TICKING("lychee_random_block_ticking"),
        EIDOLON_CRUCIBLE("eidolon_crucible"),
        EIDOLON_ATHAME_FORAGING("eidolon_athame_foraging"),
        EIDOLON_RITUAL_BRAZIER_COMMAND("eidolon_ritual_brazier_command"),
        EIDOLON_RITUAL_BRAZIER_CRAFTING("eidolon_ritual_brazier_crafting"),
        EIDOLON_RITUAL_BRAZIER_LOCATION("eidolon_ritual_brazier_location"),
        EIDOLON_RITUAL_BRAZIER_SUMMONING("eidolon_ritual_brazier_summoning"),
        EIDOLON_WORKTABLE("eidolon_worktable"),
        IE_ALLOY("ie_alloy"),
        IE_ARC_FURNACE("ie_arc_furnace"),
        IE_BLAST_FURNACE_FUEL("ie_blast_furnace_fuel"),
        IE_BLAST_FURNACE("ie_blast_furnace"),
        IE_BLUEPRINT("ie_blueprint"),
        IE_BOTTLING_MACHINE("ie_bottling_machine"),
        IE_CLOCHE("ie_cloche"),
        IE_COKE_OVEN("ie_coke_oven"),
        IE_CRUSHER("ie_crusher"),
        IE_FERMENTER("ie_fermenter"),
        IE_FERTILIZER("ie_fertilizer"),
        IE_GENERATOR_FUEL("ie_generator_fuel"),
        IE_METAL_PRESS("ie_metal_press"),
        IE_MINERAL_MIX("ie_mineral_mix"),
        IE_MIXER("ie_mixer"),
        IE_REFINERY("ie_refinery"),
        IE_SAWMILL("ie_sawmill"),
        IE_SQUEEZER("ie_squeezer"),
        PNEUMATIC_PRESSURE_CHAMBER("pneumatic_pressure_chamber"),
        PNEUMATIC_EXPLOSION_CRAFTING("pneumatic_explosion_crafting"),
        PNEUMATIC_ASSEMBLY_DRILL("pneumatic_assembly_drill"),
        PNEUMATIC_ASSEMBLY_LASER("pneumatic_assembly_laser"),
        PNEUMATIC_FLUID_MIXER("pneumatic_fluid_mixer"),
        PNEUMATIC_REFINERY("pneumatic_refinery"),
        PNEUMATIC_THERMO_PLANT("pneumatic_thermo_plant"),
        PNEUMATIC_HEAT_FRAME_COOLING("pneumatic_heat_frame_cooling"),
        PNEUMATIC_AMADRON("pneumatic_amadron"),
        PNEUMATIC_FUEL_QUALITY("pneumatic_fuel_quality"),
        PNEUMATIC_HEAT_PROPERTIES("pneumatic_heat_properties"),
        CREATE_DEPLOYING("create_deploying"),
        CREATE_FILLING("create_filling"),
        CREATE_EMPTYING("create_emptying"),
        CREATE_HAUNTING("create_haunting"),
        CREATE_SANDPAPER_POLISHING("create_sandpaper_polishing"),
        CREATE_ITEM_APPLICATION("create_item_application"),
        MEK_ACTIVATING("mek_activating"),
        MEK_CENTRIFUGING("mek_centrifuging"),
        MEK_CHEMICAL_CONVERSION("mek_chemical_conversion"),
        MEK_EVAPORATING("mek_evaporating"),
        MEK_NUCLEOSYNTHESIZING("mek_nucleosynthesizing"),
        MEK_OXIDIZING("mek_oxidizing"),
        MEK_PAINTING("mek_painting"),
        MEK_PIGMENT_EXTRACTING("mek_pigment_extracting"),
        MEK_PIGMENT_MIXING("mek_pigment_mixing"),
        MEK_REACTION("mek_reaction"),
        MEK_ROTARY_TO_CHEMICAL("mek_rotary_to_chemical"),
        MEK_ROTARY_TO_FLUID("mek_rotary_to_fluid"),
        MEK_SEPARATING("mek_separating"),
        MEK_WASHING("mek_washing"),
        MI_FORGE_HAMMER("mi_forge_hammer"),
        IE_HAMMER_CRUSHING("ie_hammer_crushing"),
        IE_THERMOELECTRIC_SOURCE("ie_thermoelectric_source"),
        IE_WINDMILL_BIOME("ie_windmill_biome"),
        EIDOLON_CHANT_CONVERSION("eidolon_chant_conversion"),
        EIDOLON_RITUAL_BRAZIER("eidolon_ritual_brazier"),
        EIDOLON_CHANT("eidolon_chant"),
        EIDOLON_COMMAND_CHANT("eidolon_command_chant"),
        APPLIED_QUARTZ_CUTTING("applied_quartz_cutting"),
        APPLIED_CRAFTING_UNIT_TRANSFORM("applied_crafting_unit_transform"),
        APPLIED_STORAGE_CELL_UPGRADE("applied_storage_cell_upgrade"),
        APPLIED_STORAGE_CELL_DISASSEMBLY("applied_storage_cell_disassembly"),
        LTX_GRINDING("ltx_grinding"),
        LTX_MATERIAL_FUSING("ltx_material_fusing"),
        LTX_ELECTRO_CENTRIFUGING("ltx_electro_centrifuging"),
        LTX_MIXING("ltx_mixing"),
        LTX_ENERGIZING("ltx_energizing"),
        LTX_CHEMICAL_REACTING("ltx_chemical_reacting"),
        LTX_ASSEMBLING("ltx_assembling"),
        LTX_FABRICATING("ltx_fabricating"),
        LTX_GEO_SYNTHESIS("ltx_geo_synthesis"),
        LTX_GARDEN_SIMULATING("ltx_garden_simulating"),
        AE2CS_CIRCUIT_ETCHER("ae2cs_circuit_etcher"),
        AE2CS_CRYSTAL_AGGREGATOR("ae2cs_crystal_aggregator"),
        AE2CS_CRYSTAL_PULVERIZER("ae2cs_crystal_pulverizer"),
        AE2CS_RESONATING_PATTERN_UPGRADE("ae2cs_resonating_pattern_upgrade"),
        AE2CS_RESONATING_LINKER_CLEAR("ae2cs_resonating_linker_clear"),
        BOTANIA_MANA_INFUSION("botania_mana_infusion"),
        BOTANIA_ELVEN_TRADE("botania_elven_trade"),
        BOTANIA_PURE_DAISY("botania_pure_daisy"),
        BOTANIA_STATE_COPYING_DAISY("botania_state_copying_daisy"),
        BOTANIA_BREW("botania_brew"),
        BOTANIA_PETAL_APOTHECARY("botania_petal_apothecary"),
        BOTANIA_RUNIC_ALTAR("botania_runic_altar"),
        BOTANIA_RUNIC_ALTAR_HEAD("botania_runic_altar_head"),
        BOTANIA_TERRA_PLATE("botania_terra_plate"),
        BOTANIA_ORECHID("botania_orechid"),
        BOTANIA_ORECHID_IGNEM("botania_orechid_ignem"),
        BOTANIA_MARIMORPHOSIS("botania_marimorphosis"),
        BOTANIA_ELVEN_TRADE_LEXICON("botania_elven_trade_lexicon"),
        EXISTING("existing"),
        REMOVE("remove");

        private final String label;

        Type(String label) {
            this.label = label;
        }

        public String label() {
            if (AdditionalRecipeCompatibility.supports(this)) return AdditionalRecipeCompatibility.label(this);
            if (DieselRecipeCompatibility.supports(this)) return DieselRecipeCompatibility.label(this);
            if (MiAddRecipeCompatibility.supports(this)) return MiAddRecipeCompatibility.label(this);
            String fallback = Component.translatable("screen.kubejs_hand_copy.recipe_type." + label).getString();
            String officialKey = switch (this) {
                case MI_ASSEMBLER -> "rei_categories.modern_industrialization.assembler";
                case MI_CENTRIFUGE -> "rei_categories.modern_industrialization.centrifuge";
                case MI_CHEMICAL_REACTOR -> "rei_categories.modern_industrialization.chemical_reactor";
                case MI_COMPRESSOR -> "rei_categories.modern_industrialization.bronze_compressor";
                case MI_CUTTING_MACHINE -> "rei_categories.modern_industrialization.bronze_cutting_machine";
                case MI_DISTILLERY -> "rei_categories.modern_industrialization.distillery";
                case MI_ELECTROLYZER -> "rei_categories.modern_industrialization.electrolyzer";
                case MI_FURNACE -> "rei_categories.modern_industrialization.bronze_furnace";
                case MI_MACERATOR -> "rei_categories.modern_industrialization.bronze_macerator";
                case MI_MIXER -> "rei_categories.modern_industrialization.bronze_mixer";
                case MI_PACKER -> "rei_categories.modern_industrialization.steel_packer";
                case MI_POLARIZER -> "rei_categories.modern_industrialization.polarizer";
                case MI_UNPACKER -> "rei_categories.modern_industrialization.steel_unpacker";
                case MI_WIREMILL -> "rei_categories.modern_industrialization.steel_wiremill";
                case MI_BLAST_FURNACE -> "rei_categories.modern_industrialization.steam_blast_furnace";
                case MI_COKE_OVEN -> "rei_categories.modern_industrialization.coke_oven";
                case MI_DISTILLATION_TOWER -> "rei_categories.modern_industrialization.distillation_tower";
                case MI_FUSION_REACTOR -> "rei_categories.modern_industrialization.fusion_reactor";
                case MI_HEAT_EXCHANGER -> "rei_categories.modern_industrialization.heat_exchanger";
                case MI_IMPLOSION_COMPRESSOR -> "rei_categories.modern_industrialization.implosion_compressor";
                case MI_OIL_DRILLING_RIG -> "rei_categories.modern_industrialization.oil_drilling_rig";
                case MI_PRESSURIZER -> "rei_categories.modern_industrialization.pressurizer";
                case MI_QUARRY -> "rei_categories.modern_industrialization.steam_quarry";
                case MI_VACUUM_FREEZER -> "rei_categories.modern_industrialization.vacuum_freezer";
                case CREATE_PRESSING -> "create.recipe.pressing";
                case CREATE_COMPACTING -> "create.recipe.packing";
                case CREATE_MECHANICAL -> "create.recipe.mechanical_crafting";
                case CREATE_SEQUENCED_ASSEMBLY -> "create.recipe.sequenced_assembly";
                case CREATE_MIXING -> "create.recipe.mixing";
                case CREATE_CRUSHING -> "create.recipe.crushing";
                case CREATE_CUTTING -> "create.recipe.sawing";
                case CREATE_MILLING -> "create.recipe.milling";
                case CREATE_SPLASHING -> "create.recipe.fan_washing";
                case CREATE_BASIN -> "block.create.basin";
                case MEK_CRUSHING -> "block.mekanism.crusher";
                case MEK_ENRICHING -> "block.mekanism.enrichment_chamber";
                case MEK_SMELTING -> "block.mekanism.energized_smelter";
                case MEK_COMBINING -> "block.mekanism.combiner";
                case MEK_COMPRESSING -> "block.mekanism.osmium_compressor";
                case MEK_PURIFYING -> "block.mekanism.purification_chamber";
                case MEK_INJECTING -> "block.mekanism.chemical_injection_chamber";
                case MEK_METALLURGIC_INFUSING -> "block.mekanism.metallurgic_infuser";
                case MEK_SAWING -> "block.mekanism.precision_sawmill";
                case MEK_CHEMICAL_INFUSING -> "block.mekanism.chemical_infuser";
                case MEK_CRYSTALLIZING -> "block.mekanism.chemical_crystallizer";
                case MEK_DISSOLUTION -> "block.mekanism.chemical_dissolution_chamber";
                case LYCHEE_BLOCK_CLICKING -> "recipeType.lychee.block_clicking";
                case LYCHEE_BLOCK_CRUSHING -> "recipeType.lychee.block_crushing";
                case LYCHEE_BLOCK_EXPLODING -> "recipeType.lychee.block_exploding";
                case LYCHEE_BLOCK_INTERACTING -> "recipeType.lychee.block_interacting";
                case LYCHEE_DRIPSTONE_DRIPPING -> null;
                case LYCHEE_ITEM_BURNING -> "recipeType.lychee.item_burning";
                case LYCHEE_ITEM_EXPLODING -> "recipeType.lychee.item_exploding";
                case LYCHEE_ITEM_INSIDE -> "recipeType.lychee.item_inside";
                case LYCHEE_LIGHTNING_CHANNELING -> "recipeType.lychee.lightning_channeling";
                case LYCHEE_RANDOM_BLOCK_TICKING -> null;
                case LYCHEE_ANVIL_CRAFTING -> null;
                case APPLIED_CHARGER -> "ae2.emi_integration.category_charger";
                case APPLIED_INSCRIBER_PRESS, APPLIED_INSCRIBER_INSCRIBE -> "block.ae2.inscriber";
                case APPLIED_TRANSFORM_FLUID, APPLIED_TRANSFORM_EXPLOSION -> "ae2.rei_jei_integration.transform_category";
                case APPLIED_ENTROPY_HEAT, APPLIED_ENTROPY_COOL -> "ae2.emi_integration.category_entropy_manipulator";
                case APPLIED_MATTER_CANNON -> "item.ae2.matter_cannon";
                case EIDOLON_CRUCIBLE -> "jei.eidolon_repraised.crucible";
                case EIDOLON_WORKTABLE -> "jei.eidolon_repraised.worktable";
                case EIDOLON_RITUAL_BRAZIER_COMMAND, EIDOLON_RITUAL_BRAZIER_CRAFTING,
                        EIDOLON_RITUAL_BRAZIER_LOCATION, EIDOLON_RITUAL_BRAZIER_SUMMONING ->
                        "jei.eidolon_repraised.ritual";
                case IE_ALLOY -> "block.immersiveengineering.alloy_smelter";
                case IE_ARC_FURNACE -> "block.immersiveengineering.arc_furnace";
                case IE_BLAST_FURNACE_FUEL -> "gui.immersiveengineering.blastFurnace.fuel";
                case IE_BLAST_FURNACE -> "block.immersiveengineering.blast_furnace";
                case IE_BLUEPRINT -> "item.immersiveengineering.blueprint";
                case IE_BOTTLING_MACHINE -> "block.immersiveengineering.bottling_machine";
                case IE_CLOCHE -> "block.immersiveengineering.cloche";
                case IE_COKE_OVEN -> "block.immersiveengineering.coke_oven";
                case IE_CRUSHER -> "block.immersiveengineering.crusher";
                case IE_FERMENTER -> "block.immersiveengineering.fermenter";
                case IE_FERTILIZER -> "desc.immersiveengineering.jei.category.fertilizer";
                case IE_GENERATOR_FUEL -> null;
                case IE_METAL_PRESS -> "block.immersiveengineering.metal_press";
                case IE_MINERAL_MIX -> "ie.manual.entry.mineral_title";
                case IE_MIXER -> "block.immersiveengineering.mixer";
                case IE_REFINERY -> "block.immersiveengineering.refinery";
                case IE_SAWMILL -> "block.immersiveengineering.sawmill";
                case IE_SQUEEZER -> "block.immersiveengineering.squeezer";
                case PNEUMATIC_PRESSURE_CHAMBER -> "pneumaticcraft.igwtab.entry.pressure_chamber";
                case PNEUMATIC_EXPLOSION_CRAFTING -> "pneumaticcraft.gui.nei.title.explosionCrafting";
                case PNEUMATIC_ASSEMBLY_DRILL -> "block.pneumaticcraft.assembly_drill";
                case PNEUMATIC_ASSEMBLY_LASER -> "block.pneumaticcraft.assembly_laser";
                case PNEUMATIC_FLUID_MIXER -> "block.pneumaticcraft.fluid_mixer";
                case PNEUMATIC_REFINERY -> "block.pneumaticcraft.refinery";
                case PNEUMATIC_THERMO_PLANT -> "block.pneumaticcraft.thermopneumatic_processing_plant";
                case PNEUMATIC_HEAT_FRAME_COOLING -> "pneumaticcraft.gui.nei.title.heatFrameCooling";
                case PNEUMATIC_AMADRON -> "pneumaticcraft.gui.amadron";
                case PNEUMATIC_FUEL_QUALITY -> null;
                case PNEUMATIC_HEAT_PROPERTIES -> "pneumaticcraft.gui.jei.title.heatProperties";
                default -> null;
            };
            String translated = officialKey == null
                    ? fallback : Component.translatableWithFallback(officialKey, fallback).getString();
            String suffixKey = switch (this) {
                case APPLIED_INSCRIBER_PRESS -> "press";
                case APPLIED_INSCRIBER_INSCRIBE -> "inscribe";
                case APPLIED_TRANSFORM_FLUID -> "fluid";
                case APPLIED_TRANSFORM_EXPLOSION -> "explosion";
                case APPLIED_ENTROPY_HEAT -> "heat";
                case APPLIED_ENTROPY_COOL -> "cool";
                case APPLIED_MATTER_CANNON -> "matter_cannon";
                default -> null;
            };
            if (suffixKey != null) {
                return translated + Component.translatable("screen.kubejs_hand_copy.applied_suffix." + suffixKey).getString();
            }
            String eidolonSuffix = switch (this) {
                case EIDOLON_RITUAL_BRAZIER_COMMAND -> "command";
                case EIDOLON_RITUAL_BRAZIER_CRAFTING -> "crafting";
                case EIDOLON_RITUAL_BRAZIER_LOCATION -> "location";
                case EIDOLON_RITUAL_BRAZIER_SUMMONING -> "summoning";
                default -> null;
            };
            return eidolonSuffix == null ? translated
                    : translated + Component.translatable("screen.kubejs_hand_copy.eidolon_suffix." + eidolonSuffix).getString();
        }

        public Type next(int direction) {
            Type[] values = values();
            return values[Math.floorMod(ordinal() + direction, values.length)];
        }

        public boolean isAvailable() {
            if (AdditionalRecipeCompatibility.supports(this)) return ModList.get().isLoaded(AdditionalRecipeCompatibility.modId(this)) && ModList.get().isLoaded("kubejs");
            if (DieselRecipeCompatibility.supports(this)) return ModList.get().isLoaded("createdieselgenerators")
                    && ModList.get().isLoaded("create") && ModList.get().isLoaded("kubejs");
            if (MiAddRecipeCompatibility.supports(this)) return ModList.get().isLoaded("mi_add")
                    && ModList.get().isLoaded("mmcr") && ModList.get().isLoaded("kubejs");
            return switch (this) {
                case EXISTING -> false;
                case MI_ASSEMBLER, MI_CENTRIFUGE, MI_CHEMICAL_REACTOR, MI_COMPRESSOR,
                        MI_CUTTING_MACHINE, MI_DISTILLERY, MI_ELECTROLYZER, MI_FURNACE,
                        MI_MACERATOR, MI_MIXER, MI_PACKER, MI_POLARIZER, MI_UNPACKER,
                        MI_WIREMILL, MI_BLAST_FURNACE, MI_COKE_OVEN, MI_DISTILLATION_TOWER,
                        MI_FUSION_REACTOR, MI_HEAT_EXCHANGER, MI_IMPLOSION_COMPRESSOR,
                        MI_OIL_DRILLING_RIG, MI_PRESSURIZER, MI_QUARRY, MI_VACUUM_FREEZER ->
                        ModList.get().isLoaded("modern_industrialization") && ModList.get().isLoaded("kubejs");
                case CREATE_PRESSING, CREATE_COMPACTING, CREATE_MECHANICAL, CREATE_SEQUENCED_ASSEMBLY,
                        CREATE_MIXING, CREATE_CRUSHING, CREATE_CUTTING, CREATE_MILLING, CREATE_SPLASHING,
                        CREATE_BASIN ->
                        ModList.get().isLoaded("create") && ModList.get().isLoaded("kubejs");
                case MEK_CRUSHING, MEK_ENRICHING, MEK_SMELTING, MEK_COMBINING, MEK_COMPRESSING,
                        MEK_PURIFYING, MEK_INJECTING, MEK_METALLURGIC_INFUSING, MEK_SAWING,
                        MEK_CHEMICAL_INFUSING, MEK_CRYSTALLIZING, MEK_DISSOLUTION, MEK_ENERGY_CONVERSION ->
                        ModList.get().isLoaded("mekanism") && ModList.get().isLoaded("kubejs");
                case LYCHEE_ANVIL_CRAFTING, LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING,
                        LYCHEE_BLOCK_EXPLODING, LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING,
                        LYCHEE_ITEM_BURNING, LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE,
                        LYCHEE_LIGHTNING_CHANNELING, LYCHEE_RANDOM_BLOCK_TICKING ->
                        ModList.get().isLoaded("lychee") && ModList.get().isLoaded("lycheejs");
                case EIDOLON_CRUCIBLE, EIDOLON_ATHAME_FORAGING, EIDOLON_RITUAL_BRAZIER_COMMAND,
                        EIDOLON_RITUAL_BRAZIER_CRAFTING, EIDOLON_RITUAL_BRAZIER_LOCATION,
                        EIDOLON_RITUAL_BRAZIER_SUMMONING, EIDOLON_WORKTABLE ->
                        ModList.get().isLoaded("eidolon_repraised") && ModList.get().isLoaded("kubejs");
                case IE_ALLOY, IE_ARC_FURNACE, IE_BLAST_FURNACE_FUEL, IE_BLAST_FURNACE,
                        IE_BLUEPRINT, IE_BOTTLING_MACHINE, IE_CLOCHE, IE_COKE_OVEN,
                        IE_CRUSHER, IE_FERMENTER, IE_FERTILIZER, IE_GENERATOR_FUEL,
                        IE_METAL_PRESS, IE_MINERAL_MIX, IE_MIXER, IE_REFINERY,
                        IE_SAWMILL, IE_SQUEEZER ->
                        ModList.get().isLoaded("immersiveengineering")
                                && ModList.get().isLoaded("kubejs");
                case PNEUMATIC_PRESSURE_CHAMBER, PNEUMATIC_EXPLOSION_CRAFTING,
                        PNEUMATIC_ASSEMBLY_DRILL, PNEUMATIC_ASSEMBLY_LASER,
                        PNEUMATIC_FLUID_MIXER, PNEUMATIC_REFINERY, PNEUMATIC_THERMO_PLANT,
                        PNEUMATIC_HEAT_FRAME_COOLING, PNEUMATIC_AMADRON,
                        PNEUMATIC_FUEL_QUALITY, PNEUMATIC_HEAT_PROPERTIES ->
                        ModList.get().isLoaded("pneumaticcraft")
                                && ModList.get().isLoaded("kubejs");
                case APPLIED_CHARGER, APPLIED_INSCRIBER_PRESS, APPLIED_INSCRIBER_INSCRIBE,
                        APPLIED_TRANSFORM_FLUID, APPLIED_TRANSFORM_EXPLOSION, APPLIED_ENTROPY_HEAT,
                        APPLIED_ENTROPY_COOL, APPLIED_MATTER_CANNON ->
                        ModList.get().isLoaded("ae2") && ModList.get().isLoaded("kubejs");
                default -> true;
            };
        }
    }

    private RecipeSnippetGenerator() {
    }

    public static String generate(Type type, List<HoveredIngredient> inputSlots,
                                  List<HoveredIngredient> outputSlots, double[] outputChances,
                                  String recipeId, int cookingTime, int heatLevel, RegistryAccess registryAccess) {
        return wrapFragments(List.of(generateFragment(type, inputSlots, outputSlots, outputChances,
                recipeId, cookingTime, heatLevel, registryAccess)), true);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel, RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, List.of(), 5, registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, assemblySteps, loops, 1.0, registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, assemblySteps, loops, matterCannonWeight, new String[7], new String[4], registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields,
                                          RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, assemblySteps, loops, matterCannonWeight, mekFields, new String[4], registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields, String[] lycheeFields,
                                          RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime, heatLevel,
                assemblySteps, loops, matterCannonWeight, mekFields, lycheeFields, new String[12], registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields, String[] lycheeFields,
                                          String[] eidolonFields, RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, assemblySteps, loops, matterCannonWeight, mekFields, lycheeFields,
                eidolonFields, new String[8], registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields, String[] lycheeFields,
                                          String[] eidolonFields, String[] ieFields,
                                          RegistryAccess registryAccess) {
        return generateFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime, heatLevel,
                assemblySteps, loops, matterCannonWeight, mekFields, lycheeFields, eidolonFields,
                ieFields, defaultMiInputChances(), registryAccess);
    }

    public static String generateFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields, String[] lycheeFields,
                                          String[] eidolonFields, String[] ieFields, double[] miInputChances,
                                          RegistryAccess registryAccess) {
        if (outputSlots.stream().anyMatch(value -> value != null && value.isTag())) {
            throw new IllegalArgumentException(PlayerText.tr("配方输出必须是具体物品；物品标签只能用于输入。"));
        }
        if (AdditionalRecipeCompatibility.supports(type)) return NativeRecipeJson.generate(new NativeRecipeJson.Request(type,
                inputSlots, outputSlots, outputChances, cookingTime, heatLevel, assemblySteps, loops, matterCannonWeight,
                mekFields, eidolonFields, ieFields, miInputChances, registryAccess), recipeId);
        String legacy = generateLegacyFragment(type, inputSlots, outputSlots, outputChances, recipeId, cookingTime,
                heatLevel, assemblySteps, loops, matterCannonWeight, mekFields, lycheeFields, eidolonFields,
                ieFields, miInputChances, registryAccess);
        if (!NativeRecipeJson.supports(type)) return legacy;
        return NativeRecipeJson.generate(new NativeRecipeJson.Request(type, inputSlots, outputSlots, outputChances,
                cookingTime, heatLevel, assemblySteps, loops, matterCannonWeight, mekFields, eidolonFields,
                ieFields, miInputChances, registryAccess), recipeId);
    }

    private static String generateLegacyFragment(Type type, List<HoveredIngredient> inputSlots,
                                          List<HoveredIngredient> outputSlots, double[] outputChances,
                                          String recipeId, int cookingTime, int heatLevel,
                                          List<SequencedAssemblyStep> assemblySteps, int loops,
                                          double matterCannonWeight, String[] mekFields, String[] lycheeFields,
                                          String[] eidolonFields, String[] ieFields, double[] miInputChances,
                                          RegistryAccess registryAccess) {
        String id = recipeId == null ? "" : recipeId.trim();
        if (type == Type.REMOVE) {
            if (id.isEmpty()) {
                throw new IllegalArgumentException(PlayerText.tr("请填写要删除的配方 ID。"));
            }
            return "event.remove({ id: '" + escape(id) + "' })";
        }
        if (MiAddRecipeCompatibility.supports(type)) {
            return MiAddRecipeCompatibility.generate(type, inputSlots, outputSlots, outputChances,
                    miInputChances, id, cookingTime, ieFields, registryAccess);
        }
        if (DieselRecipeCompatibility.supports(type)) {
            return DieselRecipeCompatibility.generate(type, inputSlots, outputSlots, outputChances, id,
                    cookingTime, heatLevel, ieFields, registryAccess);
        }
        if (isModernIndustrialization(type)) {
            return modernIndustrializationRecipe(type, inputSlots, outputSlots, outputChances,
                    miInputChances, id, cookingTime, ieFields, registryAccess);
        }
        if (isPneumaticCraft(type)) {
            return pneumaticCraftRecipe(type, inputSlots, outputSlots, id,
                    ieFields == null ? new String[24] : ieFields, registryAccess);
        }
        List<HoveredIngredient> inputs = inputSlots.stream().filter(RecipeSnippetGenerator::present).toList();
        List<HoveredIngredient> outputs = outputSlots.stream().filter(RecipeSnippetGenerator::present).toList();
        boolean matterCannon = type == Type.APPLIED_MATTER_CANNON;
        boolean appliedTransformFluid = type == Type.APPLIED_TRANSFORM_FLUID;
        boolean mekChemicalOutput = type == Type.MEK_CHEMICAL_INFUSING || type == Type.MEK_DISSOLUTION;
        boolean mekEnergyOutput = type == Type.MEK_ENERGY_CONVERSION;
        boolean lycheePosts = isLycheePostType(type);
        boolean eidolonTextOutput = type == Type.EIDOLON_RITUAL_BRAZIER_COMMAND
                || type == Type.EIDOLON_RITUAL_BRAZIER_LOCATION
                || type == Type.EIDOLON_RITUAL_BRAZIER_SUMMONING;
        boolean ieType = isImmersiveEngineering(type);
        boolean ieNoOutput = type == Type.IE_BLAST_FURNACE_FUEL || type == Type.IE_FERTILIZER
                || type == Type.IE_GENERATOR_FUEL || type == Type.IE_MINERAL_MIX;
        String[] mekParams = mekFields == null ? new String[7] : mekFields;
        String[] lycheeParams = lycheeFields == null ? new String[4] : lycheeFields;
        String[] eidolonParams = eidolonFields == null ? new String[12] : eidolonFields;
        String[] ieParams = ieFields == null ? new String[8] : ieFields;
        if (outputs.isEmpty() && !matterCannon && !mekChemicalOutput && !mekEnergyOutput && !lycheePosts
                && !eidolonTextOutput && !ieNoOutput) {
            throw new IllegalArgumentException(PlayerText.tr("请至少选择一个输出物品或流体。"));
        }
        boolean basin = type == Type.CREATE_MIXING || type == Type.CREATE_COMPACTING || type == Type.CREATE_BASIN;
        boolean sequencedAssembly = type == Type.CREATE_SEQUENCED_ASSEMBLY;
        boolean processing = basin || sequencedAssembly || type == Type.CREATE_PRESSING || type == Type.CREATE_CRUSHING
                || type == Type.CREATE_CUTTING || type == Type.CREATE_MILLING || type == Type.CREATE_SPLASHING;
        if (basin) {
            requireSlotKinds(inputSlots, MAX_BASIN_ITEM_INPUTS, MAX_BASIN_FLUID_INPUTS, "input");
            requireSlotKinds(outputSlots, 4, 2, "output");
            if (type == Type.CREATE_COMPACTING && outputs.stream().noneMatch(output -> !output.isFluid())) {
                throw new IllegalArgumentException(PlayerText.tr("压缩配方至少需要一个物品输出。"));
            }
        }
        if (appliedTransformFluid) {
            requireSlotKinds(inputSlots, 9, 1, "input");
        }
        if (ieType) validateIeSlotKinds(type, inputSlots, outputSlots);
        if (!basin && !appliedTransformFluid && !ieType && inputs.stream().anyMatch(HoveredIngredient::isFluid)) {
            throw new IllegalArgumentException(PlayerText.tr("此配方类型的输入必须是物品。"));
        }
        if (!basin && !ieType && outputs.stream().anyMatch(HoveredIngredient::isFluid)) {
            throw new IllegalArgumentException(PlayerText.tr("此配方类型的输出必须是物品。"));
        }
        int maxOutputs = switch (type) {
            case CREATE_MIXING, CREATE_COMPACTING, CREATE_BASIN -> 6;
            case CREATE_PRESSING -> 2;
            case CREATE_SEQUENCED_ASSEMBLY -> 12;
            case CREATE_CRUSHING -> 7;
            case CREATE_CUTTING, CREATE_MILLING -> 4;
            case CREATE_SPLASHING -> 12;
            case MEK_SAWING -> 2;
            case LYCHEE_ANVIL_CRAFTING -> 1;
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING, LYCHEE_BLOCK_EXPLODING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_ITEM_BURNING,
                    LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE, LYCHEE_LIGHTNING_CHANNELING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> 12;
            case IE_ARC_FURNACE -> 9;
            case IE_CLOCHE -> 6;
            case IE_BOTTLING_MACHINE -> 4;
            case IE_SAWMILL -> 10;
            case IE_CRUSHER -> 5;
            case IE_FERMENTER, IE_SQUEEZER -> 2;
            case IE_BLAST_FURNACE -> 2;
            default -> 1;
        };
        if (outputs.size() > maxOutputs) {
            throw new IllegalArgumentException(PlayerText.tr("输出数量超过此配方类型的上限。"));
        }

        List<String> formattedOutputs = new ArrayList<>();
        for (int i = 0; i < outputSlots.size(); i++) {
            HoveredIngredient output = outputSlots.get(i);
            if (!present(output)) continue;
            double chance = outputChances != null && i < outputChances.length ? outputChances[i] : 1.0;
            if (!Double.isFinite(chance) || chance <= 0 || chance > 1) {
                throw new IllegalArgumentException(PlayerText.tr("输出概率必须大于 0% 且不超过 100%。"));
            }
            if ((!processing && !lycheePosts && !ieOutputChance(type, i) || output.isFluid()) && chance != 1.0) {
                throw new IllegalArgumentException(PlayerText.tr("该输出不支持概率设置。"));
            }
            String formatted = ingredient(output, registryAccess, true);
            formattedOutputs.add(processing && chance < 1.0
                    ? "CreateItem.of(" + formatted + ", " + chance + ")" : formatted);
        }
        String outputText = processing ? "[" + String.join(", ", formattedOutputs) + "]"
                : formattedOutputs.isEmpty() ? "null" : formattedOutputs.getFirst();
        String expression;

        switch (type) {
            case SHAPED, CREATE_MECHANICAL -> expression = shaped(type, outputText, inputSlots, registryAccess);
            case SHAPELESS -> {
                requireInputs(inputs, 1, 9);
                expression = "event.shapeless(" + outputText + ", [" + joinIngredients(inputs, registryAccess, false) + "])";
            }
            case SMELTING, BLASTING, SMOKING, STONECUTTING, CREATE_PRESSING,
                    CREATE_CRUSHING, CREATE_CUTTING, CREATE_MILLING, CREATE_SPLASHING,
                    MEK_CRUSHING, MEK_ENRICHING, MEK_SMELTING -> {
                requireInputs(inputs, 1, 1);
                String method = switch (type) {
                    case SMELTING -> "event.smelting";
                    case BLASTING -> "event.blasting";
                    case SMOKING -> "event.smoking";
                    case STONECUTTING -> "event.stonecutting";
                    case CREATE_PRESSING -> "event.recipes.create.pressing";
                    case CREATE_CRUSHING -> "event.recipes.create.crushing";
                    case CREATE_CUTTING -> "event.recipes.create.cutting";
                    case CREATE_MILLING -> "event.recipes.create.milling";
                    case CREATE_SPLASHING -> "event.recipes.create.splashing";
                    case MEK_CRUSHING -> "event.recipes.mekanism.crushing";
                    case MEK_ENRICHING -> "event.recipes.mekanism.enriching";
                    case MEK_SMELTING -> "event.recipes.mekanism.smelting";
                    default -> throw new IllegalStateException("Unexpected recipe type: " + type);
                };
                boolean mek = type == Type.MEK_CRUSHING || type == Type.MEK_ENRICHING || type == Type.MEK_SMELTING;
                boolean sizedCreateInput = switch (type) {
                    case CREATE_PRESSING, CREATE_CRUSHING, CREATE_CUTTING, CREATE_MILLING, CREATE_SPLASHING -> true;
                    default -> false;
                };
                expression = method + "(" + outputText + ", "
                        + ingredient(inputs.getFirst(), registryAccess, mek || sizedCreateInput) + ")";
                if (type == Type.SMELTING || type == Type.BLASTING || type == Type.SMOKING) {
                    expression += ".cookingTime(" + Math.max(1, cookingTime) + ")";
                }
            }
            case SMITHING -> {
                requireInputs(inputs, 3, 3);
                requirePosition(inputSlots, 0);
                requirePosition(inputSlots, 1);
                requirePosition(inputSlots, 2);
                expression = "event.smithing(" + outputText + ", "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", "
                        + ingredient(inputSlots.get(1), registryAccess, false) + ", "
                        + ingredient(inputSlots.get(2), registryAccess, false) + ")";
            }
            case MEK_COMBINING -> {
                requireInputs(inputs, 2, 2);
                requirePosition(inputSlots, 0);
                requirePosition(inputSlots, 1);
                expression = "event.recipes.mekanism.combining(" + outputText + ", "
                        + ingredient(inputSlots.get(0), registryAccess, true) + ", "
                        + ingredient(inputSlots.get(1), registryAccess, true) + ")";
            }
            case MEK_COMPRESSING, MEK_PURIFYING, MEK_INJECTING -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                requireOutputs(outputs, 1, 1);
                String method = switch (type) {
                    case MEK_COMPRESSING -> "compressing";
                    case MEK_PURIFYING -> "purifying";
                    default -> "injecting";
                };
                expression = "event.recipes.mekanism." + method + "(" + outputText + ", "
                        + ingredient(inputs.getFirst(), registryAccess, true) + ", "
                        + mekChemicalStack(mekParams, 0, 1, "气体输入") + ")";
            }
            case MEK_METALLURGIC_INFUSING -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                requireOutputs(outputs, 1, 1);
                String infusionType = mekChemicalId(mekParams, 0, "灌注类型");
                long amount = mekAmount(mekParams, 1, "灌注量");
                expression = "event.recipes.mekanism.metallurgic_infusing(" + outputText + ", "
                        + ingredient(inputs.getFirst(), registryAccess, true) + ", '"
                        + escape(infusionType) + "', " + amount + ")";
            }
            case MEK_SAWING -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                requireOutputs(outputs, 1, 2);
                expression = "event.recipes.mekanism.sawing(" + ingredient(outputs.getFirst(), registryAccess, true)
                        + ", " + ingredient(inputs.getFirst(), registryAccess, true);
                if (outputs.size() == 2) {
                    expression += ", " + ingredient(outputs.get(1), registryAccess, true);
                }
                expression += ")";
            }
            case MEK_CHEMICAL_INFUSING -> {
                expression = "event.recipes.mekanism.chemical_infusing("
                        + mekChemicalStack(mekParams, 4, 5, "化学品输出") + ", "
                        + mekChemicalStack(mekParams, 0, 1, "左侧化学品输入") + ", "
                        + mekChemicalStack(mekParams, 2, 3, "右侧化学品输入") + ")";
            }
            case MEK_CRYSTALLIZING -> {
                requireOutputs(outputs, 1, 1);
                expression = "event.recipes.mekanism.crystallizing(" + outputText + ", "
                        + mekChemicalStack(mekParams, 0, 1, "化学品输入") + ")";
            }
            case MEK_DISSOLUTION -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                expression = "event.recipes.mekanism.dissolution("
                        + mekChemicalStack(mekParams, 4, 5, "气体输出") + ", "
                        + mekChemicalStack(mekParams, 0, 1, "气体输入") + ", "
                        + ingredient(inputs.getFirst(), registryAccess, true) + ")";
            }
            case MEK_ENERGY_CONVERSION -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                long energy;
                try {
                    energy = Long.parseLong(mekValue(mekParams, 6, "能量输出").trim());
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException(PlayerText.tr("能量输出需要填写大于 0 的整数（焦耳）。"));
                }
                if (energy < 1) throw new IllegalArgumentException(PlayerText.tr("能量输出需要大于 0（焦耳）。"));
                expression = "event.recipes.mekanism.energy_conversion("
                        + ingredient(inputs.getFirst(), registryAccess, true) + ", " + energy + ")";
            }
            case LYCHEE_ANVIL_CRAFTING -> {
                requireInputs(inputs, 1, 2);
                requireOutputs(outputs, 1, 1);
                long levelCost = lycheeAmount(lycheeParams, 2, "铁砧等级消耗");
                long materialCost = lycheeAmount(lycheeParams, 3, "铁砧材料消耗");
                expression = "event.recipes.lychee.anvil_crafting(["
                        + "Ingredient.of(" + ingredient(inputs.get(0), registryAccess, false) + "), "
                        + "Ingredient.of(" + ingredient(inputs.get(1), registryAccess, false) + ")], "
                        + ingredient(outputs.getFirst(), registryAccess, true) + ", "
                        + levelCost + ", " + materialCost + ")";
            }
            case LYCHEE_BLOCK_CLICKING -> {
                requireInputs(inputs, 1, 2);
                expression = "event.recipes.lychee.block_clicking(["
                        + lycheeSizedIngredients(inputs, registryAccess) + "], "
                        + lycheeBlock(lycheeParams, 0, "目标方块谓词") + ", "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_BLOCK_CRUSHING -> {
                expression = "event.recipes.lychee.block_crushing("
                        + lycheeBlock(lycheeParams, 0, "坠落方块谓词", "BlockPredicateWrapper.ANVIL") + ", "
                        + lycheeBlock(lycheeParams, 1, "落地方块谓词", "BlockPredicateWrapper.ANY") + ", ["
                        + lycheeSizedIngredients(inputs, registryAccess) + "], "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_BLOCK_EXPLODING -> expression = "event.recipes.lychee.block_exploding("
                    + lycheeBlock(lycheeParams, 0, "爆炸方块谓词") + ", "
                    + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            case LYCHEE_BLOCK_INTERACTING -> {
                requireInputs(inputs, 1, 2);
                expression = "event.recipes.lychee.block_interacting(["
                        + lycheeSizedIngredients(inputs, registryAccess) + "], "
                        + lycheeBlock(lycheeParams, 0, "交互方块谓词") + ", "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_DRIPSTONE_DRIPPING -> expression = "event.recipes.lychee.dripstone_dripping("
                    + lycheeBlock(lycheeParams, 0, "滴水源方块谓词") + ", "
                    + lycheeBlock(lycheeParams, 1, "目标方块谓词") + ", "
                    + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            case LYCHEE_ITEM_BURNING -> {
                requireInputs(inputs, 1, 1);
                expression = "event.recipes.lychee.item_burning("
                        + lycheeSizedIngredient(inputs.getFirst(), registryAccess) + ", "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_ITEM_EXPLODING, LYCHEE_LIGHTNING_CHANNELING -> {
                requireInputs(inputs, 1, 9);
                String method = type == Type.LYCHEE_ITEM_EXPLODING ? "item_exploding" : "lightning_channeling";
                expression = "event.recipes.lychee." + method + "(["
                        + lycheeSizedIngredients(inputs, registryAccess) + "], "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_ITEM_INSIDE -> {
                requireInputs(inputs, 1, 2);
                expression = "event.recipes.lychee.item_inside(["
                        + lycheeSizedIngredients(inputs, registryAccess) + "], "
                        + lycheeBlock(lycheeParams, 0, "容器方块谓词") + ", "
                        + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            }
            case LYCHEE_RANDOM_BLOCK_TICKING -> expression = "event.recipes.lychee.random_block_ticking("
                    + lycheeBlock(lycheeParams, 0, "目标方块谓词") + ", "
                    + lycheePosts(outputSlots, outputChances, registryAccess) + ")";
            case EIDOLON_CRUCIBLE -> {
                requireOutputs(outputs, 1, 1);
                if (inputSlots.size() < 12) throw new IllegalArgumentException(PlayerText.tr("坩埚步骤输入槽不足。"));
                List<String> steps = new ArrayList<>();
                boolean previousStepPresent = true;
                for (int step = 0; step < 4; step++) {
                    List<HoveredIngredient> stepInputs = inputSlots.subList(step * 3, step * 3 + 3).stream()
                            .filter(RecipeSnippetGenerator::present).toList();
                    if (stepInputs.isEmpty()) {
                        previousStepPresent = false;
                        continue;
                    }
                    if (!previousStepPresent) throw new IllegalArgumentException(PlayerText.tr("坩埚步骤不能跳号，请按顺序填写。 "));
                    int stirs = eidolonInt(eidolonParams, 8 + step, "第 " + (step + 1) + " 步搅拌次数", 0, 100000);
                    steps.add("StepIngredients.of([" + joinIngredients(stepInputs, registryAccess, false) + "], " + stirs + ")");
                }
                if (steps.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("坩埚配方至少需要一个步骤。 "));
                expression = "event.recipes.eidolon_repraised.crucible(" + outputText + ", ["
                        + String.join(", ", steps) + "])";
            }
            case EIDOLON_ATHAME_FORAGING -> {
                requirePosition(inputSlots, 0);
                requireOutputs(outputs, 1, 1);
                if (!(inputSlots.getFirst().itemStack().getItem() instanceof BlockItem)) {
                    throw new IllegalArgumentException(PlayerText.tr("觅食输入需要选择方块物品。"));
                }
                expression = "event.recipes.eidolon_repraised.athame_foraging("
                        + ingredient(outputs.getFirst(), registryAccess, true) + ", "
                        + ingredient(inputSlots.getFirst(), registryAccess, false) + ")";
            }
            case EIDOLON_RITUAL_BRAZIER_COMMAND -> {
                requirePosition(inputSlots, 0);
                List<String> commands = new ArrayList<>();
                for (int index = 4; index < 8; index++) {
                    String command = eidolonParams[index] == null ? "" : eidolonParams[index].trim();
                    if (!command.isEmpty()) commands.add("'" + escape(command) + "'");
                }
                if (commands.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("至少填写一条仪式命令。 "));
                expression = "event.recipes.eidolon_repraised.ritual_brazier_command(["
                        + String.join(", ", commands) + "], "
                        + ingredient(inputSlots.getFirst(), registryAccess, false) + ", "
                        + eidolonList(inputSlots, 1, 5, registryAccess) + ", "
                        + eidolonList(inputSlots, 5, 9, registryAccess) + ", "
                        + eidolonHealth(eidolonParams) + ")";
            }
            case EIDOLON_RITUAL_BRAZIER_CRAFTING -> {
                requirePosition(inputSlots, 0);
                requireOutputs(outputs, 1, 1);
                boolean keepNbt = Boolean.parseBoolean(eidolonValue(eidolonParams, 2, "保留试剂 NBT"));
                expression = "event.recipes.eidolon_repraised.ritual_brazier_crafting("
                        + outputText + ", " + ingredient(inputSlots.getFirst(), registryAccess, false) + ", "
                        + eidolonList(inputSlots, 1, 5, registryAccess) + ", "
                        + eidolonList(inputSlots, 5, 9, registryAccess) + ", "
                        + eidolonHealth(eidolonParams) + ", " + keepNbt + ")";
            }
            case EIDOLON_RITUAL_BRAZIER_LOCATION -> {
                requirePosition(inputSlots, 0);
                String structure = eidolonText(eidolonParams, 3, "目标结构 ID");
                expression = "event.recipes.eidolon_repraised.ritual_brazier_location('"
                        + escape(structure) + "', " + ingredient(inputSlots.getFirst(), registryAccess, false) + ", "
                        + eidolonList(inputSlots, 1, 5, registryAccess) + ", "
                        + eidolonList(inputSlots, 5, 9, registryAccess) + ", "
                        + eidolonHealth(eidolonParams) + ")";
            }
            case EIDOLON_RITUAL_BRAZIER_SUMMONING -> {
                requirePosition(inputSlots, 0);
                String entity = eidolonText(eidolonParams, 3, "召唤实体 ID");
                int count = eidolonInt(eidolonParams, 1, "召唤数量", 1, 100000);
                expression = "event.recipes.eidolon_repraised.ritual_brazier_summoning('"
                        + escape(entity) + "', " + ingredient(inputSlots.getFirst(), registryAccess, false) + ", "
                        + eidolonList(inputSlots, 1, 5, registryAccess) + ", "
                        + eidolonList(inputSlots, 5, 9, registryAccess) + ", " + count + ", "
                        + eidolonHealth(eidolonParams) + ")";
            }
            case EIDOLON_WORKTABLE -> {
                requireOutputs(outputs, 1, 1);
                expression = eidolonWorktable(outputText, inputSlots, registryAccess);
            }
            case IE_ALLOY -> {
                HoveredIngredient first = ieRequiredItem(inputSlots, 0, "合金窑主输入");
                HoveredIngredient second = ieRequiredItem(inputSlots, 1, "合金窑副输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "合金窑输出");
                int time = ieInteger(ieParams, 0, "加工时间", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.alloy("
                        + ieTagOutput(result, registryAccess) + ", "
                        + ieSizedInput(first, registryAccess) + ", "
                        + ieSizedInput(second, registryAccess) + ", " + time + ")";
            }
            case IE_ARC_FURNACE -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "电弧炉输入");
                List<String> results = ieTagOutputs(outputSlots, 0, 4, registryAccess);
                if (results.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("电弧炉至少需要一个主输出。"));
                int time = ieInteger(ieParams, 0, "加工时间", 1, Integer.MAX_VALUE);
                int energy = ieInteger(ieParams, 1, "能量消耗", 1, Integer.MAX_VALUE);
                List<String> additives = ieSizedInputs(inputSlots, 1, 7, registryAccess);
                List<String> secondaries = ieWeightedOutputs(outputSlots, 5, 9, outputChances, registryAccess);
                String slag = present(slot(outputSlots, 4))
                        ? ieTagOutput(slot(outputSlots, 4), registryAccess) : null;
                expression = "event.recipes.immersiveengineering.arc_furnace(["
                        + String.join(", ", results) + "], " + ieSizedInput(input, registryAccess)
                        + ", " + time + ", " + energy + ", [" + String.join(", ", additives)
                        + "], [" + String.join(", ", secondaries) + "]"
                        + (slag == null ? "" : ", " + slag) + ")";
            }
            case IE_BLAST_FURNACE_FUEL -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "高炉燃料");
                int time = ieInteger(ieParams, 0, "燃烧时间", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.blast_furnace_fuel("
                        + iePlainInput(input, registryAccess) + ", " + time + ")";
            }
            case IE_BLAST_FURNACE -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "高炉输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "高炉输出");
                int time = ieInteger(ieParams, 0, "加工时间", 1, Integer.MAX_VALUE);
                String slag = present(slot(outputSlots, 1))
                        ? ", " + ieTagOutput(slot(outputSlots, 1), registryAccess) : "";
                expression = "event.recipes.immersiveengineering.blast_furnace("
                        + ieTagOutput(result, registryAccess) + ", " + ieSizedInput(input, registryAccess)
                        + ", " + time + slag + ")";
            }
            case IE_BLUEPRINT -> {
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "蓝图配方输出");
                List<String> blueprintInputs = ieSizedInputs(inputSlots, 0, 9, registryAccess);
                if (blueprintInputs.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("蓝图配方至少需要一个输入物品。"));
                String category = ieText(ieParams, 2, "蓝图分类");
                expression = "event.recipes.immersiveengineering.blueprint('" + escape(category) + "', "
                        + ieTagOutput(result, registryAccess) + ", [" + String.join(", ", blueprintInputs) + "])";
            }
            case IE_BOTTLING_MACHINE -> {
                HoveredIngredient fluid = ieRequiredFluid(inputSlots, 4, "灌装机流体");
                List<String> results = ieTagOutputs(outputSlots, 0, 4, registryAccess);
                if (results.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("灌装机至少需要一个输出物品。"));
                List<String> bottlingInputs = ieSizedInputs(inputSlots, 0, 4, registryAccess);
                if (bottlingInputs.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("灌装机至少需要一个物品输入。"));
                expression = "event.recipes.immersiveengineering.bottling_machine(["
                        + String.join(", ", results) + "], [" + String.join(", ", bottlingInputs) + "], "
                        + ingredient(fluid, registryAccess, false) + ")";
            }
            case IE_CLOCHE -> {
                HoveredIngredient seed = ieRequiredItem(inputSlots, 0, "园艺玻璃罩种子");
                HoveredIngredient soil = ieRequiredItem(inputSlots, 1, "园艺玻璃罩土壤");
                List<String> results = ieWeightedOutputs(outputSlots, 0, 6, outputChances, registryAccess);
                if (results.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("园艺玻璃罩至少需要一个输出。"));
                int time = ieInteger(ieParams, 0, "生长时间", 1, Integer.MAX_VALUE);
                String render = ieOptionalText(ieParams, 2);
                String fluid = present(slot(inputSlots, 2))
                        ? ingredient(slot(inputSlots, 2), registryAccess, false) : null;
                expression = "event.recipes.immersiveengineering.cloche([" + String.join(", ", results)
                        + "], " + iePlainInput(seed, registryAccess) + ", " + iePlainInput(soil, registryAccess)
                        + ", " + time
                        + (fluid == null && render.isEmpty() ? "" : ", " + (fluid == null ? "null" : fluid))
                        + (render.isEmpty() ? "" : ", " + render) + ")";
            }
            case IE_COKE_OVEN -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "焦炉输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "焦炉输出");
                int time = ieInteger(ieParams, 0, "加工时间", 1, Integer.MAX_VALUE);
                int creosote = ieInteger(ieParams, 1, "木焦油产量", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.coke_oven("
                        + ieTagOutput(result, registryAccess) + ", " + ieSizedInput(input, registryAccess)
                        + ", " + time + ", " + creosote + ")";
            }
            case IE_CRUSHER -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "粉碎机输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "粉碎机输出");
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                List<String> secondary = ieWeightedOutputs(outputSlots, 1, 5, outputChances, registryAccess);
                expression = "event.recipes.immersiveengineering.crusher("
                        + ieTagOutput(result, registryAccess) + ", " + iePlainInput(input, registryAccess)
                        + ", " + energy + ", [" + String.join(", ", secondary) + "])";
            }
            case IE_FERMENTER -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "发酵机输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "发酵机物品输出");
                HoveredIngredient fluid = ieRequiredFluid(outputSlots, 1, "发酵机流体输出");
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.fermenter("
                        + ieSizedInput(input, registryAccess) + ", " + energy + ", "
                        + ingredient(fluid, registryAccess, false) + ", " + ieTagOutput(result, registryAccess) + ")";
            }
            case IE_FERTILIZER -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "肥料物品");
                double modifier = ieDecimal(ieParams, 0, "生长倍率", 0.000001, 1000000);
                expression = "event.recipes.immersiveengineering.fertilizer("
                        + iePlainInput(input, registryAccess) + ", " + modifier + ")";
            }
            case IE_GENERATOR_FUEL -> {
                int burnTime = ieInteger(ieParams, 0, "燃烧时间", 1, Integer.MAX_VALUE);
                String tag = ieOptionalText(ieParams, 2).trim();
                if (tag.startsWith("#")) tag = tag.substring(1);
                List<String> fluids = ieFluidIds(inputSlots, 0, 4);
                if (tag.isEmpty() && fluids.isEmpty()) {
                    throw new IllegalArgumentException(PlayerText.tr("至少填写一种流体标签或选择一种流体。"));
                }
                if (!tag.isEmpty() && !tag.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                    throw new IllegalArgumentException(PlayerText.tr("流体标签需要填写有效 ID，例如 c:ethanol。"));
                }
                expression = "event.recipes.immersiveengineering.generator_fuel("
                        + burnTime + ", " + (tag.isEmpty() ? "null" : "'" + escape(tag) + "'")
                        + ", [" + String.join(", ", fluids) + "])";
            }
            case IE_METAL_PRESS -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "金属冲压机输入");
                HoveredIngredient mold = ieRequiredItem(inputSlots, 1, "冲压模具");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "金属冲压机输出");
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.metal_press("
                        + ieTagOutput(result, registryAccess) + ", " + ieSizedInput(input, registryAccess)
                        + ", Item.of(" + ingredient(mold, registryAccess, false) + "), " + energy + ")";
            }
            case IE_MINERAL_MIX -> {
                List<String> ores = ieWeightedInputs(inputSlots, 0, 6, outputChances, registryAccess);
                List<String> spoils = ieWeightedInputs(inputSlots, 6, 12, outputChances, registryAccess);
                if (ores.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("矿物混合至少需要一个矿石输出。"));
                int weight = ieInteger(ieParams, 0, "矿脉权重", 1, Integer.MAX_VALUE);
                double failChance = ieDecimal(ieParams, 1, "失败概率", 0, 1);
                List<String> biomes = ieCsvIds(ieOptionalText(ieParams, 2), "生物群系标签");
                String background = ieOptionalText(ieParams, 3).trim();
                if (background.isEmpty()) background = "Blocks.STONE";
                expression = "event.recipes.immersiveengineering.mineral_mix(["
                        + String.join(", ", ores) + "], [" + String.join(", ", spoils) + "], "
                        + weight + ", [" + biomes.stream().map(value -> "'" + escape(value) + "'")
                        .reduce((a, b) -> a + ", " + b).orElse("") + "], " + failChance + ", "
                        + background + ")";
            }
            case IE_MIXER -> {
                HoveredIngredient fluidInput = ieRequiredFluid(inputSlots, 0, "搅拌机流体输入");
                HoveredIngredient fluidOutput = ieRequiredFluid(outputSlots, 0, "搅拌机流体输出");
                List<String> mixerInputs = ieSizedInputs(inputSlots, 1, 7, registryAccess);
                if (mixerInputs.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("搅拌机至少需要一个物品输入。"));
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.mixer("
                        + ingredient(fluidOutput, registryAccess, false) + ", "
                        + ingredient(fluidInput, registryAccess, false) + ", ["
                        + String.join(", ", mixerInputs) + "], " + energy + ")";
            }
            case IE_REFINERY -> {
                HoveredIngredient output = ieRequiredFluid(outputSlots, 0, "精炼厂流体输出");
                HoveredIngredient input0 = ieRequiredFluid(inputSlots, 0, "精炼厂流体输入");
                HoveredIngredient catalyst = slot(inputSlots, 1);
                HoveredIngredient input1 = slot(inputSlots, 2);
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                if (present(catalyst) && catalyst.isFluid()) throw new IllegalArgumentException(PlayerText.tr("精炼厂催化剂必须是物品。"));
                if (present(input1) && !input1.isFluid()) throw new IllegalArgumentException(PlayerText.tr("精炼厂第二输入必须是流体。"));
                expression = "event.recipes.immersiveengineering.refinery("
                        + ingredient(output, registryAccess, false) + ", " + energy + ", "
                        + ingredient(input0, registryAccess, false) + ", "
                        + (present(catalyst) ? iePlainInput(catalyst, registryAccess) : "null")
                        + (present(input1) ? ", " + ingredient(input1, registryAccess, false) : "") + ")";
            }
            case IE_SAWMILL -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "锯木机输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "锯木机输出");
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                HoveredIngredient stripped = slot(outputSlots, 1);
                List<String> strippingSecondary = ieTagOutputs(outputSlots, 2, 6, registryAccess);
                List<String> secondary = ieTagOutputs(outputSlots, 6, 10, registryAccess);
                expression = "event.recipes.immersiveengineering.sawmill("
                        + ieTagOutput(result, registryAccess) + ", " + iePlainInput(input, registryAccess)
                        + ", " + energy + ", "
                        + (present(stripped) ? ieTagOutput(stripped, registryAccess) : "null")
                        + ", [" + String.join(", ", strippingSecondary) + "], ["
                        + String.join(", ", secondary) + "])";
            }
            case IE_SQUEEZER -> {
                HoveredIngredient input = ieRequiredItem(inputSlots, 0, "挤压机输入");
                HoveredIngredient result = ieRequiredItem(outputSlots, 0, "挤压机物品输出");
                HoveredIngredient fluid = ieRequiredFluid(outputSlots, 1, "挤压机流体输出");
                int energy = ieInteger(ieParams, 0, "能量消耗", 1, Integer.MAX_VALUE);
                expression = "event.recipes.immersiveengineering.squeezer("
                        + ieSizedInput(input, registryAccess) + ", " + energy + ", "
                        + ingredient(fluid, registryAccess, false) + ", " + ieTagOutput(result, registryAccess) + ")";
            }
            case APPLIED_CHARGER -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                expression = appliedHelperCall("AE2Recipes.charger", "event, "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", "
                        + ingredient(outputs.getFirst(), registryAccess, true), id);
            }
            case APPLIED_INSCRIBER_PRESS -> {
                requireInputs(inputs, 2, 2);
                requirePosition(inputSlots, 0);
                requirePosition(inputSlots, 1);
                expression = appliedHelperCall("AE2Recipes.inscriberPress", "event, "
                        + ingredient(inputSlots.get(1), registryAccess, false) + ", "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", "
                        + ingredient(outputs.getFirst(), registryAccess, true), id);
            }
            case APPLIED_INSCRIBER_INSCRIBE -> {
                requirePosition(inputSlots, 1);
                if (inputSlots.get(0) != null && inputSlots.get(0).isFluid()
                        || inputSlots.get(1).isFluid()
                        || inputSlots.get(2) != null && inputSlots.get(2).isFluid()) {
                    throw new IllegalArgumentException(PlayerText.tr("压印器输入只能选择物品。"));
                }
                String top = present(inputSlots.get(0)) ? ingredient(inputSlots.get(0), registryAccess, false) : "null";
                String bottom = present(inputSlots.get(2)) ? ingredient(inputSlots.get(2), registryAccess, false) : "null";
                expression = appliedHelperCall("AE2Recipes.inscriber", "event, 'inscribe', "
                        + ingredient(inputSlots.get(1), registryAccess, false) + ", " + top + ", " + bottom + ", "
                        + ingredient(outputs.getFirst(), registryAccess, true), id);
            }
            case APPLIED_TRANSFORM_FLUID -> {
                requirePosition(inputSlots, 9);
                List<HoveredIngredient> itemInputs = inputSlots.subList(0, Math.min(9, inputSlots.size())).stream()
                        .filter(RecipeSnippetGenerator::present).toList();
                requireInputs(itemInputs, 1, 9);
                var fluidId = BuiltInRegistries.FLUID.getKey(inputSlots.get(9).fluidStack().getFluid());
                if (fluidId == null) throw new IllegalArgumentException(PlayerText.tr("请选择有效的流体环境。"));
                expression = appliedHelperCall("AE2Recipes.transformFluid", "event, '#" + escape(fluidId.toString()) + "', ["
                        + joinIngredients(itemInputs, registryAccess, false) + "], "
                        + ingredient(outputs.getFirst(), registryAccess, false) + ", "
                        + outputs.getFirst().itemStack().getCount(), id);
            }
            case APPLIED_TRANSFORM_EXPLOSION -> {
                requireInputs(inputs, 1, 9);
                expression = appliedHelperCall("AE2Recipes.transformExplosion", "event, ["
                        + joinIngredients(inputs, registryAccess, false) + "], "
                        + ingredient(outputs.getFirst(), registryAccess, false) + ", "
                        + outputs.getFirst().itemStack().getCount(), id);
            }
            case APPLIED_ENTROPY_HEAT, APPLIED_ENTROPY_COOL -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                String helper = type == Type.APPLIED_ENTROPY_HEAT ? "entropyHeat" : "entropyCool";
                expression = appliedHelperCall("AE2Recipes." + helper, "event, "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", "
                        + ingredient(outputs.getFirst(), registryAccess, true), id);
            }
            case APPLIED_MATTER_CANNON -> {
                requireInputs(inputs, 1, 1);
                requirePosition(inputSlots, 0);
                if (!Double.isFinite(matterCannonWeight) || matterCannonWeight <= 0) {
                    throw new IllegalArgumentException(PlayerText.tr("物质炮弹药权重必须是大于 0 的数字。"));
                }
                expression = appliedHelperCall("AE2Recipes.matterCannon", "event, "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", "
                        + matterCannonWeight, id);
            }
            case CREATE_SEQUENCED_ASSEMBLY -> {
                requireInputs(inputs, 2, 2);
                requirePosition(inputSlots, 0);
                requirePosition(inputSlots, 1);
                if (assemblySteps == null || assemblySteps.isEmpty()) {
                    throw new IllegalArgumentException(PlayerText.tr("序列组装至少需要一个加工步骤。"));
                }
                if (loops < 1) {
                    throw new IllegalArgumentException(PlayerText.tr("循环次数必须是大于 0 的整数。"));
                }
                HoveredIngredient transitional = inputSlots.get(1);
                List<String> sequence = new ArrayList<>();
                for (int i = 0; i < assemblySteps.size(); i++) {
                    SequencedAssemblyStep step = assemblySteps.get(i);
                    SequencedAssemblyStep.Operation operation = step.operation();
                    HoveredIngredient ingredient = step.ingredient();
                    if (operation.ingredientRequired() && ingredient == null) {
                        throw new IllegalArgumentException(PlayerText.tr("请为第 %s 个组装步骤选择输入。", (i + 1)));
                    }
                    if (!operation.ingredientRequired() && ingredient != null) {
                        throw new IllegalArgumentException(PlayerText.tr("第 %s 个步骤不需要额外输入。", (i + 1)));
                    }
                    if (ingredient != null && ingredient.isFluid() != operation.fluidRequired()) {
                        throw new IllegalArgumentException(operation.fluidRequired() ? PlayerText.tr("注液步骤需要选择流体。") : PlayerText.tr("部署步骤需要选择物品。"));
                    }
                    String transition = ingredient(transitional, registryAccess, false);
                    String stepExpression = switch (operation) {
                        case PRESSING -> "event.recipes.create.pressing(" + transition + ", " + transition + ")";
                        case CUTTING -> "event.recipes.create.cutting(" + transition + ", " + transition + ")";
                        case DEPLOYING -> "event.recipes.create.deploying(" + transition + ", [" + transition + ", "
                                + ingredient(ingredient, registryAccess, false) + "])";
                        case FILLING -> "event.recipes.create.filling(" + transition + ", [" + transition + ", "
                                + ingredient(ingredient, registryAccess, true) + "])";
                    };
                    sequence.add(stepExpression);
                }
                expression = "event.recipes.create.sequenced_assembly([" + String.join(", ", formattedOutputs) + "], "
                        + ingredient(inputSlots.get(0), registryAccess, false) + ", [\n    "
                        + String.join(",\n    ", sequence) + "\n])"
                        + ".transitionalItem(" + ingredient(transitional, registryAccess, false) + ")"
                        + ".loops(" + loops + ")";
            }
            case CREATE_COMPACTING, CREATE_MIXING, CREATE_BASIN -> {
                requireInputs(inputs, 1, MAX_BASIN_ITEM_INPUTS + MAX_BASIN_FLUID_INPUTS);
                String method = type == Type.CREATE_COMPACTING
                        ? "event.recipes.create.compacting" : type == Type.CREATE_MIXING
                        ? "event.recipes.create.mixing" : "event.recipes.create.basin";
                expression = method + "(" + outputText + ", [" + joinIngredients(inputs, registryAccess, true) + "])";
                if (heatLevel == 1) expression += ".heated()";
                else if (heatLevel == 2) expression += ".superheated()";
            }
            default -> throw new IllegalArgumentException("Unsupported recipe type: " + type.label());
        }

        if (!id.isEmpty() && !type.name().startsWith("APPLIED_")) {
            expression += ".id('" + escape(id) + "')";
        }
        return expression;
    }

    private static String modernIndustrializationRecipe(Type type, List<HoveredIngredient> inputSlots,
                                                          List<HoveredIngredient> outputSlots,
                                                          double[] outputChances, double[] inputChances,
                                                          String id, int duration, String[] fields,
                                                          RegistryAccess registryAccess) {
        String euValue = fields != null && fields.length > 0 ? fields[0] : "";
        int eu = positiveInteger(euValue, "EU/t");
        if (duration < 1) throw new IllegalArgumentException(PlayerText.tr("加工时间需要大于 0 刻。"));

        boolean hasItemInput = false;
        boolean hasFluidInput = false;
        boolean hasItemOutput = false;
        boolean hasFluidOutput = false;
        for (int index = 0; index < 13; index++) {
            HoveredIngredient input = index < inputSlots.size() ? inputSlots.get(index) : null;
            if (present(input)) {
                if (index < 9) {
                    if (input.isFluid()) throw new IllegalArgumentException(PlayerText.tr("物品输入槽不能放入流体。"));
                    hasItemInput = true;
                } else {
                    if (!input.isFluid()) throw new IllegalArgumentException(PlayerText.tr("流体输入槽只能放入流体。"));
                    hasFluidInput = true;
                }
            }
            HoveredIngredient output = index < outputSlots.size() ? outputSlots.get(index) : null;
            if (present(output)) {
                if (index < 9) {
                    if (output.isFluid()) throw new IllegalArgumentException(PlayerText.tr("物品输出槽不能放入流体。"));
                    hasItemOutput = true;
                } else {
                    if (!output.isFluid()) throw new IllegalArgumentException(PlayerText.tr("流体输出槽只能放入流体。"));
                    hasFluidOutput = true;
                }
            }
        }
        for (int index = 13; index < inputSlots.size(); index++) {
            if (present(inputSlots.get(index))) throw new IllegalArgumentException(PlayerText.tr("MI 配方最多支持 9 个物品输入和 4 个流体输入。"));
        }
        for (int index = 13; index < outputSlots.size(); index++) {
            if (present(outputSlots.get(index))) throw new IllegalArgumentException(PlayerText.tr("MI 配方最多支持 9 个物品输出和 4 个流体输出。"));
        }
        if (hasItemInput && !miSupportsItemInput(type)) throw new IllegalArgumentException(PlayerText.tr("此 MI 配方类型不接受物品输入。"));
        if (hasFluidInput && !miSupportsFluidInput(type)) throw new IllegalArgumentException(PlayerText.tr("此 MI 配方类型不接受流体输入。"));
        if (hasItemOutput && !miSupportsItemOutput(type)) throw new IllegalArgumentException(PlayerText.tr("此 MI 配方类型不接受物品输出。"));
        if (hasFluidOutput && !miSupportsFluidOutput(type)) throw new IllegalArgumentException(PlayerText.tr("此 MI 配方类型不接受流体输出。"));
        if (!hasItemInput && !hasFluidInput) throw new IllegalArgumentException(PlayerText.tr("请至少选择一个物品或流体输入。"));
        if (!hasItemOutput && !hasFluidOutput) throw new IllegalArgumentException(PlayerText.tr("请至少选择一个物品或流体输出。"));

        String[] params = fields == null ? new String[0] : fields;
        StringBuilder code = new StringBuilder("event.recipes.modern_industrialization.")
                .append(type.name().substring(3).toLowerCase(Locale.ROOT)).append("(")
                .append(eu).append(", ").append(duration).append(")");
        for (int index = 0; index < 9; index++) {
            HoveredIngredient value = index < inputSlots.size() ? inputSlots.get(index) : null;
            if (!present(value)) continue;
            double consumeChance = chance(inputChances, index, "物品消耗概率");
            code.append("\n    .itemIn(").append(ingredient(value, registryAccess, true));
            if (consumeChance != 1.0) code.append(", ").append(number(consumeChance));
            code.append(")");
        }
        for (int index = 9; index < 13; index++) {
            HoveredIngredient value = index < inputSlots.size() ? inputSlots.get(index) : null;
            if (!present(value)) continue;
            double consumeChance = chance(inputChances, index, "流体消耗概率");
            var fluid = value.fluidStack();
            var fluidId = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
            if (fluidId == null || fluid.getAmount() <= 0) throw new IllegalArgumentException(PlayerText.tr("请选择有效的输入流体。"));
            code.append("\n    .fluidIn(").append(quoteJs(fluidId.toString())).append(", ").append(fluid.getAmount());
            if (consumeChance != 1.0) code.append(", ").append(number(consumeChance));
            code.append(")");
        }
        for (int index = 0; index < 9; index++) {
            HoveredIngredient value = index < outputSlots.size() ? outputSlots.get(index) : null;
            if (!present(value)) continue;
            double productionChance = chance(outputChances, index, "物品产出概率");
            if (productionChance == 0) throw new IllegalArgumentException(PlayerText.tr("物品产出概率必须大于 0%。"));
            code.append("\n    .itemOut(").append(ingredient(value, registryAccess, true));
            if (productionChance != 1.0) code.append(", ").append(number(productionChance));
            code.append(")");
        }
        for (int index = 9; index < 13; index++) {
            HoveredIngredient value = index < outputSlots.size() ? outputSlots.get(index) : null;
            if (!present(value)) continue;
            double productionChance = chance(outputChances, index, "流体产出概率");
            if (productionChance == 0) throw new IllegalArgumentException(PlayerText.tr("流体产出概率必须大于 0%。"));
            var fluid = value.fluidStack();
            var fluidId = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
            if (fluidId == null || fluid.getAmount() <= 0) throw new IllegalArgumentException(PlayerText.tr("请选择有效的输出流体。"));
            code.append("\n    .fluidOut(").append(quoteJs(fluidId.toString())).append(", ").append(fluid.getAmount());
            if (productionChance != 1.0) code.append(", ").append(number(productionChance));
            code.append(")");
        }

        if (params.length > 1 && !params[1].isBlank()) code.append("\n    .dimension(").append(quoteJs(params[1].trim())).append(")");
        if (params.length > 2 && !params[2].isBlank()) code.append("\n    .biome(").append(quoteJs(params[2].trim())).append(")");
        if (params.length > 3 && !params[3].isBlank()) {
            String tag = params[3].trim();
            if (tag.startsWith("#")) tag = tag.substring(1);
            code.append("\n    .biomeTag(").append(quoteJs(tag)).append(")");
        }
        if (params.length > 4 && !params[4].isBlank()) {
            String block = params[4].trim();
            if (net.minecraft.resources.ResourceLocation.tryParse(block) == null) {
                throw new IllegalArgumentException(PlayerText.tr("相邻方块 ID 无效：%s", block));
            }
            String position = params.length > 5 && !params[5].isBlank() ? params[5].trim() : "below";
            if (!position.equals("below") && !position.equals("behind")) {
                throw new IllegalArgumentException(PlayerText.tr("相邻方块位置仅支持 below 或 behind。"));
            }
            code.append("\n    .adjacentBlock(").append(quoteJs(block)).append(", ")
                    .append(quoteJs(position)).append(")");
        }
        if (!id.isBlank()) code.append("\n    .id(").append(quoteJs(id)).append(")");
        return code.append(";").toString();
    }

    private static int positiveInteger(String value, String label) {
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed < 1) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写大于 0 的整数。", label));
        }
    }

    private static double chance(double[] chances, int index, String label) {
        double value = chances != null && index < chances.length ? chances[index] : 1.0;
        if (!Double.isFinite(value) || value < 0 || value > 1) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要在 0 到 100% 之间。", label));
        }
        return value;
    }

    private static double[] defaultMiInputChances() {
        double[] chances = new double[13];
        java.util.Arrays.fill(chances, 1.0);
        return chances;
    }

    private static String quoteJs(String value) {
        return "'" + escape(value) + "'";
    }

    private static String number(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }

    public static String wrapFragments(List<String> fragments, boolean includeWrapper) {
        List<String> normalized = new ArrayList<>();
        for (String fragment : fragments) {
            if (fragment == null) continue;
            String value = fragment.replace("\r\n", "\n").replace('\r', '\n').strip();
            if (!value.isEmpty()) normalized.add(value);
        }
        String joined = String.join("\n", normalized);
        if (!includeWrapper) return joined;
        if (joined.isEmpty()) return "ServerEvents.recipes(event => {\n})";
        String indented = joined.lines().map(line -> "    " + line)
                .collect(java.util.stream.Collectors.joining("\n"));
        return "ServerEvents.recipes(event => {\n" + indented + "\n})";
    }

    private static String shaped(Type type, String output, List<HoveredIngredient> slots, RegistryAccess registryAccess) {
        int gridSize = type == Type.CREATE_MECHANICAL ? 9 : 3;
        int minX = gridSize;
        int minY = gridSize;
        int maxX = -1;
        int maxY = -1;
        for (int i = 0; i < Math.min(slots.size(), gridSize * gridSize); i++) {
            if (present(slots.get(i))) {
                int x = i % gridSize;
                int y = i / gridSize;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
        }
        if (maxX < 0) {
            throw new IllegalArgumentException(PlayerText.tr("请至少选择一个输入物品。"));
        }

        List<String> rows = new ArrayList<>();
        StringBuilder mapping = new StringBuilder("{");
        String symbols = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!#$%&()*+,-./:;<=>?@[]^_{}~";
        Map<String, Character> keys = new LinkedHashMap<>();
        for (int y = minY; y <= maxY; y++) {
            StringBuilder row = new StringBuilder();
            for (int x = minX; x <= maxX; x++) {
                int index = y * gridSize + x;
                HoveredIngredient stack = index < slots.size() ? slots.get(index) : null;
                if (!present(stack)) {
                    row.append(' ');
                } else {
                    String value = ingredient(stack, registryAccess, false);
                    Character key = keys.get(value);
                    if (key == null) {
                        if (keys.size() >= symbols.length()) {
                            throw new IllegalArgumentException(PlayerText.tr("配方中的不同输入物品过多。"));
                        }
                        key = symbols.charAt(keys.size());
                        keys.put(value, key);
                        mapping.append(" '").append(key).append("': ").append(value).append(",");
                    }
                    row.append(key);
                }
            }
            rows.add("'" + row + "'");
        }
        mapping.append(" }");

        String rowsText = "[" + String.join(", ", rows) + "]";
        if (type == Type.CREATE_MECHANICAL) {
            return "event.recipes.create.mechanical_crafting(" + output + ", " + rowsText + ", " + mapping + ")";
        }
        return "event.shaped(" + output + ", " + rowsText + ", " + mapping + ")";
    }

    private static String joinIngredients(List<HoveredIngredient> items, RegistryAccess registryAccess, boolean preserveCount) {
        return items.stream().map(stack -> ingredient(stack, registryAccess, preserveCount))
                .reduce((a, b) -> a + ", " + b).orElse("");
    }

    private static boolean present(HoveredIngredient ingredient) {
        return ingredient != null && (ingredient.isFluid() || ingredient.isTag() || !ingredient.itemStack().isEmpty());
    }

    private static String ingredient(HoveredIngredient ingredient, RegistryAccess registryAccess, boolean preserveCount) {
        if (ingredient.isFluid()) {
            var stack = ingredient.fluidStack();
            var id = BuiltInRegistries.FLUID.getKey(stack.getFluid());
            if (id == null || stack.getAmount() <= 0) {
                throw new IllegalArgumentException(PlayerText.tr("请选择有效的流体和数量。"));
            }
            return "Fluid.of('" + escape(id.toString()) + "', " + stack.getAmount() + ")";
        }
        if (ingredient.isTag()) {
            return "Ingredient.of('#" + escape(ingredient.itemTag()) + "')";
        }
        ItemStack stack = ingredient.itemStack().copy();
        if (!preserveCount) stack.setCount(1);
        return ItemStackFormatter.format(stack, registryAccess);
    }

    private static void requirePosition(List<HoveredIngredient> inputs, int index) {
        if (index >= inputs.size() || !present(inputs.get(index))) {
            throw new IllegalArgumentException(PlayerText.tr("请按顺序填满所有必需的输入槽。"));
        }
    }

    private static void requireSlotKinds(List<HoveredIngredient> slots, int itemSlots, int fluidSlots, String label) {
        for (int i = 0; i < slots.size(); i++) {
            HoveredIngredient value = slots.get(i);
            if (!present(value)) continue;
            if (i >= itemSlots + fluidSlots || (i < itemSlots) == value.isFluid()) {
                throw new IllegalArgumentException(PlayerText.tr("请将物品和流体放入对应的%s槽。", (label.equals("input") ? PlayerText.tr("输入") : PlayerText.tr("输出"))));
            }
        }
    }

    private static void requireInputs(List<HoveredIngredient> inputs, int minimum, int maximum) {
        if (inputs.size() < minimum || inputs.size() > maximum) {
            throw new IllegalArgumentException(PlayerText.tr("该配方需要 %s%s 个输入槽。", minimum, (minimum == maximum ? "" : "–" + maximum)));
        }
    }

    private static void requireOutputs(List<HoveredIngredient> outputs, int minimum, int maximum) {
        if (outputs.size() < minimum || outputs.size() > maximum) {
            throw new IllegalArgumentException(PlayerText.tr("该配方需要 %s%s 个物品输出槽。", minimum, (minimum == maximum ? "" : "–" + maximum)));
        }
    }

    private static String pneumaticCraftRecipe(Type type, List<HoveredIngredient> inputSlots,
                                               List<HoveredIngredient> outputSlots, String recipeId,
                                               String[] fields, RegistryAccess registryAccess) {
        String expression;
        switch (type) {
            case PNEUMATIC_PRESSURE_CHAMBER -> {
                List<HoveredIngredient> inputs = presentIngredients(inputSlots);
                List<HoveredIngredient> outputs = presentIngredients(outputSlots);
                requirePneumaticItemInputs(inputs, 1, 9);
                requirePneumaticItemOutputs(outputs, 1, 9);
                String pressure = pneumaticNumber(fields, 0, "压力", "2.5", -1, 20);
                expression = "event.recipes.pneumaticcraft.pressure_chamber(["
                        + pneumaticItemOutputs(outputs, registryAccess) + "], ["
                        + pneumaticSizedInputs(inputs) + "], " + pressure + ")";
            }
            case PNEUMATIC_EXPLOSION_CRAFTING -> {
                HoveredIngredient input = pneumaticRequired(inputSlots, 0, false, "爆炸合成输入");
                List<HoveredIngredient> outputs = presentIngredients(outputSlots);
                requirePneumaticItemOutputs(outputs, 1, 9);
                String loss = pneumaticNumber(fields, 1, "损耗率", "20", 0, 99);
                expression = "event.recipes.pneumaticcraft.explosion_crafting(["
                        + pneumaticItemOutputs(outputs, registryAccess) + "], "
                        + pneumaticSizedInput(input) + ", " + loss + ")";
            }
            case PNEUMATIC_ASSEMBLY_DRILL, PNEUMATIC_ASSEMBLY_LASER -> {
                HoveredIngredient input = pneumaticRequired(inputSlots, 0, false, "装配输入");
                HoveredIngredient output = pneumaticRequired(outputSlots, 0, false, "装配输出");
                String method = type == Type.PNEUMATIC_ASSEMBLY_DRILL ? "assembly_drill" : "assembly_laser";
                String program = type == Type.PNEUMATIC_ASSEMBLY_DRILL ? "drill" : "laser";
                expression = "event.recipes.pneumaticcraft." + method + "("
                        + ingredient(output, registryAccess, true) + ", "
                        + pneumaticSizedInput(input) + ", '" + program + "')";
            }
            case PNEUMATIC_FLUID_MIXER -> {
                HoveredIngredient first = pneumaticRequired(inputSlots, 0, true, "流体混合输入 1");
                HoveredIngredient second = pneumaticRequired(inputSlots, 1, true, "流体混合输入 2");
                HoveredIngredient itemOutput = pneumaticRequired(outputSlots, 0, false, "流体混合物品输出");
                HoveredIngredient fluidOutput = pneumaticOptional(outputSlots, 1, true, "流体混合流体输出");
                String pressure = pneumaticNumber(fields, 0, "压力", "2.0", -1, 20);
                String time = pneumaticNumber(fields, 2, "加工时间", "300", 1, Integer.MAX_VALUE);
                expression = "event.recipes.pneumaticcraft.fluid_mixer("
                        + pneumaticFluidInput(first) + ", " + pneumaticFluidInput(second) + ", "
                        + pneumaticOptionalFluidOutput(fluidOutput) + ", "
                        + pneumaticItemOutputObject(itemOutput) + ", "
                        + pressure + ", " + time + ")";
            }
            case PNEUMATIC_REFINERY -> {
                HoveredIngredient input = pneumaticRequired(inputSlots, 0, true, "精炼厂流体输入");
                List<HoveredIngredient> outputs = presentIngredients(outputSlots);
                if (outputs.size() < 2 || outputs.size() > 4 || outputs.stream().anyMatch(value -> !value.isFluid())) {
                    throw new IllegalArgumentException(PlayerText.tr("精炼厂需要 2 至 4 个流体输出。"));
                }
                expression = "event.recipes.pneumaticcraft.refinery(" + pneumaticFluidInput(input)
                        + ", [" + pneumaticFluidOutputs(outputs) + "])";
                String min = pneumaticOptionalNumber(fields, 3, "最低温度", 0, Integer.MAX_VALUE);
                String max = pneumaticOptionalNumber(fields, 4, "最高温度", 0, Integer.MAX_VALUE);
                if (min != null && max != null && Double.parseDouble(min) >= Double.parseDouble(max)) {
                    throw new IllegalArgumentException(PlayerText.tr("精炼温度下限必须小于上限。"));
                }
                if (min != null) expression += ".minTemp(" + min + ")";
                if (max != null) expression += ".maxTemp(" + max + ")";
            }
            case PNEUMATIC_THERMO_PLANT -> {
                HoveredIngredient fluidInput = pneumaticOptional(inputSlots, 0, true, "热力加工厂流体输入");
                HoveredIngredient itemInput = pneumaticOptional(inputSlots, 1, false, "热力加工厂物品输入");
                HoveredIngredient fluidOutput = pneumaticOptional(outputSlots, 0, true, "热力加工厂流体输出");
                HoveredIngredient itemOutput = pneumaticOptional(outputSlots, 1, false, "热力加工厂物品输出");
                if (fluidInput == null && itemInput == null) throw new IllegalArgumentException(PlayerText.tr("热力加工厂至少需要一种输入。"));
                if (fluidOutput == null && itemOutput == null) throw new IllegalArgumentException(PlayerText.tr("热力加工厂至少需要一种输出。"));
                List<String> parameters = new ArrayList<>();
                String temperatureMin = pneumaticOptionalNumber(fields, 3, "最低温度", 0, Integer.MAX_VALUE);
                String temperatureMax = pneumaticOptionalNumber(fields, 4, "最高温度", 0, Integer.MAX_VALUE);
                if (temperatureMin != null && temperatureMax != null
                        && Double.parseDouble(temperatureMin) >= Double.parseDouble(temperatureMax)) {
                    throw new IllegalArgumentException(PlayerText.tr("热力加工温度下限必须小于上限。"));
                }
                if (temperatureMin != null || temperatureMax != null) {
                    List<String> bounds = new ArrayList<>();
                    if (temperatureMin != null) bounds.add("min: " + temperatureMin);
                    if (temperatureMax != null) bounds.add("max: " + temperatureMax);
                    parameters.add("temperature: { " + String.join(", ", bounds) + " }");
                }
                addPneumaticObjectNumber(parameters, fields, 0, "pressure", "压力", -1.0, 20.0);
                addPneumaticObjectNumber(parameters, fields, 6, "speed", "速度", 0, Double.MAX_VALUE);
                addPneumaticObjectNumber(parameters, fields, 7, "air_use_multiplier", "空气消耗倍率", 0, Double.MAX_VALUE);
                String exothermic = pneumaticOptionalBoolean(fields, 8, "放热");
                if (exothermic != null) parameters.add("exothermic: " + exothermic);
                List<String> inputProperties = new ArrayList<>();
                if (fluidInput != null) inputProperties.add("fluid: " + pneumaticFluidInput(fluidInput));
                inputProperties.add("item: " + (itemInput == null ? "[]" : "[" + pneumaticSizedInput(itemInput) + "]"));
                List<String> outputProperties = new ArrayList<>();
                if (fluidOutput != null) outputProperties.add("fluid_output: " + pneumaticFluidOutput(fluidOutput));
                if (itemOutput != null) outputProperties.add("item_output: " + pneumaticItemOutputObject(itemOutput));
                String inputs = "inputs: { " + String.join(", ", inputProperties) + " }";
                String outputs = "outputs: { " + String.join(", ", outputProperties) + " }";
                expression = "event.recipes.pneumaticcraft.thermo_plant({ " + inputs + ", " + outputs
                        + (parameters.isEmpty() ? "" : ", " + String.join(", ", parameters)) + " })";
            }
            case PNEUMATIC_HEAT_FRAME_COOLING -> {
                boolean fluidInput = pneumaticBoolean(fields, 22, "热框冷却输入类型");
                HoveredIngredient input = pneumaticRequired(inputSlots, 0, fluidInput,
                        fluidInput ? "热框冷却流体输入" : "热框冷却物品输入");
                HoveredIngredient output = pneumaticRequired(outputSlots, 0, false, "热框冷却物品输出");
                String temperature = pneumaticNumber(fields, 5, "冷却温度", "273", 0, Integer.MAX_VALUE);
                String inputValue = fluidInput
                        ? "{ fluid: { amount: " + input.fluidStack().getAmount() + ", id: "
                                + quoteJs(pneumaticFluidId(input)) + " } }"
                        : ingredient(input, registryAccess, false);
                expression = "event.recipes.pneumaticcraft.heat_frame_cooling({ input: " + inputValue
                        + ", temperature: " + temperature + ", output: "
                        + pneumaticItemOutputObject(output) + " })";
            }
            case PNEUMATIC_AMADRON -> {
                HoveredIngredient input = pneumaticRequired(inputSlots, 0,
                        pneumaticBoolean(fields, 22, "交易输入类型"), "阿玛德隆交易输入");
                HoveredIngredient output = pneumaticRequired(outputSlots, 0,
                        pneumaticBoolean(fields, 23, "交易输出类型"), "阿玛德隆交易输出");
                String offer = pneumaticText(fields, 9);
                if (offer.isBlank()) offer = "kubejs_hand_copy:amadron/" + pneumaticOfferPart(input) + "_to_" + pneumaticOfferPart(output);
                if (net.minecraft.resources.ResourceLocation.tryParse(offer) == null) {
                    throw new IllegalArgumentException(PlayerText.tr("阿玛德隆 offer_id 需要是有效 ID，例如 kubejs_hand_copy:emerald_to_diesel。"));
                }
                List<String> trade = new ArrayList<>();
                trade.add("offer_id: " + quoteJs(offer));
                trade.add("input: { resource: " + pneumaticTradeResource(input) + " }");
                trade.add("output: { resource: " + pneumaticTradeResource(output) + " }");
                addPneumaticObjectInteger(trade, fields, 10, "level", "交易等级", 0, Integer.MAX_VALUE);
                addPneumaticObjectBoolean(trade, fields, 11, "static", "固定交易");
                addPneumaticObjectBoolean(trade, fields, 12, "villager_trade", "村民交易");
                addPneumaticObjectInteger(trade, fields, 13, "maxStock", "最大库存", 0, Integer.MAX_VALUE);
                addPneumaticObjectInteger(trade, fields, 14, "inStock", "当前库存", 0, Integer.MAX_VALUE);
                expression = "event.recipes.pneumaticcraft.amadron({ " + String.join(", ", trade) + " })";
            }
            case PNEUMATIC_FUEL_QUALITY -> {
                HoveredIngredient input = pneumaticRequired(inputSlots, 0, true, "燃料流体");
                String air = pneumaticNumber(fields, 15, "每桶产气量", "500000", 1, Long.MAX_VALUE);
                String burnRate = pneumaticOptionalNumber(fields, 16, "燃烧速率", 0, Double.MAX_VALUE);
                expression = "event.recipes.pneumaticcraft.fuel_quality({ fluid: "
                        + quoteJs(pneumaticFluidId(input)) + " }, " + air
                        + (burnRate == null ? "" : ", " + burnRate) + ")";
            }
            case PNEUMATIC_HEAT_PROPERTIES -> {
                HoveredIngredient block = pneumaticRequired(inputSlots, 0, false, "热源方块");
                if (!(block.itemStack().getItem() instanceof BlockItem blockItem)) {
                    throw new IllegalArgumentException(PlayerText.tr("热源属性输入必须是方块物品。"));
                }
                var blockId = BuiltInRegistries.BLOCK.getKey(blockItem.getBlock());
                if (blockId == null) throw new IllegalArgumentException(PlayerText.tr("无法读取所选方块 ID。"));
                List<String> properties = new ArrayList<>();
                properties.add("block: " + quoteJs(blockId.toString()));
                properties.add("temperature: " + pneumaticNumber(fields, 5, "方块温度", "900", 0, Integer.MAX_VALUE));
                addPneumaticObjectNumber(properties, fields, 17, "thermalResistance", "热阻", 0, Double.MAX_VALUE);
                addPneumaticObjectNumber(properties, fields, 18, "heatCapacity", "热容量", 0, Double.MAX_VALUE);
                addPneumaticRawObject(properties, fields, 19, "transforms", "转换方块");
                addPneumaticRawObject(properties, fields, 20, "predicates", "方块状态谓词");
                String description = pneumaticText(fields, 21);
                if (!description.isBlank()) properties.add("description: " + quoteJs(description));
                expression = "event.recipes.pneumaticcraft.heat_properties({ " + String.join(", ", properties) + " })";
            }
            default -> throw new IllegalArgumentException(PlayerText.tr("不支持的 PneumaticCraft 配方类型：%s", type));
        }
        if (!recipeId.isBlank()) expression += ".id(" + quoteJs(recipeId) + ")";
        return expression + ";";
    }

    private static List<HoveredIngredient> presentIngredients(List<HoveredIngredient> slots) {
        return slots.stream().filter(RecipeSnippetGenerator::present).toList();
    }

    private static void requirePneumaticItemInputs(List<HoveredIngredient> inputs, int min, int max) {
        if (inputs.size() < min || inputs.size() > max || inputs.stream().anyMatch(HoveredIngredient::isFluid)) {
            throw new IllegalArgumentException(PlayerText.tr("该配方需要 %s 至 %s 个物品输入。", min, max));
        }
    }

    private static void requirePneumaticItemOutputs(List<HoveredIngredient> outputs, int min, int max) {
        if (outputs.size() < min || outputs.size() > max || outputs.stream().anyMatch(HoveredIngredient::isFluid)) {
            throw new IllegalArgumentException(PlayerText.tr("该配方需要 %s 至 %s 个物品输出。", min, max));
        }
    }

    private static HoveredIngredient pneumaticOptional(List<HoveredIngredient> slots, int index,
                                                        boolean fluid, String label) {
        HoveredIngredient value = index < slots.size() ? slots.get(index) : null;
        if (!present(value)) return null;
        if (value.isFluid() != fluid) throw new IllegalArgumentException(label + (fluid ? "需要流体。" : "需要物品。"));
        return value;
    }

    private static HoveredIngredient pneumaticRequired(List<HoveredIngredient> slots, int index,
                                                        boolean fluid, String label) {
        HoveredIngredient value = pneumaticOptional(slots, index, fluid, label);
        if (value == null) throw new IllegalArgumentException(PlayerText.tr("请选择%s。", label));
        return value;
    }

    private static String pneumaticSizedInputs(List<HoveredIngredient> inputs) {
        return inputs.stream().map(RecipeSnippetGenerator::pneumaticSizedInput)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String pneumaticSizedInput(HoveredIngredient input) {
        if (input == null || input.isFluid()) throw new IllegalArgumentException(PlayerText.tr("PneumaticCraft 此输入需要物品。"));
        ItemStack stack = input.itemStack();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) throw new IllegalArgumentException(PlayerText.tr("请选择有效物品。"));
        return "{ count: " + stack.getCount() + ", item: " + quoteJs(id.toString()) + " }";
    }

    private static String pneumaticItemOutputs(List<HoveredIngredient> outputs, RegistryAccess registryAccess) {
        return outputs.stream().map(output -> ingredient(output, registryAccess, true))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String pneumaticItemOutputObject(HoveredIngredient output) {
        if (output == null || output.isFluid()) throw new IllegalArgumentException(PlayerText.tr("PneumaticCraft 此输出需要物品。"));
        ItemStack stack = output.itemStack();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) throw new IllegalArgumentException(PlayerText.tr("请选择有效物品输出。"));
        return "{ count: " + stack.getCount() + ", id: " + quoteJs(id.toString()) + " }";
    }

    private static String pneumaticFluidInput(HoveredIngredient input) {
        if (input == null || !input.isFluid()) throw new IllegalArgumentException(PlayerText.tr("请选择有效的流体输入。"));
        return "{ amount: " + input.fluidStack().getAmount() + ", fluid: "
                + quoteJs(pneumaticFluidId(input)) + " }";
    }

    private static String pneumaticFluidOutput(HoveredIngredient output) {
        if (output == null || !output.isFluid()) throw new IllegalArgumentException(PlayerText.tr("请选择有效的流体输出。"));
        return "{ amount: " + output.fluidStack().getAmount() + ", id: "
                + quoteJs(pneumaticFluidId(output)) + " }";
    }

    private static String pneumaticOptionalFluidOutput(HoveredIngredient output) {
        return output == null ? "{}" : pneumaticFluidOutput(output);
    }

    private static String pneumaticFluidOutputs(List<HoveredIngredient> outputs) {
        return outputs.stream().map(RecipeSnippetGenerator::pneumaticFluidOutput)
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String pneumaticFluidId(HoveredIngredient ingredient) {
        var id = BuiltInRegistries.FLUID.getKey(ingredient.fluidStack().getFluid());
        if (id == null || ingredient.fluidStack().getAmount() <= 0) throw new IllegalArgumentException(PlayerText.tr("请选择有效流体和数量。"));
        return id.toString();
    }

    private static String pneumaticTradeResource(HoveredIngredient value) {
        if (value.isFluid()) {
            return "{ id: " + quoteJs(pneumaticFluidId(value)) + ", amount: " + value.fluidStack().getAmount() + " }";
        }
        ItemStack stack = value.itemStack();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) throw new IllegalArgumentException(PlayerText.tr("请选择有效交易物品。"));
        return "{ id: " + quoteJs(id.toString()) + ", count: " + stack.getCount() + " }";
    }

    private static String pneumaticOfferPart(HoveredIngredient value) {
        String id = value.isFluid() ? pneumaticFluidId(value) : BuiltInRegistries.ITEM.getKey(value.itemStack().getItem()).toString();
        return id.replace(':', '_').replace('/', '_').replace('.', '_');
    }

    private static String pneumaticText(String[] fields, int index) {
        return index >= 0 && index < fields.length && fields[index] != null ? fields[index].trim() : "";
    }

    private static String pneumaticNumber(String[] fields, int index, String label, String fallback,
                                          double min, double max) {
        String raw = pneumaticText(fields, index);
        if (raw.isBlank()) raw = fallback;
        try {
            double number = Double.parseDouble(raw);
            if (!Double.isFinite(number) || number < min || number > max) throw new NumberFormatException();
            return raw;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 %s 到 %s 之间的数字。", label, min, max));
        }
    }

    private static String pneumaticOptionalNumber(String[] fields, int index, String label, double min, double max) {
        String raw = pneumaticText(fields, index);
        if (raw.isBlank()) return null;
        try {
            double number = Double.parseDouble(raw);
            if (!Double.isFinite(number) || number < min || number > max) throw new NumberFormatException();
            return raw;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 %s 以上的数字。", label, min));
        }
    }

    private static String pneumaticOptionalBoolean(String[] fields, int index, String label) {
        String value = pneumaticText(fields, index);
        if (value.isBlank()) return null;
        if (!value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false")) {
            throw new IllegalArgumentException(PlayerText.tr("%s只能填写 true 或 false。", label));
        }
        return value.toLowerCase(Locale.ROOT);
    }

    private static boolean pneumaticBoolean(String[] fields, int index, String label) {
        String value = pneumaticOptionalBoolean(fields, index, label);
        return "true".equals(value);
    }

    private static void addPneumaticObjectNumber(List<String> fields, String[] values, int index,
                                                  String key, String label, double min, double max) {
        String value = pneumaticOptionalNumber(values, index, label, min, max);
        if (value != null) fields.add(key + ": " + value);
    }

    private static void addPneumaticObjectInteger(List<String> fields, String[] values, int index,
                                                   String key, String label, int min, int max) {
        String value = pneumaticOptionalNumber(values, index, label, min, max);
        if (value == null) return;
        if (Double.parseDouble(value) != Math.floor(Double.parseDouble(value))) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写整数。", label));
        }
        fields.add(key + ": " + value);
    }

    private static void addPneumaticObjectBoolean(List<String> fields, String[] values, int index,
                                                   String key, String label) {
        String value = pneumaticOptionalBoolean(values, index, label);
        if (value != null) fields.add(key + ": " + value);
    }

    private static void addPneumaticRawObject(List<String> fields, String[] values, int index,
                                               String key, String label) {
        String raw = pneumaticText(values, index);
        if (raw.isBlank()) return;
        if (!raw.startsWith("{") || !raw.endsWith("}")) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 JavaScript 对象，例如 { cold: 'minecraft:ice' }。", label));
        }
        fields.add(key + ": " + raw);
    }

    public static boolean isImmersiveEngineering(Type type) {
        return switch (type) {
            case IE_ALLOY, IE_ARC_FURNACE, IE_BLAST_FURNACE_FUEL, IE_BLAST_FURNACE,
                    IE_BLUEPRINT, IE_BOTTLING_MACHINE, IE_CLOCHE, IE_COKE_OVEN,
                    IE_CRUSHER, IE_FERMENTER, IE_FERTILIZER, IE_GENERATOR_FUEL,
                    IE_METAL_PRESS, IE_MINERAL_MIX, IE_MIXER, IE_REFINERY,
                    IE_SAWMILL, IE_SQUEEZER -> true;
            default -> false;
        };
    }

    public static boolean isModernIndustrialization(Type type) {
        return type.name().startsWith("MI_");
    }

    public static boolean isPneumaticCraft(Type type) {
        return type.name().startsWith("PNEUMATIC_");
    }

    public static boolean miSupportsItemInput(Type type) {
        if (MiAddRecipeCompatibility.supports(type)) return true;
        return switch (type) {
            case MI_ASSEMBLER, MI_CENTRIFUGE, MI_CHEMICAL_REACTOR, MI_COMPRESSOR,
                    MI_CUTTING_MACHINE, MI_ELECTROLYZER, MI_FURNACE, MI_MACERATOR,
                    MI_MIXER, MI_PACKER, MI_POLARIZER, MI_UNPACKER, MI_WIREMILL,
                    MI_BLAST_FURNACE, MI_COKE_OVEN, MI_HEAT_EXCHANGER,
                    MI_IMPLOSION_COMPRESSOR, MI_OIL_DRILLING_RIG, MI_QUARRY,
                    MI_VACUUM_FREEZER -> true;
            default -> false;
        };
    }

    public static boolean miSupportsFluidInput(Type type) {
        if (MiAddRecipeCompatibility.supports(type)) return true;
        return switch (type) {
            case MI_ASSEMBLER, MI_CENTRIFUGE, MI_CHEMICAL_REACTOR, MI_CUTTING_MACHINE,
                    MI_DISTILLERY, MI_ELECTROLYZER, MI_MIXER, MI_BLAST_FURNACE,
                    MI_DISTILLATION_TOWER, MI_FUSION_REACTOR, MI_HEAT_EXCHANGER,
                    MI_PRESSURIZER, MI_VACUUM_FREEZER -> true;
            default -> false;
        };
    }

    public static boolean miSupportsItemOutput(Type type) {
        if (MiAddRecipeCompatibility.supports(type)) return true;
        return switch (type) {
            case MI_ASSEMBLER, MI_CENTRIFUGE, MI_CHEMICAL_REACTOR, MI_COMPRESSOR,
                    MI_CUTTING_MACHINE, MI_ELECTROLYZER, MI_FURNACE, MI_MACERATOR,
                    MI_MIXER, MI_PACKER, MI_POLARIZER, MI_UNPACKER, MI_WIREMILL,
                    MI_BLAST_FURNACE, MI_COKE_OVEN, MI_HEAT_EXCHANGER,
                    MI_IMPLOSION_COMPRESSOR, MI_QUARRY, MI_VACUUM_FREEZER -> true;
            default -> false;
        };
    }

    public static boolean miSupportsFluidOutput(Type type) {
        if (MiAddRecipeCompatibility.supports(type)) return true;
        return switch (type) {
            case MI_CENTRIFUGE, MI_CHEMICAL_REACTOR, MI_DISTILLERY, MI_ELECTROLYZER,
                    MI_MIXER, MI_BLAST_FURNACE, MI_COKE_OVEN, MI_DISTILLATION_TOWER,
                    MI_FUSION_REACTOR, MI_HEAT_EXCHANGER, MI_OIL_DRILLING_RIG,
                    MI_PRESSURIZER, MI_VACUUM_FREEZER -> true;
            default -> false;
        };
    }

    public static boolean ieOutputChance(Type type, int index) {
        return switch (type) {
            case IE_ARC_FURNACE -> index >= 5 && index < 9;
            case IE_CLOCHE -> index >= 0 && index < 6;
            case IE_CRUSHER -> index >= 1 && index < 5;
            default -> false;
        };
    }

    public static boolean ieInputChance(Type type, int index) {
        return type == Type.IE_MINERAL_MIX && index >= 0 && index < 12;
    }

    public static boolean ieFluidSlot(boolean output, Type type, int index) {
        if (output) {
            return switch (type) {
                case IE_FERMENTER, IE_SQUEEZER -> index == 1;
                case IE_MIXER, IE_REFINERY -> index == 0;
                default -> false;
            };
        }
        return switch (type) {
            case IE_BOTTLING_MACHINE -> index == 4;
            case IE_CLOCHE -> index == 2;
            case IE_GENERATOR_FUEL -> index >= 0 && index < 4;
            case IE_MIXER -> index == 0;
            case IE_REFINERY -> index == 0 || index == 2;
            default -> false;
        };
    }

    private static int ieInputLimit(Type type) {
        return switch (type) {
            case IE_ALLOY, IE_METAL_PRESS -> 2;
            case IE_ARC_FURNACE -> 7;
            case IE_BLUEPRINT -> 9;
            case IE_BOTTLING_MACHINE -> 5;
            case IE_CLOCHE -> 3;
            case IE_MINERAL_MIX -> 12;
            case IE_GENERATOR_FUEL -> 4;
            case IE_MIXER -> 7;
            case IE_REFINERY -> 3;
            default -> 1;
        };
    }

    private static int ieOutputLimit(Type type) {
        return switch (type) {
            case IE_ARC_FURNACE -> 9;
            case IE_BOTTLING_MACHINE -> 4;
            case IE_CLOCHE -> 6;
            case IE_CRUSHER -> 5;
            case IE_FERMENTER, IE_SQUEEZER -> 2;
            case IE_BLAST_FURNACE -> 2;
            case IE_SAWMILL -> 10;
            case IE_BLAST_FURNACE_FUEL, IE_FERTILIZER, IE_GENERATOR_FUEL, IE_MINERAL_MIX -> 0;
            default -> 1;
        };
    }

    private static void validateIeSlotKinds(Type type, List<HoveredIngredient> inputs,
                                            List<HoveredIngredient> outputs) {
        for (int index = 0; index < inputs.size(); index++) {
            HoveredIngredient value = inputs.get(index);
            if (!present(value)) continue;
            if (index >= ieInputLimit(type)) throw new IllegalArgumentException(PlayerText.tr("输入槽超出此 IE 配方类型的范围。"));
            if (ieFluidSlot(false, type, index) != value.isFluid()) {
                throw new IllegalArgumentException(ieFluidSlot(false, type, index) ? PlayerText.tr("请在标记为流体的输入槽中选择流体。") : PlayerText.tr("此输入槽需要物品。"));
            }
        }
        for (int index = 0; index < outputs.size(); index++) {
            HoveredIngredient value = outputs.get(index);
            if (!present(value)) continue;
            if (index >= ieOutputLimit(type)) throw new IllegalArgumentException(PlayerText.tr("输出槽超出此 IE 配方类型的范围。"));
            if (ieFluidSlot(true, type, index) != value.isFluid()) {
                throw new IllegalArgumentException(ieFluidSlot(true, type, index) ? PlayerText.tr("请在标记为流体的输出槽中选择流体。") : PlayerText.tr("此输出槽需要物品。"));
            }
        }
    }

    private static HoveredIngredient slot(List<HoveredIngredient> slots, int index) {
        return index >= 0 && index < slots.size() ? slots.get(index) : null;
    }

    private static HoveredIngredient ieRequiredItem(List<HoveredIngredient> slots, int index, String label) {
        requirePosition(slots, index);
        HoveredIngredient value = slots.get(index);
        if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("%s需要选择物品。", label));
        return value;
    }

    private static HoveredIngredient ieRequiredFluid(List<HoveredIngredient> slots, int index, String label) {
        requirePosition(slots, index);
        HoveredIngredient value = slots.get(index);
        if (!value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("%s需要选择流体。", label));
        return value;
    }

    private static String ieTagOutput(HoveredIngredient value, RegistryAccess registryAccess) {
        if (value == null || value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("IE 物品输出槽需要选择物品。"));
        return "TagOutputJS.ofItemStack(" + ingredient(value, registryAccess, true) + ")";
    }

    private static String ieSizedInput(HoveredIngredient value, RegistryAccess registryAccess) {
        if (value == null || value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("IE 输入槽需要选择物品。"));
        return "IngredientWithSizeJS.ofItemStack(" + ingredient(value, registryAccess, true) + ")";
    }

    private static String iePlainInput(HoveredIngredient value, RegistryAccess registryAccess) {
        if (value == null || value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("IE 输入槽需要选择物品。"));
        return "Ingredient.of(" + ingredient(value, registryAccess, false) + ")";
    }

    private static List<String> ieTagOutputs(List<HoveredIngredient> slots, int start, int end,
                                             RegistryAccess registryAccess) {
        List<String> result = new ArrayList<>();
        for (int index = start; index < Math.min(end, slots.size()); index++) {
            HoveredIngredient value = slots.get(index);
            if (present(value)) result.add(ieTagOutput(value, registryAccess));
        }
        return result;
    }

    private static List<String> ieWeightedOutputs(List<HoveredIngredient> slots, int start, int end,
                                                  double[] chances, RegistryAccess registryAccess) {
        List<String> result = new ArrayList<>();
        for (int index = start; index < Math.min(end, slots.size()); index++) {
            HoveredIngredient value = slots.get(index);
            if (!present(value)) continue;
            double chance = chances != null && index < chances.length ? chances[index] : 1.0;
            result.add("StackWithChanceJS.of(" + ingredient(value, registryAccess, true) + ", " + chance + ")");
        }
        return result;
    }

    private static List<String> ieSizedInputs(List<HoveredIngredient> slots, int start, int end,
                                              RegistryAccess registryAccess) {
        List<String> result = new ArrayList<>();
        for (int index = start; index < Math.min(end, slots.size()); index++) {
            HoveredIngredient value = slots.get(index);
            if (present(value)) result.add(ieSizedInput(value, registryAccess));
        }
        return result;
    }

    private static List<String> ieWeightedInputs(List<HoveredIngredient> slots, int start, int end,
                                                  double[] chances, RegistryAccess registryAccess) {
        List<String> result = new ArrayList<>();
        for (int index = start; index < Math.min(end, slots.size()); index++) {
            HoveredIngredient value = slots.get(index);
            if (!present(value)) continue;
            double chance = chances != null && index < chances.length ? chances[index] : 1.0;
            result.add("StackWithChanceJS.of(" + ingredient(value, registryAccess, true) + ", " + chance + ")");
        }
        return result;
    }

    private static List<String> ieFluidIds(List<HoveredIngredient> slots, int start, int end) {
        List<String> result = new ArrayList<>();
        for (int index = start; index < Math.min(end, slots.size()); index++) {
            HoveredIngredient value = slots.get(index);
            if (!present(value)) continue;
            if (!value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此输入槽需要流体。"));
            var id = BuiltInRegistries.FLUID.getKey(value.fluidStack().getFluid());
            if (id == null) throw new IllegalArgumentException(PlayerText.tr("请选择有效流体。"));
            result.add("'" + escape(id.toString()) + "'");
        }
        return result;
    }

    private static int ieInteger(String[] fields, int index, String label, int min, int max) {
        try {
            int value = Integer.parseInt(ieText(fields, index, label));
            if (value < min || value > max) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 %s 到 %s 之间的整数。", label, min, max));
        }
    }

    private static double ieDecimal(String[] fields, int index, String label, double min, double max) {
        try {
            double value = Double.parseDouble(ieText(fields, index, label));
            if (!Double.isFinite(value) || value < min || value > max) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 %s 到 %s 之间的数字。", label, min, max));
        }
    }

    private static String ieText(String[] fields, int index, String label) {
        String value = ieOptionalText(fields, index).trim();
        if (value.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写%s。", label));
        return value;
    }

    private static String ieOptionalText(String[] fields, int index) {
        return index >= 0 && index < fields.length && fields[index] != null ? fields[index] : "";
    }

    private static List<String> ieCsvIds(String raw, String label) {
        List<String> result = new ArrayList<>();
        for (String value : raw.split(",")) {
            String id = value.trim();
            if (id.isEmpty()) continue;
            if (id.startsWith("#")) id = id.substring(1);
            if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException(PlayerText.tr("%s需要使用逗号分隔的有效 ID，例如 minecraft:is_overworld。", label));
            }
            result.add(id);
        }
        return result;
    }

    private static boolean isLycheePostType(Type type) {
        return switch (type) {
            case LYCHEE_BLOCK_CLICKING, LYCHEE_BLOCK_CRUSHING, LYCHEE_BLOCK_EXPLODING,
                    LYCHEE_BLOCK_INTERACTING, LYCHEE_DRIPSTONE_DRIPPING, LYCHEE_ITEM_BURNING,
                    LYCHEE_ITEM_EXPLODING, LYCHEE_ITEM_INSIDE, LYCHEE_LIGHTNING_CHANNELING,
                    LYCHEE_RANDOM_BLOCK_TICKING -> true;
            default -> false;
        };
    }

    private static String lycheeSizedIngredient(HoveredIngredient value, RegistryAccess registryAccess) {
        if (value == null || value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("此输入需要选择物品。"));
        if (value.isTag()) {
            return "SizedIngredientWrapper.of('#" + escape(value.itemTag()) + "', "
                    + Math.max(1, value.itemStack().getCount()) + ")";
        }
        // LycheeJS' String overload parses the stack count from the KubeJS item literal.
        // Its SizedIngredientWrapper.of(String, int) overload ignores the second argument.
        return "SizedIngredientWrapper.of(" + ItemStackFormatter.format(value.itemStack(), registryAccess) + ")";
    }

    private static String lycheeSizedIngredients(List<HoveredIngredient> inputs, RegistryAccess registryAccess) {
        return inputs.stream().map(input -> lycheeSizedIngredient(input, registryAccess))
                .reduce((left, right) -> left + ", " + right).orElse("");
    }

    private static String lycheePosts(List<HoveredIngredient> slots, double[] chances,
                                      RegistryAccess registryAccess) {
        List<String> posts = new ArrayList<>();
        for (int index = 0; index < slots.size(); index++) {
            HoveredIngredient output = slots.get(index);
            if (!present(output)) continue;
            if (output.isFluid()) throw new IllegalArgumentException(PlayerText.tr("后置掉落操作只支持物品输出。"));
            double chance = chances != null && index < chances.length ? chances[index] : 1.0;
            String builder = "PostBuilder.create()";
            if (chance < 1.0) builder += ".withChance(" + chance + ")";
            posts.add(builder + ".dropItem(" + ingredient(output, registryAccess, true) + ")");
        }
        if (posts.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请至少选择一个后置掉落物。"));
        return "[" + String.join(", ", posts) + "]";
    }

    private static String lycheeBlock(String[] fields, int index, String label) {
        return lycheeBlock(fields, index, label, null);
    }

    private static String lycheeBlock(String[] fields, int index, String label, String fallback) {
        String value = index < fields.length && fields[index] != null ? fields[index].trim() : "";
        if (value.isBlank()) {
            if (fallback != null) return fallback;
            throw new IllegalArgumentException(PlayerText.tr("请填写%s，例如 minecraft:water。", label));
        }
        return "BlockPredicateWrapper.block('" + escape(value) + "')";
    }

    private static String eidolonWorktable(String output, List<HoveredIngredient> slots,
                                           RegistryAccess registryAccess) {
        if (slots.size() < 13) throw new IllegalArgumentException(PlayerText.tr("魔力工作台输入槽不足。"));
        Map<String, Character> symbols = new LinkedHashMap<>();
        List<String> keyEntries = new ArrayList<>();
        String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int index = 0; index < 13; index++) {
            HoveredIngredient value = slots.get(index);
            if (!present(value)) continue;
            if (value.isFluid()) throw new IllegalArgumentException(PlayerText.tr("魔力工作台只支持物品输入。"));
            String expression = ingredient(value, registryAccess, false);
            if (!symbols.containsKey(expression)) {
                if (symbols.size() >= alphabet.length()) throw new IllegalArgumentException(PlayerText.tr("输入物品种类过多。"));
                char symbol = alphabet.charAt(symbols.size());
                symbols.put(expression, symbol);
                keyEntries.add(symbol + ": " + expression);
            }
        }

        boolean hasCore = false;
        List<String> pattern = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            StringBuilder line = new StringBuilder(3);
            for (int column = 0; column < 3; column++) {
                HoveredIngredient value = slots.get(row * 3 + column);
                if (present(value)) {
                    hasCore = true;
                    line.append(symbols.get(ingredient(value, registryAccess, false)));
                } else {
                    line.append(' ');
                }
            }
            pattern.add("'" + line + "'");
        }
        if (!hasCore) throw new IllegalArgumentException(PlayerText.tr("魔力工作台的 3×3 主配方至少需要一个物品。"));

        StringBuilder reagents = new StringBuilder(4);
        int lastReagent = -1;
        for (int index = 0; index < 4; index++) {
            if (present(slots.get(9 + index))) lastReagent = index;
        }
        if (lastReagent < 0) throw new IllegalArgumentException(PlayerText.tr("至少选择一个工作台试剂（最多 4 个）。"));
        for (int index = 0; index <= lastReagent; index++) {
            HoveredIngredient value = slots.get(9 + index);
            reagents.append(present(value) ? symbols.get(ingredient(value, registryAccess, false)) : ' ');
        }

        String key = "{ " + String.join(", ", keyEntries) + " }";
        return "event.recipes.eidolon_repraised.worktable(" + output + ", ["
                + String.join(", ", pattern) + "], ['" + reagents + "'], " + key + ")";
    }

    private static String eidolonList(List<HoveredIngredient> slots, int start, int end,
                                      RegistryAccess registryAccess) {
        List<HoveredIngredient> values = slots.subList(start, Math.min(end, slots.size())).stream()
                .filter(RecipeSnippetGenerator::present).toList();
        return "[" + joinIngredients(values, registryAccess, false) + "]";
    }

    private static String eidolonValue(String[] fields, int index, String label) {
        String value = index < fields.length && fields[index] != null ? fields[index].trim() : "";
        if (value.isEmpty()) throw new IllegalArgumentException(PlayerText.tr("请填写%s。", label));
        return value;
    }

    private static String eidolonText(String[] fields, int index, String label) {
        return eidolonValue(fields, index, label);
    }

    private static String eidolonHealth(String[] fields) {
        String value = fields.length > 0 && fields[0] != null ? fields[0].trim() : "0";
        if (value.isEmpty()) value = "0";
        try {
            float health = Float.parseFloat(value);
            if (!Float.isFinite(health) || health < 0) throw new NumberFormatException();
            return Float.toString(health);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("生命值要求需要填写大于或等于 0 的数字。"));
        }
    }

    private static int eidolonInt(String[] fields, int index, String label, int min, int max) {
        String value = index < fields.length && fields[index] != null ? fields[index].trim() : "";
        try {
            int amount = Integer.parseInt(value);
            if (amount < min || amount > max) throw new NumberFormatException();
            return amount;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 %s 到 %s 之间的整数。", label, min, max));
        }
    }

    private static long lycheeAmount(String[] fields, int index, String label) {
        String value = index < fields.length && fields[index] != null ? fields[index].trim() : "";
        long amount;
        try {
            amount = Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 0 到 2147483647 之间的整数。", label));
        }
        if (amount < 0 || amount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写 0 到 2147483647 之间的整数。", label));
        }
        return amount;
    }

    private static String mekChemicalStack(String[] fields, int idIndex, int amountIndex, String label) {
        String id = mekChemicalId(fields, idIndex, label);
        long amount = mekAmount(fields, amountIndex, label + "数量");
        return "'" + amount + "x " + escape(id) + "'";
    }

    private static String mekChemicalId(String[] fields, int index, String label) {
        String id = mekValue(fields, index, label).trim();
        if (!id.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+")) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写有效的化学品 ID，例如 mekanism:oxygen。", label));
        }
        return id;
    }

    private static long mekAmount(String[] fields, int index, String label) {
        long amount;
        try {
            amount = Long.parseLong(mekValue(fields, index, label).trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(PlayerText.tr("%s需要填写大于 0 的整数。 ", label));
        }
        if (amount < 1) throw new IllegalArgumentException(PlayerText.tr("%s需要大于 0。", label));
        return amount;
    }

    private static String mekValue(String[] fields, int index, String label) {
        String value = index < fields.length && fields[index] != null ? fields[index] : "";
        if (value.isBlank()) throw new IllegalArgumentException(PlayerText.tr("请填写%s。", label));
        return value;
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("'", "\\'");
    }

    private static String appliedHelperCall(String helper, String arguments, String id) {
        String call = helper + "(" + arguments;
        if (id != null && !id.isBlank()) {
            call += ", '" + escape(id.trim()) + "'";
        }
        return call + ")";
    }
}
