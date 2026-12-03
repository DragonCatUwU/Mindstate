package com.mindstate;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseaseState;
import com.mindstate.disease.DiseaseTicker;
import java.util.Arrays;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 调试命令：/mindstate get|set 以及病情模拟 status|diagnose|treat|reset|dayskip。
 *
 * <p>医生诊断与疗程都先用命令模拟（用户拍板的口径），等医生 NPC/量表 GUI 做好后再替换。
 */
public final class MindCommands {
    private static final SimpleCommandExceptionType UNKNOWN_ATTRIBUTE =
            new SimpleCommandExceptionType(Component.translatable("command.mindstate.unknown"));
    private static final SimpleCommandExceptionType UNKNOWN_DISEASE =
            new SimpleCommandExceptionType(Component.translatable("command.mindstate.unknown_disease"));

    private MindCommands() {}

    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("mindstate")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("get").executes(MindCommands::get))
                .then(Commands.literal("set")
                        .then(Commands.argument("attribute", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        Arrays.stream(MindAttribute.values()).map(MindAttribute::id).toList(), builder))
                                .then(Commands.argument("value", FloatArgumentType.floatArg(-100.0F, 100.0F))
                                        .executes(context -> set(context,
                                                StringArgumentType.getString(context, "attribute"),
                                                FloatArgumentType.getFloat(context, "value"))))))
                .then(Commands.literal("status").executes(MindCommands::status))
                .then(Commands.literal("diagnose")
                        .then(Commands.literal("gad").executes(MindCommands::diagnoseGad)))
                .then(Commands.literal("treat")
                        .then(Commands.literal("gad")
                                .then(Commands.argument("days", IntegerArgumentType.integer(1, 90))
                                        .executes(context -> treatGad(context,
                                                IntegerArgumentType.getInteger(context, "days"))))))
                .then(Commands.literal("reset")
                        .then(Commands.literal("gad").executes(MindCommands::resetGad)))
                .then(Commands.literal("dayskip")
                        .then(Commands.argument("days", IntegerArgumentType.integer(1, 3650))
                                .executes(context -> dayskip(context,
                                        IntegerArgumentType.getInteger(context, "days"))))));
    }

    private static int get(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MindData data = player.getData(MindAttachments.MIND);
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.get",
                percent(MindAttribute.MOOD, data),
                percent(MindAttribute.ANXIETY, data),
                percent(MindAttribute.ENERGY, data),
                percent(MindAttribute.SLEEP, data)), false);

        int factors = MindSimulator.factors(player);
        MutableComponent factorText = Component.empty();
        boolean first = true;
        for (MindFactor factor : MindFactor.values()) {
            if ((factors & factor.bit()) == 0) {
                continue;
            }
            if (!first) {
                factorText.append(Component.literal(" / ").withStyle(ChatFormatting.DARK_GRAY));
            }
            factorText.append(Component.translatable(factor.translationKey()));
            first = false;
        }
        if (first) {
            factorText = Component.translatable("hud.mindstate.none").withStyle(ChatFormatting.GRAY);
        }
        Component factorsLine = factorText;
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.factors", factorsLine), false);
        return sendDiseaseStatus(context, player);
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return sendDiseaseStatus(context, context.getSource().getPlayerOrException());
    }

    private static int sendDiseaseStatus(CommandContext<CommandSourceStack> context, ServerPlayer player) {
        DiseaseState state = DiseaseTicker.state(player);
        Component phase = Component.translatable(state.phase().translationKey())
                .withStyle(phaseFormatting(state));
        Component diagnosed = Component.translatable(
                state.diagnosed() ? "hud.mindstate.diagnosed" : "hud.mindstate.undiagnosed")
                .withStyle(state.diagnosed() ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        Component load = Component.literal(Math.round(state.load()) + "%")
                .withStyle(state.load() >= DiseaseTicker.ACUTE_THRESHOLD
                        ? ChatFormatting.RED : ChatFormatting.AQUA);
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.status",
                Component.translatable(DiseaseId.GAD.translationKey()),
                load, phase, diagnosed), false);
        Component progress = Component.translatable("command.mindstate.status.diagnosis",
                        Component.literal(Integer.toString(state.highLoadDays())),
                        Component.literal(Integer.toString(DiseaseTicker.DIAGNOSIS_DAYS)))
                .withStyle(ChatFormatting.GRAY);
        context.getSource().sendSuccess(() -> progress, false);
        return 1;
    }

    private static int diagnoseGad(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        DiseaseTicker.diagnose(player);
        MindNetwork.sendDisease(player, DiseaseTicker.state(player));
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.diagnose"), false);
        return 1;
    }

    private static int treatGad(CommandContext<CommandSourceStack> context, int days) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        DiseaseTicker.treat(player, days);
        DiseaseState state = DiseaseTicker.state(player);
        MindNetwork.sendDisease(player, state);
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.treat",
                Component.literal(Integer.toString(days)),
                Component.literal(Math.round(state.load()) + "%").withStyle(ChatFormatting.AQUA)), false);
        return 1;
    }

    private static int resetGad(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        DiseaseTicker.reset(player);
        MindNetwork.sendDisease(player, DiseaseTicker.state(player));
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.reset"), false);
        return 1;
    }

    private static int dayskip(CommandContext<CommandSourceStack> context, int days) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        DiseaseTicker.skipDays(player, days);
        DiseaseState state = DiseaseTicker.state(player);
        MindNetwork.sendDisease(player, state);
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.dayskip",
                Component.literal(Integer.toString(days)),
                Component.translatable(state.phase().translationKey()).withStyle(phaseFormatting(state))), false);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> context, String attributeId, float value)
            throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        MindAttribute attribute = MindAttribute.byId(attributeId);
        if (attribute == null) {
            throw UNKNOWN_ATTRIBUTE.create();
        }

        MindData updated = player.getData(MindAttachments.MIND).with(attribute, attribute.clamp(value));
        player.setData(MindAttachments.MIND, updated);
        MindNetwork.send(player, updated);

        int percent = Math.round(attribute.percent(updated.get(attribute)));
        context.getSource().sendSuccess(() -> Component.translatable("command.mindstate.set",
                Component.translatable(attribute.translationKey()),
                Component.literal(percent + "%").withStyle(ChatFormatting.AQUA)), false);
        return 1;
    }

    private static Component percent(MindAttribute attribute, MindData data) {
        int percent = Math.round(attribute.percent(data.get(attribute)));
        ChatFormatting color = attribute.inHealthyBand(data.get(attribute))
                ? ChatFormatting.AQUA : ChatFormatting.RED;
        return Component.literal(percent + "%").withStyle(color);
    }

    private static ChatFormatting phaseFormatting(DiseaseState state) {
        return switch (state.phase()) {
            case PRODROMAL -> ChatFormatting.YELLOW;
            case ACUTE -> state.load() >= DiseaseTicker.SEVERE_THRESHOLD
                    ? ChatFormatting.DARK_RED : ChatFormatting.RED;
            case CONSOLIDATION -> ChatFormatting.GOLD;
            case MAINTENANCE -> ChatFormatting.AQUA;
            case REMISSION -> ChatFormatting.GREEN;
            case SUSCEPTIBLE -> ChatFormatting.GRAY;
        };
    }
}
