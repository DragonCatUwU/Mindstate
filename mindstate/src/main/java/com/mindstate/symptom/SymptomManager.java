package com.mindstate.symptom;

import com.mindstate.MindAttachments;
import com.mindstate.MindData;
import com.mindstate.MindNetwork;
import com.mindstate.Mindstate;
import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseasePhase;
import com.mindstate.disease.DiseaseState;
import com.mindstate.disease.DiseaseTicker;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 焦虑躯体化的服务端判定：焦虑 ≥60 时每 8 秒判定一次，随机抽一个症状，持续 20–30 秒，
 * 同时最多 3 个；超过 60 秒没有症状就强制触发一次。
 *
 * <p>移速下降与活动效率下降用临时属性修饰符实现；视觉症状通过 {@link SyncSymptomPayload}
 * 把位掩码同步给客户端。死亡、登出、切旁观时清理修饰符，避免属性残留。
 */
public final class SymptomManager {
    /** 判定间隔：8 秒。 */
    public static final int CHECK_INTERVAL_TICKS = 160;
    public static final int DURATION_MIN_TICKS = 400;
    public static final int DURATION_MAX_TICKS = 600;
    public static final int MAX_ACTIVE = 3;
    public static final float THRESHOLD = 60.0F;

    private static final long MAX_GAP_TICKS = 1200L;
    private static final float MIN_TRIGGER_CHANCE = 0.6F;
    private static final float MAX_TRIGGER_CHANCE = 0.9F;

    private static final RandomSource RANDOM = RandomSource.create();

    private record Active(Symptom symptom, long endTick) {}

    private static final Map<UUID, List<Active>> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> LAST_SYMPTOM_END = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SENT_MASK = new HashMap<>();
    /** 下一次判定时间（游戏时间）。用"下一时刻"而不是 gameTime % 160，因为玩家 tickCount 与
     *  world gameTime 有偏移，取模可能永远碰不上。 */
    private static final Map<UUID, Long> NEXT_CHECK = new HashMap<>();

    private SymptomManager() {}

    /** 每 20 tick 由 {@link Mindstate} 调用一次。 */
    public static void tick(ServerPlayer player) {
        UUID id = player.getUUID();
        long now = player.level().getGameTime();
        List<Active> active = ACTIVE.computeIfAbsent(id, key -> new ArrayList<>());
        boolean changed = expire(player, active, now);

        if (player.isSpectator() || !player.isAlive()) {
            if (!active.isEmpty()) {
                clear(player);
            }
            return;
        }

        if (now >= NEXT_CHECK.getOrDefault(id, 0L)) {
            NEXT_CHECK.put(id, now + CHECK_INTERVAL_TICKS);
            MindData mind = player.getData(MindAttachments.MIND);
            float anxiety = mind.anxiety();
            DiseaseState mdd = DiseaseTicker.state(player, DiseaseId.MDD);
            boolean anxietyActive = anxiety >= THRESHOLD && active.size() < MAX_ACTIVE;
            boolean depressionActive = !anxietyActive && active.size() < MAX_ACTIVE
                    && mdd.load() >= THRESHOLD
                    && mdd.phase() != DiseasePhase.SUSCEPTIBLE
                    && mdd.phase() != DiseasePhase.REMISSION;
            if (anxietyActive || depressionActive) {
                boolean overdue = now - LAST_SYMPTOM_END.getOrDefault(id, now - MAX_GAP_TICKS) >= MAX_GAP_TICKS;
                float strain = anxietyActive
                        ? Math.min(1.0F, (anxiety - THRESHOLD) / 40.0F)
                        : Math.min(1.0F, (mdd.load() - THRESHOLD) / 40.0F);
                float chance = anxietyActive
                        ? MIN_TRIGGER_CHANCE + (MAX_TRIGGER_CHANCE - MIN_TRIGGER_CHANCE) * strain
                        : 0.7F;
                if (overdue || RANDOM.nextFloat() <= chance) {
                    Symptom pick = pick(active, anxietyActive, depressionActive);
                    if (pick != null) {
                        long end = now + DURATION_MIN_TICKS + RANDOM.nextInt(DURATION_MAX_TICKS - DURATION_MIN_TICKS + 1);
                        active.add(new Active(pick, end));
                        applyModifier(player, pick);
                        changed = true;
                        Mindstate.LOGGER.debug("symptom {} started for {} until tick {}",
                                pick.id(), player.getName().getString(), end);
                    }
                }
            }
        }

        if (changed) {
            sendIfChanged(player);
        }
    }

    public static int mask(ServerPlayer player) {
        int mask = 0;
        for (Active active : ACTIVE.getOrDefault(player.getUUID(), List.of())) {
            mask |= active.symptom().bit();
        }
        return mask;
    }

