package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.client.VoiceSession;
import dev.architectury.event.events.client.*;
import dev.architectury.networking.NetworkManager;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.HashMap;
import java.util.function.Function;

public final class VoiceClient {
    private final KeyMapping talk = new KeyMapping("key.yoichat.talk", InputConstants.KEY_V, KeyMapping.Category.MULTIPLAYER);
    private final HashMap<String, VoiceSound> playing = new HashMap<>();
    private final Function<SpeakerPcm, VoiceSound> soundFactory;
    private VoiceSession session;
    private VoiceSession.State shown;
    private boolean released;
    private boolean sentHello;
    private long interruptions;
    private int ticks;

    public VoiceClient(Function<SpeakerPcm, VoiceSound> soundFactory) {
        this.soundFactory = soundFactory;
        KeyMappingRegistry.register(talk);
        NetworkManager.registerS2C(VoiceNetwork.Join.TYPE, VoiceNetwork.Join.CODEC, (packet, ctx) -> {
            var connection = Minecraft.getInstance().getConnection();
            ctx.queue(() -> {
                if (connection == null || connection != Minecraft.getInstance().getConnection()) return;
                leave();
                sentHello = true;
                released = !talk.isDown();
                session = new VoiceSession(packet.url(), packet.token());
            });
        });
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> leave());
        ClientLifecycleEvent.CLIENT_STOPPING.register(client -> leave());
        ClientTickEvent.CLIENT_POST.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || mc.getConnection() == null) return;
        ticks++;
        if (!sentHello && ticks % 10 == 0 && NetworkManager.canServerReceive(VoiceNetwork.Hello.TYPE)) {
            sentHello = true;
            NetworkManager.sendToServer(new VoiceNetwork.Hello());
        }
        if (session == null) return;
        long currentInterruptions = session.interruptions();
        if (interruptions != currentInterruptions) {
            released = false;
            interruptions = currentInterruptions;
        }
        var state = session.state();
        boolean ready = state == VoiceSession.State.LISTENING || state == VoiceSession.State.TALKING || state == VoiceSession.State.MIC_ERROR;
        boolean inGame = mc.isWindowActive() && mc.gui.screen() == null && mc.gui.overlay() == null;
        boolean down = talk.isDown();
        if (!inGame || (!ready && down)) released = false;
        else if (!down) released = true;
        session.setHeld(ready && inGame && released && down);
        if (state != shown || (state == VoiceSession.State.TALKING && ticks % 20 == 0)) {
            mc.player.sendOverlayMessage(Component.translatable("yoichat.state." + state.name().toLowerCase(java.util.Locale.ROOT)));
            shown = state;
        }
        var sounds = mc.getSoundManager();
        session.speakers.forEach((id, pcm) -> {
            if (pcm.idle()) {
                session.speakers.remove(id, pcm);
                return;
            }
            var sound = playing.get(id);
            if (sound != null && !sound.plays(pcm)) {
                sounds.stop(sound);
                sound = null;
            }
            if (sound == null || !sounds.isActive(sound)) {
                if (sound != null && ticks % 5 != 0) return;
                var next = soundFactory.apply(pcm);
                playing.put(id, next);
                sounds.play(next);
            }
        });
        playing.entrySet().removeIf(entry -> {
            if (session.speakers.containsKey(entry.getKey())) return false;
            sounds.stop(entry.getValue());
            return true;
        });
    }

    private void leave() {
        if (session != null) session.close();
        session = null;
        var sounds = Minecraft.getInstance().getSoundManager();
        playing.values().forEach(sounds::stop);
        playing.clear();
        released = false;
        shown = null;
        interruptions = 0;
        sentHello = false;
    }
}
