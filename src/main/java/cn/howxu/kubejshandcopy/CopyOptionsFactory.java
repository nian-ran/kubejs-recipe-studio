package cn.howxu.kubejshandcopy;

import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class CopyOptionsFactory {
    private static final int GREEN = 0xFF55FF55;
    private static final int YELLOW = 0xFFFFFF55;
    private static final int AQUA = 0xFF55FFFF;
    private static final int LIGHT_PURPLE = 0xFFFF55FF;

    private CopyOptionsFactory() {
    }

    public static List<CopyOption> create(HoveredIngredient ingredient, RegistryAccess registryAccess) {
        List<CopyOption> options = new ArrayList<>();
        if (ingredient.isFluid()) {
            addFluidOptions(options, ingredient.fluidStack(), registryAccess);
            return options;
        }

        ItemStack stack = ingredient.itemStack();
        if (stack.isEmpty()) {
            return options;
        }

        Registry<Item> itemRegistry = registryAccess.registry(Registries.ITEM).orElseThrow();
        Registry<Block> blockRegistry = registryAccess.registry(Registries.BLOCK).orElseThrow();
        Registry<CreativeModeTab> tabRegistry = registryAccess.registry(Registries.CREATIVE_MODE_TAB).orElseThrow();

        options.add(CopyOption.value("Item ID", ItemStackFormatter.format(stack, registryAccess), GREEN));

        for (TagKey<Item> tag : stack.getItemHolder().tags().toList()) {
            int size = tagSize(itemRegistry, tag);
            options.add(CopyOption.value("Item Tag [" + size + " items]", "'#" + tag.location() + "'", YELLOW));
        }

        ResourceLocation itemId = itemRegistry.getKey(stack.getItem());
        if (itemId != null) {
            String namespace = itemId.getNamespace();
            options.add(CopyOption.value("Mod [" + countNamespace(itemRegistry, namespace) + " items]", "'@" + namespace + "'", AQUA));
        }

        for (CreativeModeTab tab : tabRegistry) {
            if (!tab.contains(stack)) {
                continue;
            }
            ResourceLocation tabId = tabRegistry.getKey(tab);
            if (tabId == null) {
                continue;
            }
            String label = tab.getDisplayName().getString()
                    + " [" + tab.getDisplayItems().size() + "/" + tab.getSearchTabDisplayItems().size()
                    + " items in tab / search tab]";
            options.add(CopyOption.value(label, "'%" + tabId + "'", LIGHT_PURPLE));
        }

        if (stack.getItem() instanceof BlockItem blockItem) {
            options.add(CopyOption.section("Held block:"));
            Block block = blockItem.getBlock();
            ResourceLocation blockId = blockRegistry.getKey(block);
            if (blockId != null) {
                options.add(CopyOption.value("Block ID", "'" + blockId + "'", GREEN));
            }
            for (TagKey<Block> tag : block.builtInRegistryHolder().tags().toList()) {
                int size = tagSize(blockRegistry, tag);
                options.add(CopyOption.value("Block Tag [" + size + " items]", "'#" + tag.location() + "'", YELLOW));
            }
        }

        Optional<FluidStack> contained = FluidUtil.getFluidContained(stack);
        if (contained.isPresent() && !contained.get().isEmpty()) {
            options.add(CopyOption.section("Held fluid:"));
            addFluidOptions(options, contained.get(), registryAccess);
        }

        return options;
    }

    private static void addFluidOptions(List<CopyOption> options, FluidStack fluidStack, RegistryAccess registryAccess) {
        if (fluidStack.isEmpty()) {
            return;
        }
        Registry<Fluid> fluidRegistry = registryAccess.registry(Registries.FLUID).orElseThrow();
        Fluid fluid = fluidStack.getFluid();
        ResourceLocation id = fluidRegistry.getKey(fluid);
        if (id != null) {
            options.add(CopyOption.value("Fluid ID", id.toString(), GREEN));
        }
        for (TagKey<Fluid> tag : fluid.builtInRegistryHolder().tags().toList()) {
            int size = tagSize(fluidRegistry, tag);
            options.add(CopyOption.value("Fluid Tag [" + size + " items]", "'#" + tag.location() + "'", YELLOW));
        }
    }

    private static <T> int tagSize(Registry<T> registry, TagKey<T> tag) {
        return registry.getTag(tag).map(HolderSet::size).orElse(0);
    }

    private static int countNamespace(Registry<Item> registry, String namespace) {
        int count = 0;
        for (Item item : registry) {
            ResourceLocation id = registry.getKey(item);
            if (id != null && id.getNamespace().equals(namespace)) {
                count++;
            }
        }
        return count;
    }
}
