package com.mindstate.disease;

import com.mindstate.Mindstate;
import java.util.function.Supplier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 病情数据附件。与四属性附件分开注册，互不影响；死亡时随玩家数据一起复制。 */
public final class DiseaseAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Mindstate.MODID);

    public static final Supplier<AttachmentType<DiseaseSave>> DISEASES =
            ATTACHMENT_TYPES.register("diseases", () -> AttachmentType.builder(() -> new DiseaseSave())
                    .serialize(DiseaseSave.CODEC)
                    .copyOnDeath()
                    .build());

    public static void register(IEventBus bus) {
        ATTACHMENT_TYPES.register(bus);
    }

    private DiseaseAttachments() {}
}
