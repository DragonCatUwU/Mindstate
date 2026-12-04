package com.mindstate;

import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseaseTicker;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * 抑郁发作（负荷 ≥60）时持续存在的精神运动性迟滞：移动、挖掘、攻击动作整体降低 40%。
 *
 * <p>与焦虑症状里的"迟滞"不同，这是疾病本身的表现，不随机、不由症状池决定。
 * 修饰符每秒校正一次：发作时补上，缓解后移除。
 */
public final class MddDebuff {
    public static final float ACTIVE_LOAD = 60.0F;
    private static final double RETARDATION = -0.4;

    private static final ResourceLocation SPEED_ID = id("mdd_retardation_speed");
    private static final ResourceLocation BREAK_ID = id("mdd_retardation_break");
    private static final ResourceLocation ATTACK_ID = id("mdd_retardation_attack");

    private MddDebuff() {}

    public static boolean isActive(ServerPlayer player) {
        return DiseaseTicker.state(player, DiseaseId.MDD).load() >= ACTIVE_LOAD;
    }

    /** 每 20 tick 由 {@link Mindstate} 调用一次。 */
    public static void tick(ServerPlayer player) {
        boolean active = isActive(player);
        apply(player, Attributes.MOVEMENT_SPEED, SPEED_ID, active);
        apply(player, Attributes.BLOCK_BREAK_SPEED, BREAK_ID, active);
        apply(player, Attributes.ATTACK_SPEED, ATTACK_ID, active);
    }

    public static void clear(ServerPlayer player) {
        remove(player, Attributes.MOVEMENT_SPEED, SPEED_ID);
        remove(player, Attributes.BLOCK_BREAK_SPEED, BREAK_ID);
        remove(player, Attributes.ATTACK_SPEED, ATTACK_ID);
    }

    private static void apply(ServerPlayer player, Holder<Attribute> attribute,
                              ResourceLocation id, boolean active) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        boolean present = instance.getModifier(id) != null;
        if (active && !present) {
            instance.addTransientModifier(new AttributeModifier(id, RETARDATION,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        } else if (!active && present) {
            instance.removeModifier(id);
        }
    }

    private static void remove(ServerPlayer player, Holder<Attribute> attribute,
                               ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(id);
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Mindstate.MODID, path);
    }
}
