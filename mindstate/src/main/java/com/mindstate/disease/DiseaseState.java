package com.mindstate.disease;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 单个疾病的状态（GAD 首版）。全部字段落在数据附件里，缓存 Codec 序列化，不参与网络同步
 * （网络只同步 load/phase/diagnosed 三个展示字段）。
 *
 * @param load        病情负荷 0..100，按 DESIGN §6.2 的 GAD 权重计算、按 EMA 平滑
 * @param phase       当前病程阶段
 * @param phaseDays   当前阶段已持续的治疗日数
 * @param highLoadDays 负荷 ≥ 30（前驱及以上）的连续治疗日数，达到 7 天自动确诊
 * @param above60Days 负荷 ≥ 60 的连续治疗日数（持续系数 + 升级滞回）
 * @param below60Days 负荷 &lt; 60 的连续治疗日数（降级滞回）
 * @param below30Days 负荷 &lt; 30 的连续治疗日数（缓解判定）
 * @param below20Days 负荷 &lt; 20 的连续治疗日数（前驱退回易感）
 * @param diagnosed   是否已确诊（自动：前驱及以上持续 7 治疗日；命令仅作调试覆盖）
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
            Codec.BOOL.optionalFieldOf("diagnosed", false).forGetter(DiseaseState::diagnosed),
            Codec.LONG.optionalFieldOf("last_day", -1L).forGetter(DiseaseState::lastDay),
            Codec.LONG.optionalFieldOf("onset_day", -1L).forGetter(DiseaseState::onsetDay)
    ).apply(instance, DiseaseState::new));

    public static DiseaseState initial() {
        return new DiseaseState(0.0F, DiseasePhase.SUSCEPTIBLE, 0, 0, 0, 0, 0, 0, false, -1L, -1L);
    }

    public DiseaseState withLoad(float newLoad) {
        return new DiseaseState(newLoad, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, diagnosed, lastDay, onsetDay);
    }

    public DiseaseState withLastDay(long day) {
        return new DiseaseState(load, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, diagnosed, day, onsetDay);
    }

    public DiseaseState withDiagnosed(boolean value) {
        return new DiseaseState(load, phase, phaseDays, highLoadDays, above60Days, below60Days,
                below30Days, below20Days, value, lastDay, onsetDay);
    }
}
