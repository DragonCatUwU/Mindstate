package com.mindstate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseaseTicker;
import com.mindstate.symptom.Symptom;
import com.mindstate.symptom.SymptomManager;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 服务端：释放动作的校验与结算。
 *
 * <p>玩家潜行 + 按住右键 2 秒触发：挥砍 / 使用动作，不伤害、不交互，压力随机下降 4~15，冷却 5 秒。
 * 这是"发泄"型应对，不是自伤机制。
 */
public final class VentHandler {
    private static final int COOLDOWN_TICKS = 5 * 20;
    private static final int MIN_RELIEF = 4;
    private static final int MAX_RELIEF = 15;

    /** 抑郁发作时不自主释放的间隔：30 秒，即每分钟最多 2 次。 */
    private static final int INVOLUNTARY_INTERVAL_TICKS = 30 * 20;

    private static final Map<UUID, Long> LAST_VENT = new HashMap<>();
    private static final Map<UUID, Long> LAST_INVOLUNTARY = new HashMap<>();

    private VentHandler() {}

    public static void apply(ServerPlayer player) {
        long now = player.level().getGameTime();
        long last = LAST_VENT.getOrDefault(player.getUUID(), 0L);
        if (now - last < COOLDOWN_TICKS) {
            return;
        }
        // 只有解离发作时，这种"用力释放"才压得住压力。
        if (!SymptomManager.active(player).contains(Symptom.DISSOCIATION)) {
            player.displayClientMessage(Component.translatable("vent.mindstate.locked"), true);
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!isVentItem(held)) {
            return;
        }
        MindData data = player.getData(MindAttachments.MIND);
        if (data.anxiety() <= 0.0F) {
            return;
        }

        int relief = MIN_RELIEF + player.getRandom().nextInt(MAX_RELIEF - MIN_RELIEF + 1);
        MindData next = data.with(MindAttribute.ANXIETY, Mth.clamp(data.anxiety() - relief, 0.0F, 100.0F));
        player.setData(MindAttachments.MIND, next);
        MindNetwork.send(player, next);
        LAST_VENT.put(player.getUUID(), now);

        player.swing(InteractionHand.MAIN_HAND);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                soundFor(held), SoundSource.PLAYERS, 0.8F, 1.0F);
        player.displayClientMessage(Component.translatable("vent.mindstate.released", relief), true);
    }

    public static boolean isVentItem(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(Items.SHEARS) || stack.is(Items.FLINT_AND_STEEL);
    }

    /** 每 20 tick 调用：抑郁发作（负荷 ≥60）时不由自主地释放一次，无视解离与手持物要求，降压减半。 */
    public static void involuntaryTick(ServerPlayer player) {
        if (DiseaseTicker.state(player, DiseaseId.MDD).load() < MddDebuff.ACTIVE_LOAD) {
            return;
        }
        long now = player.level().getGameTime();
        long last = LAST_INVOLUNTARY.getOrDefault(player.getUUID(), 0L);
        if (now - last < INVOLUNTARY_INTERVAL_TICKS) {
            return;
        }
        MindData data = player.getData(MindAttachments.MIND);
        if (data.anxiety() <= 0.0F) {
            return;
        }

        int relief = (MIN_RELIEF + player.getRandom().nextInt(MAX_RELIEF - MIN_RELIEF + 1)) / 2;
        if (relief <= 0) {
            return;
        }
        MindData next = data.with(MindAttribute.ANXIETY, Mth.clamp(data.anxiety() - relief, 0.0F, 100.0F));
        player.setData(MindAttachments.MIND, next);
        MindNetwork.send(player, next);
        LAST_INVOLUNTARY.put(player.getUUID(), now);

        player.swing(InteractionHand.MAIN_HAND);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7F, 1.0F);
        player.displayClientMessage(Component.translatable("vent.mindstate.involuntary", relief), true);
    }

    /** 登出时清理冷却记录。 */
    public static void forget(UUID playerId) {
        LAST_VENT.remove(playerId);
        LAST_INVOLUNTARY.remove(playerId);
    }

    private static SoundEvent soundFor(ItemStack stack) {
        if (stack.is(ItemTags.SWORDS)) {
            return SoundEvents.PLAYER_ATTACK_SWEEP;
        }
        if (stack.is(Items.SHEARS)) {
            return SoundEvents.SHEARS_SNIP;
        }
        return SoundEvents.FLINTANDSTEEL_USE;
    }
}
