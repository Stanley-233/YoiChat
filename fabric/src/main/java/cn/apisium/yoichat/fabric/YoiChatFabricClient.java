package cn.apisium.yoichat.fabric;

import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.client.VoiceSettings;
import com.mojang.blaze3d.platform.InputConstants;
import cn.apisium.yoichat.minecraft.VoiceClient;
import cn.apisium.yoichat.minecraft.VoiceSound;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.sounds.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import java.util.concurrent.CompletableFuture;

public final class YoiChatFabricClient implements ClientModInitializer {
    static VoiceClient voice;
    @Override public void onInitializeClient() { voice = new VoiceClient(FabricVoiceSound::new, KeyMapping::setKey); }

    public static boolean microphoneEnabled() { return voice.settings().microphoneEnabled(); }
    public static boolean automatic() { return voice.settings().trigger() == VoiceSettings.Trigger.AUTOMATIC; }
    public static boolean configure(boolean enabled, boolean automatic) {
        return voice.apply(new VoiceSettings(enabled,
                automatic ? VoiceSettings.Trigger.AUTOMATIC : VoiceSettings.Trigger.PUSH_TO_TALK));
    }
    public static KeyMapping talkKey() { return voice.talkKey(); }
    public static void rebind(InputConstants.Key key) { voice.rebind(key); }

    private static final class FabricVoiceSound extends VoiceSound implements FabricSoundInstance {
        FabricVoiceSound(SpeakerPcm pcm) { super(pcm); }
        @Override public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library, Identifier id, boolean loop) {
            return stream();
        }
    }
}
