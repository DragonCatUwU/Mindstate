package com.mindstate.client;

import com.mindstate.symptom.Symptom;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.gui.GuiLayer;

/** 游戏内 HUD 层：左下角四条百分比属性条（无鼠标指针，不显示工具提示）。 */
public final class MindHudLayer implements GuiLayer {
    @Override
    public void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.options.hideGui) {
            return;
        }
        // 绝望感：压暗画面并加重上下暗角（低饱和观感，不做自伤相关表现）。
        if (ClientMind.hasSymptom(Symptom.DESPAIR)) {
            int width = graphics.guiWidth();
            int height = graphics.guiHeight();
            graphics.fill(0, 0, width, height, 0x2A0A0C12);
            int edge = height / 3;
            graphics.fill(0, 0, width, edge, 0x33101018);
            graphics.fill(0, height - edge, width, height, 0x33101018);
        }
        // 背包界面自己在面板左侧画一份（带悬停提示），这里不再重复。
        if (minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
            return;
        }
        MindHudRenderer.renderBars(graphics, minecraft);
    }
}
