package com.mindstate;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 玩家四属性数据附件注册。
 *
 * <p>serialize(MAP_CODEC) 让数据随玩家存档落盘；copyOnDeath() 让死亡重生后保留数据。
 */
public final class MindAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Mindstate.MODID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<MindData>> MIND =
            ATTACHMENT_TYPES.register("mind", () -> AttachmentType.builder(MindData::createDefault)
                    .serialize(MindData.MAP_CODEC)
                    .copyOnDeath()
                    .build());

    private MindAttachments() {}

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
