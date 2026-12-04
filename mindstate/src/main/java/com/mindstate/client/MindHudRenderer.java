package com.mindstate.client;

import com.mindstate.MindAttribute;
import com.mindstate.MindExplainer;
import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseasePhase;
import com.mindstate.symptom.Symptom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.network.chat.Component;

/**
 * 四属性 HUD 的绘制逻辑：游戏内 HUD 与背包界面共用同一套行渲染，位置由调用方决定。
 *
 * <p>背包界面有鼠标指针，支持悬停 + Shift 查看影响因素。工具提示必须在这里直接绘制：
 * {@code GuiGraphics} 是每帧新建的（GameRenderer 里 new），在 ScreenEvent 里用
 * setTooltipForNextFrame 排队的 tooltip 会随该帧的 GuiGraphics 一起丢弃。
 */
public final class MindHudRenderer {
    static final int ROW_HEIGHT = 11;
    static final int BAR_WIDTH = 52;
    static final int BAR_HEIGHT = 5;
    static final int MARGIN = 8;
    static final int LABEL_WIDTH = 30;
    static final int PERCENT_WIDTH = 26;
    static final int BLOCK_WIDTH = LABEL_WIDTH + BAR_WIDTH + PERCENT_WIDTH;

    static final int PANEL_WIDTH = 176;
    static final int PANEL_HEIGHT = 166;

    private static final int TEXT_NORMAL = 0xFFE0E0E0;
    private static final int TEXT_WARNING = 0xFFFF5252;
    private static final int BAR_BACKGROUND = 0x60000000;
    private static final int HEALTHY_BAND = 0x66FFFFFF;

    /** 背包界面的属性条布局；onPanel 为 false 表示屏幕太窄、退回到底部 HUD 位置。 */
    record Layout(int x, int baseY, boolean onPanel) {}

    private MindHudRenderer() {}

    static int topY(int guiHeight) {
        int rows = MindAttribute.values().length;
        return Math.max(4, guiHeight - MARGIN - rows * ROW_HEIGHT);
    }

    static Layout inventoryLayout(int screenWidth, int screenHeight) {
        int leftPos = (screenWidth - PANEL_WIDTH) / 2;
        int x = leftPos - BLOCK_WIDTH - 8;
        if (x < 4) {
            return new Layout(MARGIN, topY(screenHeight), false);
        }
        int baseY = (screenHeight - PANEL_HEIGHT) / 2 + (PANEL_HEIGHT - MindAttribute.values().length * ROW_HEIGHT) / 2;
        return new Layout(x, baseY, true);
    }

    /** 游戏内 HUD：屏幕左下角。 */
    public static void renderBars(GuiGraphics graphics, Minecraft minecraft) {
        renderBarsAt(graphics, minecraft, MARGIN, topY(graphics.guiHeight()));
    }

    /** 背包界面：属性条放在背包面板左侧，悬停 + Shift 直接绘制工具提示。 */
    public static void renderWithTooltip(GuiGraphics graphics, Minecraft minecraft,
                                         int mouseX, int mouseY, int screenWidth, int screenHeight) {
        Layout layout = inventoryLayout(screenWidth, screenHeight);
        renderBarsAt(graphics, minecraft, layout.x(), layout.baseY());

        MindAttribute hovered = hovered(mouseX, mouseY, layout);
        if (hovered == null) {
            return;
        }
        List<Component> lines = buildTooltip(hovered, Screen.hasShiftDown());
        List<ClientTooltipComponent> components = new ArrayList<>(lines.size());
        for (Component line : lines) {
            components.add(new ClientTextTooltip(line.getVisualOrderText()));
        }
        graphics.renderTooltip(minecraft.font, components, mouseX, mouseY,
                DefaultTooltipPositioner.INSTANCE, null);
    }

    static MindAttribute hovered(double mouseX, double mouseY, Layout layout) {
        if (mouseX < layout.x() || mouseX > layout.x() + BLOCK_WIDTH) {
            return null;
        }
        for (MindAttribute attribute : MindAttribute.values()) {
            int y = layout.baseY() + attribute.ordinal() * ROW_HEIGHT;
            if (mouseY >= y && mouseY < y + ROW_HEIGHT) {
                return attribute;
            }
        }
        return null;
    }

    private static void renderBarsAt(GuiGraphics graphics, Minecraft minecraft, int x, int baseY) {
        renderDiseaseBadge(graphics, minecraft, x, baseY);
        MindAttribute[] attributes = MindAttribute.values();
        for (int i = 0; i < attributes.length; i++) {
            renderRow(graphics, minecraft, attributes[i], x, baseY + i * ROW_HEIGHT);
        }
    }

    /** 首行上方的病情徽标；每病一行，未患病时不占位。 */
    private static void renderDiseaseBadge(GuiGraphics graphics, Minecraft minecraft, int x, int baseY) {
        int index = 0;
        for (Map.Entry<DiseaseId, ClientMind.ClientDisease> entry : ClientMind.diseases().entrySet()) {
            ClientMind.ClientDisease disease = entry.getValue();
            if (disease.phase() == DiseasePhase.SUSCEPTIBLE) {
                continue;
            }
            Component badge = Component.translatable("hud.mindstate.badge",
                    Component.translatable(entry.getKey().translationKey()),
                    Component.literal(Math.round(disease.load()) + "%"),
                    Component.translatable(disease.phase().translationKey()));
            int y = baseY - (index + 1) * 10 - 2;
            graphics.drawString(minecraft.font, badge, x, y, diseaseColor(disease.phase()), true);
            index++;
        }
    }

