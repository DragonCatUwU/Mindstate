package com.mindstate.disease;

import com.mindstate.MindData;

/**
 * 病情负荷计算。一病一函数，公式与权重来自 DESIGN §6.2。
 *
 * <p>GAD 只关心：焦虑超出健康带上沿（40）、睡眠低于健康带下沿（55）、
 * 精力低于健康带下沿（35）、心境低于健康带下沿（−15）。每项按参考幅度归一化，
 * 再乘持续系数（负荷 ≥ 60 的连续天数线性放大，封顶 2 倍）。
 */
public final class DiseaseLoads {
    /** GAD 权重：心境 0.1 / 焦虑 0.7 / 精力 0.1 / 睡眠 0.1。 */
    private static final double GAD_MOOD_WEIGHT = 0.1;
    private static final double GAD_ANXIETY_WEIGHT = 0.7;
    private static final double GAD_ENERGY_WEIGHT = 0.1;
    private static final double GAD_SLEEP_WEIGHT = 0.1;

    private DiseaseLoads() {}

    public static float gadLoad(MindData mind, int persistenceDays) {
        double mood = Math.max(0.0, -15.0 - mind.mood()) / 60.0;
        double anxiety = Math.max(0.0, mind.anxiety() - 40.0) / 40.0;
        double energy = Math.max(0.0, 35.0 - mind.energy()) / 35.0;
        double sleep = Math.max(0.0, 55.0 - mind.sleep()) / 45.0;

        double raw = 100.0 * (GAD_MOOD_WEIGHT * mood
                + GAD_ANXIETY_WEIGHT * anxiety
                + GAD_ENERGY_WEIGHT * energy
                + GAD_SLEEP_WEIGHT * sleep);
        double persistence = Math.min(2.0, 1.0 + 0.1 * Math.max(0, persistenceDays));
        return (float) Math.min(100.0, Math.max(0.0, raw * persistence));
    }
}
