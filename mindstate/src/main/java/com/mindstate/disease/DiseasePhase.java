package com.mindstate.disease;

import com.mojang.serialization.Codec;

/**
 * 病程分期（DESIGN §6.4）。
 *
 * <p>负荷驱动的分档（正常/前驱/急性/重度）是"严重度"，这里是"阶段"；
 * 严重度是状态字段上的读数，阶段是状态机的位置，两者不混用。
 */
public enum DiseasePhase {
    SUSCEPTIBLE("susceptible"),
    PRODROMAL("prodromal"),
    ACUTE("acute"),
    CONSOLIDATION("consolidation"),
    MAINTENANCE("maintenance"),
    REMISSION("remission");

    public static final Codec<DiseasePhase> CODEC =
            Codec.STRING.xmap(DiseasePhase::valueOf, DiseasePhase::name);

    private final String id;

    DiseasePhase(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return "disease.mindstate.phase." + id;
    }

    public boolean active() {
        return this != SUSCEPTIBLE;
    }
}
