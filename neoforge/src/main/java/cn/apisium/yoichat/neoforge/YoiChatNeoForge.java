package cn.apisium.yoichat.neoforge;

import cn.apisium.yoichat.YoiChat;
import dev.architectury.event.events.common.LifecycleEvent;
import net.neoforged.fml.common.Mod;

@Mod(YoiChat.ID)
public final class YoiChatNeoForge {
    public YoiChatNeoForge() {
        YoiChat.initialize("NeoForge");
        LifecycleEvent.SERVER_STARTED.register(server -> YoiChat.onServerStarted());
    }
}