    private static void renderRow(GuiGraphics graphics, Minecraft minecraft, MindAttribute attribute, int x, int y) {
        float value = ClientMind.get(attribute);
        boolean healthy = attribute.inHealthyBand(value);

        graphics.drawString(minecraft.font, Component.translatable(attribute.translationKey()),
                x, y, TEXT_NORMAL, true);

        int barX = x + LABEL_WIDTH;
        int barY = y + 3;
        graphics.fill(barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, BAR_BACKGROUND);

        int bandStart = barX + Math.round(BAR_WIDTH * attribute.percent(attribute.healthyMin()) / 100.0F);
        int bandEnd = barX + Math.round(BAR_WIDTH * attribute.percent(attribute.healthyMax()) / 100.0F);
        graphics.fill(bandStart, barY + BAR_HEIGHT - 1, bandEnd, barY + BAR_HEIGHT, HEALTHY_BAND);

        int fillWidth = Math.round(BAR_WIDTH * attribute.percent(value) / 100.0F);
        graphics.fill(barX, barY, barX + fillWidth, barY + BAR_HEIGHT,
                healthy ? attribute.color() : TEXT_WARNING);

        String percentText = Math.round(attribute.percent(value)) + "%";
        graphics.drawString(minecraft.font, percentText, barX + BAR_WIDTH + 6, y,
                healthy ? TEXT_NORMAL : TEXT_WARNING, true);
    }

    private static List<Component> buildTooltip(MindAttribute attribute, boolean shiftDown) {
        List<Component> lines = new ArrayList<>();
        float value = ClientMind.get(attribute);
        int percent = Math.round(attribute.percent(value));

        lines.add(Component.empty()
                .append(Component.translatable(attribute.translationKey()).withStyle(ChatFormatting.WHITE))
                .append(Component.literal("  " + percent + "%")
                        .withStyle(attribute.inHealthyBand(value) ? ChatFormatting.GRAY : ChatFormatting.RED)));

        boolean anyDisease = false;
        for (Map.Entry<DiseaseId, ClientMind.ClientDisease> entry : ClientMind.diseases().entrySet()) {
            ClientMind.ClientDisease disease = entry.getValue();
            if (disease.phase() == DiseasePhase.SUSCEPTIBLE) {
                continue;
            }
            if (!anyDisease) {
                lines.add(Component.translatable("hud.mindstate.disease").withStyle(ChatFormatting.GOLD));
                anyDisease = true;
            }
            lines.add(Component.translatable("hud.mindstate.disease_line",
                            Component.translatable(entry.getKey().translationKey()),
                            Component.literal(Math.round(disease.load()) + "%"),
                            Component.translatable(disease.phase().translationKey()))
                    .withStyle(diseaseFormatting(disease.phase())));
            lines.add(Component.translatable(disease.diagnosed()
                            ? "hud.mindstate.diagnosed" : "hud.mindstate.undiagnosed")
                    .withStyle(disease.diagnosed() ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }

        if (!shiftDown) {
            lines.add(Component.translatable("hud.mindstate.hint").withStyle(ChatFormatting.DARK_GRAY));
            return lines;
        }

        int symptomMask = ClientMind.symptomMask();
        if (symptomMask != 0) {
            lines.add(Component.translatable("hud.mindstate.symptoms").withStyle(ChatFormatting.GOLD));
            for (Symptom symptom : Symptom.values()) {
                if ((symptomMask & symptom.bit()) != 0) {
                    lines.add(Component.literal("- ").withStyle(ChatFormatting.RED)
                            .append(Component.translatable(symptom.translationKey()).withStyle(ChatFormatting.RED)));
                }
            }
        }

        MindExplainer.Explanation explanation =
                MindExplainer.explain(attribute, ClientMind.data(), ClientMind.factors());
        if (explanation.isEmpty()) {
            lines.add(Component.translatable("hud.mindstate.stable").withStyle(ChatFormatting.GRAY));
        } else {
            if (!explanation.environment().isEmpty()) {
                lines.add(Component.translatable("hud.mindstate.environment").withStyle(ChatFormatting.GOLD));
                for (MindExplainer.Reason reason : explanation.environment()) {
                    lines.add(reasonLine(reason));
                }
            }
            if (!explanation.coupling().isEmpty()) {
                lines.add(Component.translatable("hud.mindstate.coupling").withStyle(ChatFormatting.GOLD));
                for (MindExplainer.Reason reason : explanation.coupling()) {
                    lines.add(reasonLine(reason));
                }
            }
        }

        lines.add(Component.translatable("hud.mindstate.soon").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static Component reasonLine(MindExplainer.Reason reason) {
        ChatFormatting color = reason.rising() ? ChatFormatting.GREEN : ChatFormatting.RED;
        return Component.literal("  " + (reason.rising() ? "+ " : "- "))
                .withStyle(color)
                .append(reason.text());
    }

    private static ChatFormatting diseaseFormatting(DiseasePhase phase) {
        return switch (phase) {
            case PRODROMAL -> ChatFormatting.YELLOW;
            case ACUTE -> ChatFormatting.RED;
            case CONSOLIDATION -> ChatFormatting.GOLD;
            case MAINTENANCE -> ChatFormatting.AQUA;
            case REMISSION -> ChatFormatting.GREEN;
            case SUSCEPTIBLE -> ChatFormatting.GRAY;
        };
    }

    private static int diseaseColor(DiseasePhase phase) {
        return switch (phase) {
            case PRODROMAL -> 0xFFFFD54F;
            case ACUTE -> 0xFFFF5252;
            case CONSOLIDATION -> 0xFFFFB74D;
            case MAINTENANCE -> 0xFF4FC3F7;
            case REMISSION -> 0xFF81C784;
            case SUSCEPTIBLE -> TEXT_NORMAL;
        };
    }
}
