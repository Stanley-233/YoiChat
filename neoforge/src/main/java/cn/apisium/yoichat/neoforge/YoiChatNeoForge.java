package cn.apisium.yoichat.neoforge;

import cn.apisium.yoichat.YoiChat;
import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.payload.CommonRegisterPayload;
import java.util.function.Consumer;

@Mod(YoiChat.ID)
public final class YoiChatNeoForge {
    public YoiChatNeoForge(IEventBus modBus) {
        YoiChat.initialize("NeoForge");
        cn.apisium.yoichat.minecraft.VoiceNetwork.register();
        modBus.addListener(EventPriority.LOWEST, YoiChatNeoForge::finishFabricConfiguration);
        LifecycleEvent.SERVER_STARTED.register(server -> YoiChat.onServerStarted());
    }

    private static void finishFabricConfiguration(RegisterConfigurationTasksEvent event) {
        var listener = event.getListener();
        if (listener.getConnectionType().isOther() && listener.hasChannel(CommonRegisterPayload.TYPE)) {
            event.register(ResumeOnServerTick.INSTANCE);
        }
    }

    // NeoForge #3779: the Fabric channel handshake may finish on Netty. Complete the last
    // configuration task on the server tick so vanilla prepares the spawn on its owning thread.
    private enum ResumeOnServerTick implements ConfigurationTask {
        INSTANCE;
        private static final Type TYPE = new Type("yoichat:finish_configuration");
        public void start(Consumer<Packet<?>> sender) {}
        public boolean tick() { return true; }
        public Type type() { return TYPE; }
    }
}
