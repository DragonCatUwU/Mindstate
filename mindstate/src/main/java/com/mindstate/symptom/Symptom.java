package com.mindstate.symptom;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/**
 * 焦虑躯体化症状。概率为基准权重，焦虑从 60 涨到 100 时按 1.5 倍放大（见 {@link SymptomManager}）。
 *
 * <p>前四个（屏幕颤抖、移速下降、效率下降、视角模糊）是定义里给出的基准概率，其余用于补齐
 * 心悸、呼吸急促、手抖、解离四类常见躯体化表现。
 */
public enum Symptom implements StringRepresentable {
    SCREEN_SHAKE("screen_shake", 90),
    MOVEMENT_SLOW("movement_slow", 50),
    EFFICIENCY_DOWN("efficiency_down", 50),
    VISION_BLUR("vision_blur", 20),
    PALPITATIONS("palpitations", 40),
    BREATHING("breathing", 35),
    TREMOR("tremor", 45),
    DISSOCIATION("dissociation", 80);

    public static final Codec<Symptom> CODEC = StringRepresentable.fromEnum(Symptom::values);

    private final String id;
    private final int baseWeight;

    Symptom(String id, int baseWeight) {
        this.id = id;
        this.baseWeight = baseWeight;
    }

    public String id() {
        return id;
    }

    public int baseWeight() {
        return baseWeight;
    }

    public int bit() {
        return 1 << ordinal();
    }

    public String translationKey() {
        return "symptom.mindstate." + id;
    }

    /** 需要客户端渲染的症状；其余两个由服务端属性修饰符实现。 */
    public boolean visual() {
        return switch (this) {
            case MOVEMENT_SLOW, EFFICIENCY_DOWN -> false;
            default -> true;
        };
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
