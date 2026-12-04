package com.mindstate.client;

import com.mindstate.MindAttribute;
import com.mindstate.MindData;
import com.mindstate.SyncMindPayload;
import com.mindstate.disease.DiseaseId;
import com.mindstate.disease.DiseasePhase;
import com.mindstate.disease.SyncDiseasePayload;
import com.mindstate.symptom.Symptom;
import com.mindstate.symptom.SyncSymptomPayload;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * 客户端缓存的四属性当前值、当前生效的行为/环境因素、各疾病展示状态与症状掩码。
 *
 * <p>payload 处理器默认跑在主线程，HUD 渲染也在主线程，因此直接静态字段即可。
 */
public final class ClientMind {
    private static float mood = MindData.DEFAULT.mood();
    private static float anxiety = MindData.DEFAULT.anxiety();
    private static float energy = MindData.DEFAULT.energy();
    private static float sleep = MindData.DEFAULT.sleep();
    private static int factors = 0;
    private static boolean synced = false;

    /** 单个疾病的展示缓存。 */
    public record ClientDisease(float load, DiseasePhase phase, boolean diagnosed) {}

    private static Map<DiseaseId, ClientDisease> diseases = Map.of();

    private static int symptomMask = 0;

    private ClientMind() {}

    public static void accept(SyncMindPayload payload) {
        mood = payload.mood();
        anxiety = payload.anxiety();
        energy = payload.energy();
        sleep = payload.sleep();
        factors = payload.factors();
        synced = true;
    }

    public static void accept(SyncDiseasePayload payload) {
        Map<DiseaseId, ClientDisease> next = new EnumMap<>(DiseaseId.class);
        DiseasePhase[] phases = DiseasePhase.values();
        for (SyncDiseasePayload.Entry entry : payload.entries()) {
            int ordinal = entry.phase();
            DiseasePhase phase = ordinal >= 0 && ordinal < phases.length ? phases[ordinal] : null;
            if (phase != null) {
                next.put(entry.id(), new ClientDisease(entry.load(), phase, entry.diagnosed()));
            }
        }
        diseases = Collections.unmodifiableMap(next);
    }

    public static void accept(SyncSymptomPayload payload) {
        symptomMask = payload.mask();
    }

    public static boolean synced() {
        return synced;
    }

    /** 当前是否处于某个躯体化症状中。 */
    public static boolean hasSymptom(Symptom symptom) {
        return (symptomMask & symptom.bit()) != 0;
    }

    public static int symptomMask() {
        return symptomMask;
    }

    public static ClientDisease disease(DiseaseId id) {
        return diseases.get(id);
    }

    public static Map<DiseaseId, ClientDisease> diseases() {
        return diseases;
    }

    /** 行为/环境因素位掩码（见 MindFactor）。 */
    public static int factors() {
        return factors;
    }

    public static MindData data() {
        return new MindData(mood, anxiety, energy, sleep);
    }

    public static float get(MindAttribute attribute) {
        return switch (attribute) {
            case MOOD -> mood;
            case ANXIETY -> anxiety;
            case ENERGY -> energy;
            case SLEEP -> sleep;
        };
    }
}
