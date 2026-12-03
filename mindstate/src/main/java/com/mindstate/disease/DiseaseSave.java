package com.mindstate.disease;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;

/**
 * 所有疾病状态的集合，作为一个数据附件整体存取。新增疾病时只需要在 {@link DiseaseId} 与
 * {@link DiseaseTicker} 里各加一处。
 */
public record DiseaseSave(Map<DiseaseId, DiseaseState> states) {
    public static final MapCodec<DiseaseSave> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING.xmap(DiseaseId::valueOf, DiseaseId::name), DiseaseState.CODEC.codec())
                    .fieldOf("states")
                    .forGetter(DiseaseSave::states)
    ).apply(instance, DiseaseSave::new));

    /** 数据附件的默认值（新玩家）。 */
    public DiseaseSave() {
        this(Collections.emptyMap());
    }

    public DiseaseState get(DiseaseId disease) {
        return states.getOrDefault(disease, DiseaseState.initial());
    }

    public DiseaseSave with(DiseaseId disease, DiseaseState state) {
        Map<DiseaseId, DiseaseState> copy = new HashMap<>(states);
        copy.put(disease, state);
        return new DiseaseSave(Map.copyOf(copy));
    }
}
