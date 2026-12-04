package com.mindstate.disease;

import com.mindstate.MindData;
import java.util.List;

/**
 * 单个疾病的负荷配置（DESIGN §6.2）：权重、参考幅度、睡眠是否双向、诊断门控。
 *
 * <p>负荷只看"病理方向"的偏离：GAD 看压力高于 40、睡眠低于 55；MDD 看心境低于 −15、精力低于 35、
 * 睡眠双向偏离（低于 55 或高于 85，对应失眠与嗜睡）。睡眠双向因此做成 profile 开关而不是公式分支。
 *
 * <p>诊断门控用来防误诊：GAD 要求压力贡献占总加权偏离 ≥50%；MDD 要求心境 + 精力贡献 ≥60%，
 * 这样"压力飙高但心境没问题"的玩家不会被打成抑郁。
 */
public record DiseaseProfile(
        DiseaseId id,
        double moodWeight,
        double anxietyWeight,
        double energyWeight,
        double sleepWeight,
        double moodRef,
        double anxietyRef,
        double energyRef,
        double sleepRef,
        boolean symmetricSleep,
        Gate gate,
        double gateShare) {

    /** 诊断门控：谁占主导才允许把持续性高负荷记入确诊天数。 */
    public enum Gate {
        ANXIETY_DOMINANT,
        MOOD_ENERGY_DOMINANT
    }

    public static final DiseaseProfile GAD = new DiseaseProfile(
            DiseaseId.GAD,
            0.1, 0.7, 0.1, 0.1,
            60.0, 40.0, 35.0, 45.0,
            false, Gate.ANXIETY_DOMINANT, 0.5);

    public static final DiseaseProfile MDD = new DiseaseProfile(
            DiseaseId.MDD,
            0.5, 0.1, 0.3, 0.1,
            60.0, 40.0, 35.0, 45.0,
            true, Gate.MOOD_ENERGY_DOMINANT, 0.6);

    public static final List<DiseaseProfile> ALL = List.of(GAD, MDD);

    public static DiseaseProfile of(DiseaseId id) {
        for (DiseaseProfile profile : ALL) {
            if (profile.id() == id) {
                return profile;
            }
        }
        throw new IllegalArgumentException("No disease profile for " + id);
    }

    /** 四项病理偏离，已除参考幅度（0 表示在健康带内）。 */
    public double[] deviations(MindData mind) {
        double mood = Math.max(0.0, -15.0 - mind.mood()) / moodRef;
        double anxiety = Math.max(0.0, mind.anxiety() - 40.0) / anxietyRef;
        double energy = Math.max(0.0, 35.0 - mind.energy()) / energyRef;
        double sleepDeviation = 55.0 - mind.sleep();
        if (symmetricSleep) {
            sleepDeviation = Math.max(sleepDeviation, mind.sleep() - 85.0);
        }
        double sleep = Math.max(0.0, sleepDeviation) / sleepRef;
        return new double[]{mood, anxiety, energy, sleep};
    }

    /** 加权后的四项贡献（未乘 100），以及总 raw。诊断门控按贡献占比计算。 */
    public double[] contributions(MindData mind) {
        double[] dev = deviations(mind);
        return new double[]{
                moodWeight * dev[0],
                anxietyWeight * dev[1],
                energyWeight * dev[2],
                sleepWeight * dev[3]
        };
    }

    public float load(MindData mind, int persistenceDays) {
        double[] c = contributions(mind);
        double raw = 100.0 * (c[0] + c[1] + c[2] + c[3]);
        double persistence = Math.min(2.0, 1.0 + 0.1 * Math.max(0, persistenceDays));
        return (float) Math.min(100.0, Math.max(0.0, raw * persistence));
    }

    /** 当前负荷里主导项占的比例，用于诊断门控。总偏离为 0 时返回 0。 */
    public double dominantShare(MindData mind) {
        double[] c = contributions(mind);
        double total = c[0] + c[1] + c[2] + c[3];
        if (total <= 0.0) {
            return 0.0;
        }
        return switch (gate) {
            case ANXIETY_DOMINANT -> c[1] / total;
            case MOOD_ENERGY_DOMINANT -> (c[0] + c[2]) / total;
        };
    }
}
