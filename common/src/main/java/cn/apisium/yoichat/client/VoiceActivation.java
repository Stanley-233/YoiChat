package cn.apisium.yoichat.client;

/** Volume gate for 10 ms frames of signed, little-endian, 16-bit mono PCM. */
final class VoiceActivation {
    private static final int OPEN_RMS = 550;
    private static final int HOLD_RMS = 350;
    private static final int HANGOVER_FRAMES = 25;
    private int remaining;

    boolean accepts(byte[] frame) {
        long energy = 0;
        for (int i = 0; i < frame.length; i += 2) {
            int sample = (frame[i + 1] << 8) | (frame[i] & 0xff);
            energy += (long) sample * sample;
        }
        int threshold = remaining > 0 ? HOLD_RMS : OPEN_RMS;
        if (energy >= (long) threshold * threshold * (frame.length / 2)) {
            remaining = HANGOVER_FRAMES;
        } else if (remaining > 0) {
            remaining--;
            return true;
        }
        return remaining > 0;
    }
}
