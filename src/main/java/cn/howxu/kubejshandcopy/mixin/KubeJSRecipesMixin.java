package cn.howxu.kubejshandcopy.mixin;

import cn.howxu.kubejshandcopy.KubeJSRecipeOrigins;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.recipe.RecipesKubeEvent", remap = false)
public abstract class KubeJSRecipesMixin {
    @Inject(method = "post", at = @At("HEAD"), remap = false, require = 0)
    private void kubejs_hand_copy$beginOrigins(@Coerce Object manager, Map<?, ?> recipeJson, CallbackInfo callback) {
        if (manager instanceof RecipeManager recipeManager) KubeJSRecipeOrigins.begin(recipeManager, recipeJson);
    }

    @Inject(method = "post", at = @At("TAIL"), remap = false, require = 0)
    private void kubejs_hand_copy$captureOrigins(@Coerce Object manager, Map<?, ?> recipeJson, CallbackInfo callback) {
        if (manager instanceof RecipeManager recipeManager) KubeJSRecipeOrigins.capture(recipeManager, this, recipeJson);
    }
}
