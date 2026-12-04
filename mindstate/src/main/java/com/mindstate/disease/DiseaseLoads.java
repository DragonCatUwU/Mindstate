package com.mindstate.disease;

import com.mindstate.MindData;

/**
 * 病情负荷计算入口。权重与方向都在 {@link DiseaseProfile}，这里只做薄封装，
 * 方便命令/调试代码按疾病 ID 取负荷。
 */
public final class DiseaseLoads {

    private DiseaseLoads() {}

    public static float load(DiseaseProfile profile, MindData mind, int persistenceDays) {
        return profile.load(mind, persistenceDays);
    }

    public static float load(DiseaseId id, MindData mind, int persistenceDays) {
        return DiseaseProfile.of(id).load(mind, persistenceDays);
    }

    /** 诊断门控：当前主导项（GAD=压力，MDD=心境+精力）占负荷的比例。 */
    public static double dominantShare(DiseaseProfile profile, MindData mind) {
        return profile.dominantShare(mind);
    }
}
