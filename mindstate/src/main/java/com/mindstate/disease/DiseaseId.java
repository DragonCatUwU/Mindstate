package com.mindstate.disease;

import com.mojang.serialization.Codec;

/** 疾病 ID。首版只有 GAD，后续加失眠/抑郁/双相时在此扩列。 */
public enum DiseaseId {
    GAD("gad", "disease.mindstate.gad");

    public static final Codec<DiseaseId> CODEC =
            Codec.STRING.xmap(DiseaseId::valueOf, DiseaseId::name);

    private final String id;
    private final String translationKey;

    DiseaseId(String id, String translationKey) {
        this.id = id;
        this.translationKey = translationKey;
    }

    public String id() {
        return id;
    }

    public String translationKey() {
        return translationKey;
    }

    public static DiseaseId byId(String id) {
        for (DiseaseId disease : values()) {
            if (disease.id.equals(id)) {
                return disease;
            }
        }
        return null;
    }
}
