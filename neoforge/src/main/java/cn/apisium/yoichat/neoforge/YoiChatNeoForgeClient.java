package cn.apisium.yoichat.neoforge;

import cn.apisium.yoichat.YoiChat;
import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.minecraft.VoiceClient;
import cn.apisium.yoichat.minecraft.VoiceSound;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyModifier;
import java.util.concurrent.CompletableFuture;

@Mod(value = YoiChat.ID, dist = Dist.CLIENT)
public final class YoiChatNeoForgeClient {
    public YoiChatNeoForgeClient(ModContainer container) {
        var voice = new VoiceClient(NeoVoiceSound::new, (mapping, key) -> {
            mapping.setKeyModifierAndCode(KeyModifier.NONE, key);
            mapping.setKey(key);
        });
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> voice.settingsScreen(parent));
    }

    private static final class NeoVoiceSound extends VoiceSound {
        NeoVoiceSound(SpeakerPcm pcm) { super(pcm); }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop) {
            return stream();
        }
    }
}
