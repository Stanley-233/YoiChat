package cn.apisium.yoichat.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class VoiceInputTest {
    @Test void newAndUpgradedClientsListenUntilTheMicrophoneIsEnabled(@TempDir Path config) throws Exception {
        Path file = config.resolve("yoichat-client.properties");
        assertEquals(new VoiceSettings(false, VoiceSettings.Trigger.PUSH_TO_TALK), VoiceSettings.load(file));
        var enabled = new VoiceSettings(true, VoiceSettings.Trigger.AUTOMATIC);
        enabled.save(file);
        assertEquals(enabled, VoiceSettings.load(file));
        var disabled = new VoiceSettings(false, VoiceSettings.Trigger.AUTOMATIC);
        disabled.save(file);
        assertEquals(disabled, VoiceSettings.load(file));
    }

    @Test void voiceGatePassesTheFirstLoudFrameAndBridgesShortPauses() {
        var gate = new VoiceActivation();
        assertFalse(gate.accepts(frame(0)));
        assertFalse(gate.accepts(frame(400)));
        assertTrue(gate.accepts(frame(-800)));
        for (int i = 0; i < 20; i++) assertTrue(gate.accepts(frame(0)));
        assertTrue(gate.accepts(frame(400)));
        for (int i = 0; i < 25; i++) assertTrue(gate.accepts(frame(0)));
        assertFalse(gate.accepts(frame(0)));
        assertFalse(gate.accepts(frame(400)));
        assertTrue(gate.accepts(frame(Short.MIN_VALUE)));
        assertTrue(gate.accepts(frame(Short.MAX_VALUE)));
    }

    private static byte[] frame(int sample) {
        byte[] pcm = new byte[960];
        for (int i = 0; i < pcm.length; i += 2) {
            pcm[i] = (byte) sample;
            pcm[i + 1] = (byte) (sample >> 8);
        }
        return pcm;
    }
}
