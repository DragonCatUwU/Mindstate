package com.mindstate.disease;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 单个疾病的状态（GAD / MDD 共用）。全部字段落在数据附件里，用 Codec 序列化，
 * 不参与网络同步（网络只同步 load/phase/diagnosed 三个展示字段）。
 *
 * @param load        病情负荷 0..100，按 {@link DiseaseProfile} 的权重计算、按 EMA 平滑
 * @param phase       当前病程阶段
 * @param phaseDays   当前阶段已持续的治疗日数
 * @param highLoadDays 负荷 ≥ 30（前驱及以上）的连续治疗日数，仅用于展示
 * @param above60Days 负荷 ≥ 60 的连续治疗日数（持续系数 + 升级滞回）
 * @param below60Days 负荷 &lt; 60 的连续治疗日数（降级滞回）
 * @param below30Days 负荷 &lt; 30 的连续治疗日数（缓解判定）
 * @param below20Days 负荷 &lt; 20 的连续治疗日数（前驱退回易感）
 * @param gateDays    满足诊断门控（主导项占比达标）且负荷 ≥30 的连续治疗日数，达到 7 天自动确诊
 * @param moodLowDays 心境低于 −10（低于基线 10 点）的连续治疗日数，MDD 缓解后用它判定复发
 * @param diagnosed   是否已确诊
 * @param lastDay     已结算到的游戏日
 * @param onsetDay    最近一次进入前驱期的游戏日
 */
public record DiseaseState(
        float load,
        DiseasePhase phase,
        int phaseDays,
        int highLoadDays,
        int above60Days,
        int below60Days,
        int below30Days,
        int below20Days,
        int gateDays,
        int moodLowDays,
        boolean diagnosed,
        long lastDay,
        long onsetDay) {

    public static final MapCodec<DiseaseState> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.FLOAT.fieldOf("load").forGetter(DiseaseState::load),
            DiseasePhase.CODEC.optionalFieldOf("phase", DiseasePhase.SUSCEPTIBLE).forGetter(DiseaseState::phase),
            Codec.INT.optionalFieldOf("phase_days", 0).forGetter(DiseaseState::phaseDays),
            Codec.INT.optionalFieldOf("high_load_days", 0).forGetter(DiseaseState::highLoadDays),
            Codec.INT.optionalFieldOf("above_60_days", 0).forGetter(DiseaseState::above60Days),
            Codec.INT.optionalFieldOf("below_60_days", 0).forGetter(DiseaseState::below60Days),
            Codec.INT.optionalFieldOf("below_30_days", 0).forGetter(DiseaseState::below30Days),
            Codec.INT.optionalFieldOf("below_20_days", 0).forGetter(DiseaseState::below20Days),
            Codec.INT.optionalFieldOf("gate_days", 0).forGetter(DiseaseState::gateDays),
            Codec.INT.optionalFieldOf("mood_low_days", 0).forGetter(DiseaseState::moodLowDays),
            Codec.BOOL.optionalFieldOf("diagnosed", false).forGetter(DiseaseState::diagnosed),
            Codec.LONG.optionalFieldOf("last_day", -1L).forGetter(DiseaseState::lastDay),
            Codec.LONG.optionalFieldOf("onset_day", -1L).forGetter(DiseaseState::onsetDay)
    ).apply(instance, DiseaseState::new));

    public static DiseaseState initial() {
        return new DiseaseState(0.0F, DiseasePhase.SUSCEPTIBLE, 0, 0, 0, 0, 0, 0, 0, 0, false, -1L, -1L);
    }

    public DiseaseState withLoad(float newLoad) {
        return new DiseaseState(newLoad, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, gateDays, moodLowDays, diagnosed, lastDay, onsetDay);
    }

    public DiseaseState withLastDay(long day) {
        return new DiseaseState(load, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, gateDays, moodLowDays, diagnosed, day, onsetDay);
    }

    public DiseaseState withDiagnosed(boolean value) {
        return new DiseaseState(load, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, gateDays, moodLowDays, value, lastDay, onsetDay);
    }
}