    /** 当前症状（供调试/命令使用）。 */
    public static List<Symptom> active(ServerPlayer player) {
        List<Symptom> symptoms = new ArrayList<>();
        for (Active active : ACTIVE.getOrDefault(player.getUUID(), List.of())) {
            symptoms.add(active.symptom());
        }
        return symptoms;
    }

    /** 清空症状与属性修饰符，并把空掩码同步给客户端。 */
    public static void clear(ServerPlayer player) {        for (Active active : ACTIVE.getOrDefault(player.getUUID(), List.of())) {
            removeModifier(player, active.symptom());
        }
        ACTIVE.remove(player.getUUID());
        LAST_SYMPTOM_END.remove(player.getUUID());
        LAST_SENT_MASK.remove(player.getUUID());
        NEXT_CHECK.remove(player.getUUID());
        MindNetwork.sendSymptoms(player, 0);
    }

    private static boolean expire(ServerPlayer player, List<Active> active, long now) {
        boolean changed = false;
        Iterator<Active> iterator = active.iterator();
        while (iterator.hasNext()) {
            Active entry = iterator.next();
            if (now >= entry.endTick()) {
                removeModifier(player, entry.symptom());
                iterator.remove();
                LAST_SYMPTOM_END.put(player.getUUID(), now);
                changed = true;
            }
        }
        return changed;
    }

    private static Symptom pick(List<Active> active, boolean anxietyPool, boolean depressionPool) {
        int total = 0;
        for (Symptom symptom : Symptom.values()) {
            if (eligible(active, symptom, anxietyPool, depressionPool)) {
                total += symptom.baseWeight();
            }
        }
        if (total <= 0) {
            return null;
        }
        int roll = RANDOM.nextInt(total);
        for (Symptom symptom : Symptom.values()) {
            if (!eligible(active, symptom, anxietyPool, depressionPool)) {
                continue;
            }
            roll -= symptom.baseWeight();
            if (roll < 0) {
                return symptom;
            }
        }
        return null;
    }

    private static boolean eligible(List<Active> active, Symptom symptom,
                                    boolean anxietyPool, boolean depressionPool) {
        if (contains(active, symptom)) {
            return false;
        }
        return switch (symptom.group()) {
            case ANXIETY -> anxietyPool;
            case DEPRESSION -> depressionPool;
        };
    }

    private static boolean contains(List<Active> active, Symptom symptom) {
        for (Active entry : active) {
            if (entry.symptom() == symptom) {
                return true;
            }
        }
        return false;
    }

    private static void sendIfChanged(ServerPlayer player) {
        int mask = mask(player);
        Integer previous = LAST_SENT_MASK.put(player.getUUID(), mask);
        if (previous == null || previous != mask) {
            MindNetwork.sendSymptoms(player, mask);
        }
    }

    // ---- 属性修饰符 ----

    private static void applyModifier(ServerPlayer player, Symptom symptom) {
        switch (symptom) {
            case MOVEMENT_SLOW -> addModifier(player, Attributes.MOVEMENT_SPEED, "symptom_movement_slow", -0.15);
            case EFFICIENCY_DOWN -> {
                addModifier(player, Attributes.BLOCK_BREAK_SPEED, "symptom_break_speed", -0.2);
                addModifier(player, Attributes.ATTACK_SPEED, "symptom_attack_speed", -0.2);
            }
            case RETARDATION -> {
                addModifier(player, Attributes.MOVEMENT_SPEED, "symptom_retardation_speed", -0.15);
                addModifier(player, Attributes.BLOCK_BREAK_SPEED, "symptom_retardation_break", -0.2);
                addModifier(player, Attributes.ATTACK_SPEED, "symptom_retardation_attack", -0.2);
            }
            default -> {}
        }
    }

    private static void removeModifier(ServerPlayer player, Symptom symptom) {
        switch (symptom) {
            case MOVEMENT_SLOW -> removeModifier(player, Attributes.MOVEMENT_SPEED, "symptom_movement_slow");
            case EFFICIENCY_DOWN -> {
                removeModifier(player, Attributes.BLOCK_BREAK_SPEED, "symptom_break_speed");
                removeModifier(player, Attributes.ATTACK_SPEED, "symptom_attack_speed");
            }
            case RETARDATION -> {
                removeModifier(player, Attributes.MOVEMENT_SPEED, "symptom_retardation_speed");
                removeModifier(player, Attributes.BLOCK_BREAK_SPEED, "symptom_retardation_break");
                removeModifier(player, Attributes.ATTACK_SPEED, "symptom_retardation_attack");
            }
            default -> {}
        }
    }

    private static void addModifier(ServerPlayer player, Holder<Attribute> attribute, String path, double amount) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, path);
        instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void removeModifier(ServerPlayer player, Holder<Attribute> attribute, String path) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, path));
    }
}
