package com.mindstate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 玩家四属性数据（不可变记录）。
 *
 * <p>MAP_CODEC 用于数据附件落盘（NeoForge 1.21.8 的 AttachmentType.serialize 接收 MapCodec），
 * STREAM_CODEC 用于网络同步 payload。
 */
public record MindData(float mood, float anxiety, float energy, float sleep) {
    public static final MindData DEFAULT = new MindData(0.0F, 25.0F, 50.0F, 70.0F);

    public static final MapCodec<MindData> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.FLOAT.fieldOf("mood").forGetter(MindData::mood),
            Codec.FLOAT.fieldOf("anxiety").forGetter(MindData::anxiety),
            Codec.FLOAT.fieldOf("energy").forGetter(MindData::energy),
            Codec.FLOAT.fieldOf("sleep").forGetter(MindData::sleep)
    ).apply(instance, MindData::new));

    public static final StreamCodec<ByteBuf, MindData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, MindData::mood,
            ByteBufCodecs.FLOAT, MindData::anxiety,
            ByteBufCodecs.FLOAT, MindData::energy,
            ByteBufCodecs.FLOAT, MindData::sleep,
            MindData::new);

    /** 附件默认值：健康基线（心境 0 / 焦虑 25 / 精力 50 / 睡眠 70）。 */
    public static MindData createDefault() {
        return DEFAULT;
    }

    public float get(MindAttribute attribute) {
        return switch (attribute) {
            case MOOD -> mood;
            case ANXIETY -> anxiety;
            case ENERGY -> energy;
            case SLEEP -> sleep;
        };
    }

    public MindData with(MindAttribute attribute, float value) {
        return switch (attribute) {
            case MOOD -> new MindData(value, anxiety, energy, sleep);
            case ANXIETY -> new MindData(mood, value, energy, sleep);
            case ENERGY -> new MindData(mood, anxiety, value, sleep);
            case SLEEP -> new MindData(mood, anxiety, energy, value);
        };
    }
}
