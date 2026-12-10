package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.client.VoiceSession;
import cn.apisium.yoichat.client.VoiceSettings;
import dev.architectury.event.events.client.*;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.platform.InputConstants;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;

public final class VoiceClient {
    private final KeyMapping talk = new KeyMapping("key.yoichat.talk", InputConstants.KEY_V, KeyMapping.Category.MULTIPLAYER);
    private final HashMap<String, VoiceSound> playing = new HashMap<>();
    private final HashMap<String, Player> nearby = new HashMap<>();
    private final Function<SpeakerPcm, VoiceSound> soundFactory;
    private final BiConsumer<KeyMapping, InputConstants.Key> bindKey;
    private final Path settingsFile = Platform.getConfigFolder().resolve("yoichat-client.properties");
    private VoiceSettings settings = VoiceSettings.DEFAULT;
    private VoiceSession session;
    private VoiceSession.State shown;
    private boolean released;
    private boolean sentHello;
    private long interruptions;
    private int ticks;

    public VoiceClient(Function<SpeakerPcm, VoiceSound> soundFactory, BiConsumer<KeyMapping, InputConstants.Key> bindKey) {
        this.soundFactory = soundFactory;
        this.bindKey = bindKey;
        try {
            settings = VoiceSettings.load(settingsFile);
        } catch (IOException | IllegalArgumentException e) {
            LoggerFactory.getLogger("yoichat").warn("Could not load microphone settings, using listen-only defaults", e);
        }
        KeyMappingRegistry.register(talk);
        ClientGuiEvent.INIT_POST.register((screen, access) -> {
            if (screen instanceof SoundOptionsScreen) {
                for (var child : screen.children()) {
                    if (child instanceof OptionsList list) {
                        list.addBig(Button.builder(Component.translatable("yoichat.settings.title"),
                                button -> Minecraft.getInstance().gui.setScreen(settingsScreen(screen))).build());
                        break;
                    }
                }
            }
        });
        NetworkManager.registerS2C(VoiceNetwork.Join.TYPE, VoiceNetwork.Join.CODEC, (packet, ctx) -> {
            var connection = Minecraft.getInstance().getConnection();
            ctx.queue(() -> {
                if (connection == null || connection != Minecraft.getInstance().getConnection()) return;
                leave();
                sentHello = true;
                released = !talk.isDown();
                session = new VoiceSession(packet.url(), packet.token(), packet.team());
            });
        });
        ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> leave());
        ClientLifecycleEvent.CLIENT_STOPPING.register(client -> leave());
        ClientTickEvent.CLIENT_POST.register(this::tick);
    }

    public Screen settingsScreen(Screen parent) { return new VoiceSettingsScreen(parent, this, talk); }
    public VoiceSettings settings() { return settings; }
    public KeyMapping talkKey() { return talk; }

    public boolean apply(VoiceSettings next) {
        settings = next;
        if (session != null) session.setCapture(false, next.trigger());
        released = false;
        try {
            next.save(settingsFile);
            return true;
        } catch (IOException e) {
            LoggerFactory.getLogger("yoichat").warn("Could not save microphone settings", e);
            return false;
        }
    }

    public void rebind(InputConstants.Key key) {
        bindKey.accept(talk, key);
        talk.setDown(false);
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        released = false;
    }

    private void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.getConnection() == null) {
            if (session != null) {
                session.setCapture(false, settings.trigger());
                session.setNearby(java.util.Set.of());
            }
            released = false;
            return;
        }
        ticks++;
        if (!sentHello && ticks % 10 == 0 && NetworkManager.canServerReceive(VoiceNetwork.Hello.TYPE)) {
            sentHello = true;
            NetworkManager.sendToServer(new VoiceNetwork.Hello());
        }
        if (session == null) return;
        if (!session.isTeam()) {
            nearby.clear();
            for (var player : mc.level.players()) {
                if (player != mc.player && VoiceSound.withinRange(mc.player, player)) {
                    nearby.put(player.getStringUUID(), player);
                }
            }
            session.setNearby(nearby.keySet());
        }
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
        boolean automatic = settings.trigger() == VoiceSettings.Trigger.AUTOMATIC;
        session.setCapture(settings.microphoneEnabled() && ready && inGame && (automatic || (released && down)), settings.trigger());
        if (state != shown || (state == VoiceSession.State.TALKING && ticks % 20 == 0)) {
            mc.player.sendOverlayMessage(Component.translatable("yoichat.state." + state.name().toLowerCase(java.util.Locale.ROOT)));
            shown = state;
        }
        var sounds = mc.getSoundManager();
        session.speakers.forEach((id, pcm) -> {
            Player speaker = nearby.get(id);
            if (pcm.idle() || (!session.isTeam() && speaker == null)) {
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
                if (!session.isTeam()) next.positionAt(speaker);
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
        nearby.clear();
        released = false;
        shown = null;
        interruptions = 0;
        sentHello = false;
    }
}
