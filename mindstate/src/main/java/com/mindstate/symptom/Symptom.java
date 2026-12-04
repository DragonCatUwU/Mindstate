package com.mindstate.symptom;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 躯体化 / 精神症状。按疾病分组：焦虑组由压力 ≥60 触发，抑郁组由抑郁负荷 ≥60 触发。
 * 概率为该组内的基准权重（见 {@link SymptomManager}）。
 */
public enum Symptom implements StringRepresentable {
    SCREEN_SHAKE("screen_shake", 90, Group.ANXIETY),
    MOVEMENT_SLOW("movement_slow", 50, Group.ANXIETY),
    EFFICIENCY_DOWN("efficiency_down", 50, Group.ANXIETY),
    VISION_BLUR("vision_blur", 20, Group.ANXIETY),
    PALPITATIONS("palpitations", 40, Group.ANXIETY),
    BREATHING("breathing", 35, Group.ANXIETY),
    TREMOR("tremor", 45, Group.ANXIETY),
    DISSOCIATION("dissociation", 80, Group.ANXIETY),
    ANHEDONIA("anhedonia", 70, Group.DEPRESSION),
    RETARDATION("retardation", 60, Group.DEPRESSION),
    EARLY_WAKE("early_wake", 50, Group.DEPRESSION),
    DESPAIR("despair", 80, Group.DEPRESSION),
    RUMINATION("rumination", 60, Group.DEPRESSION);

    public enum Group {
        ANXIETY,
        DEPRESSION
    }

    public static final Codec<Symptom> CODEC = StringRepresentable.fromEnum(Symptom::values);

    private final String id;
    private final int baseWeight;
    private final Group group;

    Symptom(String id, int baseWeight, Group group) {
        this.id = id;
        this.baseWeight = baseWeight;
        this.group = group;
    }

    public String id() {
        return id;
    }

    public int baseWeight() {
        return baseWeight;
    }

    public Group group() {
        return group;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String translationKey() {
        return "symptom.mindstate." + id;
    }

    /** 需要客户端渲染的症状；其余由服务端属性修饰符或进食逻辑实现。 */
    public boolean visual() {
        return switch (this) {
            case MOVEMENT_SLOW, EFFICIENCY_DOWN, ANHEDONIA, RETARDATION, EARLY_WAKE -> false;
            default -> true;
        };
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
