package cn.howxu.kubejshandcopy;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(KubeJSHandCopy.MOD_ID)
public final class KubeJSHandCopy {
    public static final String MOD_ID = "kubejs_hand_copy";

    public KubeJSHandCopy(IEventBus modEventBus) {
        modEventBus.addListener(LycheeLanguagePack::addPack);
    }
}
