package com.mindstate.disease;

import com.mojang.serialization.Codec;

/** 疾病 ID。首版 GAD，v0.5.3 加抑郁；后续失眠/双相在此扩列。 */
public enum DiseaseId {
    GAD("gad", "disease.mindstate.gad"),
    MDD("mdd", "disease.mindstate.mdd");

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
