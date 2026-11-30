package cn.howxu.kubejshandcopy;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = KubeJSHandCopy.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientKeyRegistration {
    public static final KeyMapping OPEN_SELECTOR = new KeyMapping(
            "key.kubejs_hand_copy.open",
            KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_I,
            "key.categories.kubejs_hand_copy"
    );
    public static final KeyMapping OPEN_RECIPE_CREATOR = new KeyMapping(
            "key.kubejs_hand_copy.recipe_creator",
            KeyConflictContext.UNIVERSAL,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            "key.categories.kubejs_hand_copy"
    );

    private ClientKeyRegistration() {
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_SELECTOR);
        event.register(OPEN_RECIPE_CREATOR);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FloatingMenuEvents::render);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::mousePressed);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::mouseDragged);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::mouseReleased);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::mouseScrolled);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, FloatingMenuEvents::jeiBookmarkKeyPressed);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::keyPressed);
        NeoForge.EVENT_BUS.addListener(FloatingMenuEvents::charTyped);
        NeoForge.EVENT_BUS.addListener(ClientTickHandler::clientTick);
    }
}
