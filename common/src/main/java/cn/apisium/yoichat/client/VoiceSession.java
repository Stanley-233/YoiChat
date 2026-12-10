package cn.apisium.yoichat.client;

import org.slf4j.LoggerFactory;
import javax.sound.sampled.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

public final class VoiceSession implements AutoCloseable {
    public static final AudioFormat FORMAT = new AudioFormat(48000, 16, 1, true, false);
    // Closing the previous room before joining again also prevents duplicate-identity eviction on a fast rejoin.
    private static final java.util.concurrent.Executor WORKER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("YoiChat voice").factory());
    public enum State { CONNECTING, LISTENING, TALKING, MIC_ERROR, RECONNECTING, FAILED }
    public final ConcurrentHashMap<String, SpeakerPcm> speakers = new ConcurrentHashMap<>();
    private final AtomicLong press = new AtomicLong(); // Odd values are held. Every edge invalidates older work.
    private volatile State state = State.CONNECTING;
    private volatile boolean closed;
    private volatile long interruptions;

    public VoiceSession(String url, String token) {
        WORKER.execute(() -> run(url, token));
    }

    public State state() { return state; }
    public long interruptions() { return interruptions; }

    public void setHeld(boolean held) {
        press.updateAndGet(value -> ((value & 1) != 0) == held ? value : value + 1);
    }

    private void receive(String identity, byte[] pcm) {
        if (closed) return;
        boolean audible = false;
        for (byte sample : pcm) {
            if (sample != 0) { audible = true; break; }
        }
        if (audible) speakers.computeIfAbsent(identity, ignored -> new SpeakerPcm()).offer(pcm, true);
        else {
            var speaker = speakers.get(identity);
            if (speaker != null) speaker.offer(pcm, false);
        }
    }

    private static TargetDataLine openMicrophone() throws LineUnavailableException {
        var line = AudioSystem.getTargetDataLine(FORMAT);
        try {
            line.open(FORMAT, 9600);
            line.start();
            return line;
        } catch (RuntimeException | LineUnavailableException error) {
            line.close();
            throw error;
        }
    }

    private void run(String url, String token) {
        long room = 0;
        TargetDataLine microphone = null;
        long lastPress = -1;
        byte[] frame = new byte[960];
        try {
            if (closed) return;
            NativeVoice.load();
            if (closed) return;
            room = NativeVoice.connect(url, token);
            state = State.LISTENING;
            var log = LoggerFactory.getLogger("yoichat");
            log.info("YoiChat voice connected.");
            NativeVoice.Receiver receiver = this::receive;
            while (!closed) {
                int connection = NativeVoice.drain(room, receiver);
                if (connection == 0) throw new IllegalStateException("LiveKit disconnected");
                if (connection != 1) {
                    if (state != State.RECONNECTING) interruptions++;
                    setHeld(false);
                    state = State.RECONNECTING;
                } else if (state == State.RECONNECTING) state = State.LISTENING;
                long intent = press.get();
                if (intent != lastPress) {
                    lastPress = intent;
                    if (microphone != null) {
                        microphone.close();
                        microphone = null;
                        NativeVoice.transmit(room, false);
                    }
                    if (connection == 1) state = State.LISTENING;
                    if ((intent & 1) != 0 && !closed && connection == 1) {
                        try {
                            microphone = openMicrophone();
                        } catch (IllegalArgumentException | SecurityException | LineUnavailableException error) {
                            state = State.MIC_ERROR;
                            log.warn("Microphone unavailable ({})", error.getClass().getSimpleName());
                        }
                        if (microphone != null && intent == press.get() && !closed) {
                            NativeVoice.transmit(room, true);
                            state = State.TALKING;
                        }
                    }
                }
                while (!closed && microphone != null && intent == press.get() && microphone.available() >= frame.length) {
                    int count = microphone.read(frame, 0, frame.length);
                    if (count != frame.length) break;
                    if (intent == press.get() && !closed) NativeVoice.send(room, frame);
                }
                LockSupport.parkNanos(5_000_000);
            }
        } catch (Exception | LinkageError e) {
            state = State.FAILED;
            LoggerFactory.getLogger("yoichat").warn("YoiChat voice unavailable: {}", e.getMessage());
        } finally {
            if (microphone != null) microphone.close();
            if (room != 0) NativeVoice.close(room);
            speakers.clear();
        }
    }

    @Override public void close() { closed = true; setHeld(false); }
}
