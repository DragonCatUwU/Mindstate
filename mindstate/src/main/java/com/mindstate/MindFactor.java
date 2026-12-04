package com.mindstate;

import java.util.EnumMap;
import java.util.Map;

/**
 * 被服务端检测到的近期行为/环境因素（工具提示用）。
 *
 * <p>方向表示该因素会让对应属性上升还是下降：{@code true} 为上升。因素本身不直接改数值，
 * 数值变化由 {@link MindSimulator} 的规则负责；这里只描述"为什么在变"。
 */
public enum MindFactor {
    NIGHT("factor.mindstate.night", MindAttribute.ANXIETY, true, MindAttribute.MOOD, false),
    DARKNESS("factor.mindstate.darkness", MindAttribute.ANXIETY, true),
    HOSTILE("factor.mindstate.hostile", MindAttribute.ANXIETY, true, MindAttribute.MOOD, false),
    HURT("factor.mindstate.hurt", MindAttribute.ANXIETY, true, MindAttribute.MOOD, false),
    LOW_HEALTH("factor.mindstate.low_health", MindAttribute.ANXIETY, true, MindAttribute.MOOD, false),
    HUNGRY("factor.mindstate.hungry", MindAttribute.ENERGY, false, MindAttribute.ANXIETY, true),
    SPRINTING("factor.mindstate.sprinting", MindAttribute.ENERGY, false),
    MINING("factor.mindstate.mining", MindAttribute.ENERGY, false),
    FIGHTING("factor.mindstate.fighting", MindAttribute.ENERGY, false, MindAttribute.ANXIETY, true),
    SLEPT_WELL("factor.mindstate.slept_well", MindAttribute.MOOD, true, MindAttribute.ENERGY, true),
    PET_NEARBY("factor.mindstate.pet_nearby", MindAttribute.ANXIETY, false),
    NO_HOSTILE("factor.mindstate.no_hostile", MindAttribute.ANXIETY, false),
    KILLED_HOSTILE("factor.mindstate.killed_hostile", MindAttribute.ANXIETY, false),
    SEDENTARY("factor.mindstate.sedentary", MindAttribute.MOOD, false, MindAttribute.ENERGY, false);

    private final String translationKey;
    private final Map<MindAttribute, Boolean> directions = new EnumMap<>(MindAttribute.class);

    MindFactor(String translationKey, MindAttribute first, boolean firstRising) {
        this.translationKey = translationKey;
        this.directions.put(first, firstRising);
    }

    MindFactor(String translationKey, MindAttribute first, boolean firstRising,
               MindAttribute second, boolean secondRising) {
        this(translationKey, first, firstRising);
        this.directions.put(second, secondRising);
    }

    public String translationKey() {
        return translationKey;
    }

    public boolean affects(MindAttribute attribute) {
        return directions.containsKey(attribute);
    }

    /** 该因素对目标属性的方向：true 上升，false 下降。 */
    public boolean rising(MindAttribute attribute) {
        return directions.getOrDefault(attribute, false);
    }

    public int bit() {
        return 1 << ordinal();
    }
}
