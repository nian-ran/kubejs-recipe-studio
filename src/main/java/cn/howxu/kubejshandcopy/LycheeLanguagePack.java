package cn.howxu.kubejshandcopy;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

public final class LycheeLanguagePack {
    private LycheeLanguagePack() {
    }

    public static void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;

        event.addPackFinders(
                ResourceLocation.fromNamespaceAndPath(KubeJSHandCopy.MOD_ID,
                        "resourcepacks/lychee_language_patch"),
                PackType.CLIENT_RESOURCES,
                Component.translatable("pack.kubejs_hand_copy.lychee_language_patch"),
                PackSource.BUILT_IN,
                true,
                Pack.Position.TOP);
    }
}
