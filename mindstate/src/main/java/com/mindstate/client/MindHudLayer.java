package com.mindstate.client;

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
        // 背包界面自己在面板左侧画一份（带悬停提示），这里不再重复。
        if (minecraft.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) {
            return;
        }
        MindHudRenderer.renderBars(graphics, minecraft);
    }
}
