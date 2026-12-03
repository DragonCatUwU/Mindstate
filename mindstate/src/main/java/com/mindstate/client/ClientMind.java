package com.mindstate.client;

import com.mindstate.MindAttribute;
import com.mindstate.MindData;
import com.mindstate.SyncMindPayload;
import com.mindstate.disease.DiseasePhase;
import com.mindstate.disease.SyncDiseasePayload;
import com.mindstate.symptom.Symptom;
import com.mindstate.symptom.SyncSymptomPayload;

/**
 * 客户端缓存的四属性当前值与当前生效的行为/环境因素。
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

    private static float diseaseLoad = 0.0F;
    private static int diseasePhaseOrdinal = -1;
    private static boolean diseaseDiagnosed = false;
    private static boolean diseaseSynced = false;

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
        diseaseLoad = payload.load();
        diseasePhaseOrdinal = payload.phase();
        diseaseDiagnosed = payload.diagnosed();
        diseaseSynced = true;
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

    public static boolean diseaseSynced() {
        return diseaseSynced;
    }

    public static float diseaseLoad() {
        return diseaseLoad;
    }

    public static boolean diseaseDiagnosed() {
        return diseaseDiagnosed;
    }

    /** 未同步过时返回 null；序号越界按 null 处理，避免网络异常导致渲染崩溃。 */
    public static DiseasePhase diseasePhase() {
        DiseasePhase[] phases = DiseasePhase.values();
        if (diseasePhaseOrdinal < 0 || diseasePhaseOrdinal >= phases.length) {
            return null;
        }
        return phases[diseasePhaseOrdinal];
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
