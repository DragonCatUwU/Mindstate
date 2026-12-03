package com.mindstate.client;

import com.mindstate.VentHandler;
import com.mindstate.VentPayload;
import com.mindstate.symptom.Symptom;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 客户端：潜行 + 按住右键 2 秒触发释放动作。
 *
 * <p>按住期间取消原版交互（不砍方块、不点火），只做动作与音效；真正的数值结算在服务端。
 */
public final class VentClient {
    private static final int HOLD_TICKS = 40;

    private static int holdTicks = 0;
    private static boolean sentThisHold = false;

    private VentClient() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(VentClient::onInteractionKey);
        NeoForge.EVENT_BUS.addListener(VentClient::onClientTick);
    }

    private static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!event.isUseItem() || minecraft.player == null) {
            return;
        }
        if (!minecraft.player.isCrouching()) {
            return;
        }
        if (!VentHandler.isVentItem(minecraft.player.getMainHandItem())) {
            return;
        }
        // 只有解离发作时这个动作才生效；否则照常交互。
        if (!ClientMind.hasSymptom(Symptom.DISSOCIATION)) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.screen != null) {
            holdTicks = 0;
            return;
        }
        boolean holding = minecraft.player.isCrouching()
                && minecraft.options.keyUse.isDown()
                && VentHandler.isVentItem(minecraft.player.getMainHandItem());
        if (!holding) {
            holdTicks = 0;
            sentThisHold = false;
            return;
        }
        if (!ClientMind.hasSymptom(Symptom.DISSOCIATION)) {
            holdTicks = 0;
            if (!sentThisHold) {
                sentThisHold = true;
                minecraft.player.displayClientMessage(Component.translatable("vent.mindstate.locked"), true);
            }
            return;
        }
        holdTicks++;
        if (holdTicks >= HOLD_TICKS && !sentThisHold) {
            sentThisHold = true;
            ClientPacketDistributor.sendToServer(VentPayload.INSTANCE);
        }
    }
}
