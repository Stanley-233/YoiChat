package cn.apisium.yoichat.neoforge;

import cn.apisium.yoichat.YoiChat;
import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.minecraft.VoiceClient;
import cn.apisium.yoichat.minecraft.VoiceSound;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import java.util.concurrent.CompletableFuture;

@Mod(value = YoiChat.ID, dist = Dist.CLIENT)
public final class YoiChatNeoForgeClient {
    public YoiChatNeoForgeClient() { new VoiceClient(NeoVoiceSound::new); }

    private static final class NeoVoiceSound extends VoiceSound {
        NeoVoiceSound(SpeakerPcm pcm) { super(pcm); }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop) {
            return stream();
        }
    }
}
