package com.mindstate.client;

import com.mindstate.Mindstate;
import com.mindstate.SyncMindPayload;
import com.mindstate.disease.SyncDiseasePayload;
import com.mindstate.symptom.SyncSymptomPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** 客户端初始化：HUD 层、背包界面叠层、同步 payload 的客户端处理器。只在客户端加载。 */
public final class MindClient {
    private static final ResourceLocation LAYER_ID =
            ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, "mind_hud");

    private MindClient() {}

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(MindClient::onRegisterGuiLayers);
        modEventBus.addListener(MindClient::onRegisterClientPayloadHandlers);
        // 背包界面属于 Screen 范畴，不会经过 GUI 层，单独在 Screen 渲染后补画。
        NeoForge.EVENT_BUS.addListener(MindClient::onScreenRender);
        NeoForge.EVENT_BUS.addListener(ClientSymptoms::onCamera);
        NeoForge.EVENT_BUS.addListener(ClientSymptoms::onFov);
        NeoForge.EVENT_BUS.addListener(ClientSymptoms::onClientTick);
        VentClient.init();
    }

    private static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        // 排在快捷栏之上：底部中央是快捷栏，属性条贴在屏幕左下角。
        event.registerAbove(VanillaGuiLayers.HOTBAR, LAYER_ID, new MindHudLayer());
    }

    private static void onRegisterClientPayloadHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(SyncMindPayload.TYPE, (payload, context) -> ClientMind.accept(payload));
        event.register(SyncDiseasePayload.TYPE, (payload, context) -> ClientMind.accept(payload));
        event.register(SyncSymptomPayload.TYPE, (payload, context) -> ClientMind.accept(payload));
    }

    private static void onScreenRender(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return;
        }
        MindHudRenderer.renderWithTooltip(event.getGuiGraphics(), minecraft,
                event.getMouseX(), event.getMouseY(), screen.width, screen.height);
    }
}
