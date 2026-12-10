package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.client.SpeakerPcm;
import cn.apisium.yoichat.client.VoiceSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

public abstract class VoiceSound extends AbstractTickableSoundInstance {
    static final int RANGE = 32;
    private static final SoundEvent VOICE = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("yoichat", "voice"));
    private Player speaker;
    private final SpeakerPcm pcm;
    public boolean plays(SpeakerPcm speaker) { return pcm == speaker; }
    protected VoiceSound(SpeakerPcm pcm) {
        super(VOICE, SoundSource.VOICE, SoundInstance.createUnseededRandom());
        this.pcm = pcm;
        relative = true;
        attenuation = Attenuation.NONE;
    }

    static boolean withinRange(Player listener, Player speaker) {
        return !speaker.isRemoved() && listener.level() == speaker.level() && listener.distanceToSqr(speaker) < RANGE * RANGE;
    }

    void positionAt(Player speaker) {
        this.speaker = speaker;
        relative = false;
        attenuation = Attenuation.LINEAR;
        tick();
    }

    @Override public void tick() {
        if (speaker == null) return; // Team voice stays relative to the listener.
        Player listener = Minecraft.getInstance().player;
        if (listener == null || !withinRange(listener, speaker)) {
            stop();
            return;
        }
        x = speaker.getX();
        y = speaker.getEyeY();
        z = speaker.getZ();
    }

    protected CompletableFuture<AudioStream> stream() {
        return CompletableFuture.completedFuture(new AudioStream() {
            // MC queues four buffers. Its default one-second blocks would delay a live conversation.
            private final ByteBuffer block = ByteBuffer.allocateDirect(2880); // 30 ms
            public AudioFormat getFormat() { return VoiceSession.FORMAT; }
            public ByteBuffer read(int requested) {
                block.clear().limit(Math.min(requested, block.capacity()));
                pcm.read(block);
                return block.flip();
            }
            public void close() {}
        });
    }
}
