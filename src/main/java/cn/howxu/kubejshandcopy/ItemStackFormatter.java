package cn.howxu.kubejshandcopy;

import com.mojang.serialization.DynamicOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.Tag;

import java.lang.reflect.Method;

public final class ItemStackFormatter {
    private ItemStackFormatter() {
    }

    public static String format(ItemStack stack, RegistryAccess registryAccess) {
        try {
            Method method = ItemStack.class.getMethod("kjs$toItemString0", DynamicOps.class);
            Object result = method.invoke(stack, registryAccess.createSerializationContext(NbtOps.INSTANCE));
            if (result instanceof String formatted && !formatted.isBlank()) {
                return formatted;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (stack.getCount() == 1) {
            return "Item.of('" + id + "')";
        }
        return "Item.of('" + id + "', " + stack.getCount() + ")";
    }
}
