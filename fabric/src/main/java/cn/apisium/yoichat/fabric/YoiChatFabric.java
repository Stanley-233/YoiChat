package cn.apisium.yoichat.fabric;

import cn.apisium.yoichat.YoiChat;
import dev.architectury.event.events.common.LifecycleEvent;
import net.fabricmc.api.ModInitializer;

public final class YoiChatFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        YoiChat.initialize("Fabric");
        cn.apisium.yoichat.minecraft.VoiceNetwork.register();
        LifecycleEvent.SERVER_STARTED.register(server -> YoiChat.onServerStarted());
    }
}
