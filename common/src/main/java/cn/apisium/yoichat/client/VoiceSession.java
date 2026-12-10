package cn.apisium.yoichat.client;

import org.slf4j.LoggerFactory;
import javax.sound.sampled.*;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.LockSupport;

public final class VoiceSession implements AutoCloseable {
    public static final AudioFormat FORMAT = new AudioFormat(48000, 16, 1, true, false);
    // Closing the previous room before joining again also prevents duplicate-identity eviction on a fast rejoin.
    private static final java.util.concurrent.Executor WORKER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("YoiChat voice").factory());
    public enum State { CONNECTING, LISTENING, TALKING, MIC_ERROR, RECONNECTING, FAILED }
    public final ConcurrentHashMap<String, SpeakerPcm> speakers = new ConcurrentHashMap<>();
    private record Capture(boolean enabled, VoiceSettings.Trigger trigger) {}
    private static final Capture OFF = new Capture(false, VoiceSettings.Trigger.PUSH_TO_TALK);
    private volatile Capture capture = OFF;
    private volatile Set<String> nearby = Set.of();
    private final boolean team;
    private volatile State state = State.CONNECTING;
    private volatile boolean closed;
    private volatile long interruptions;

    public VoiceSession(String url, String token, boolean team) {
        this.team = team;
        WORKER.execute(() -> run(url, token));
    }

    public State state() { return state; }
    public long interruptions() { return interruptions; }
    public boolean isTeam() { return team; }

    public void setCapture(boolean enabled, VoiceSettings.Trigger trigger) {
        var current = capture;
        if (!enabled) capture = OFF;
        else if (!current.enabled || current.trigger != trigger) capture = new Capture(true, trigger);
    }

    public void setNearby(Set<String> identities) {
        if (!nearby.equals(identities)) nearby = Set.copyOf(identities);
    }

    private void receive(String identity, byte[] pcm) {
        if (closed || (!team && !nearby.contains(identity))) return;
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
        Capture lastCapture = null;
        Set<String> appliedNearby = null;
        boolean transmitting = false;
        VoiceActivation activation = new VoiceActivation();
        byte[] frame = new byte[960];
        try {
            if (closed) return;
            NativeVoice.load();
            if (closed) return;
            room = NativeVoice.connect(url, token, team);
            state = State.LISTENING;
            var log = LoggerFactory.getLogger("yoichat");
            log.info("YoiChat voice connected.");
            NativeVoice.Receiver receiver = this::receive;
            while (!closed) {
                int connection = NativeVoice.drain(room, receiver);
                if (connection == 0) throw new IllegalStateException("LiveKit disconnected");
                if (connection != 1) {
                    if (state != State.RECONNECTING) interruptions++;
                    capture = OFF;
                    appliedNearby = null;
                    state = State.RECONNECTING;
                } else if (state == State.RECONNECTING) state = State.LISTENING;
                var audience = nearby;
                if (!team && connection == 1 && audience != appliedNearby) {
                    NativeVoice.setNearby(room, audience.toArray(String[]::new));
                    appliedNearby = audience;
                }
                Capture intent = capture;
                if (intent != lastCapture) {
                    lastCapture = intent;
                    if (microphone != null) {
                        microphone.close();
                        microphone = null;
                    }
                    if (transmitting) {
                        NativeVoice.transmit(room, false);
                        transmitting = false;
                    }
                    if (connection == 1) state = State.LISTENING;
                    if (intent.enabled && !closed && connection == 1) {
                        activation = new VoiceActivation();
                        try {
                            microphone = openMicrophone();
                        } catch (IllegalArgumentException | SecurityException | LineUnavailableException error) {
                            state = State.MIC_ERROR;
                            log.warn("Microphone unavailable ({})", error.getClass().getSimpleName());
                        }
                    }
                }
                while (!closed && connection == 1 && microphone != null && intent == capture
                        && (team || appliedNearby == nearby) && microphone.available() >= frame.length) {
                    int count = microphone.read(frame, 0, frame.length);
                    if (count != frame.length || intent != capture || closed) break;
                    boolean send = intent.trigger == VoiceSettings.Trigger.PUSH_TO_TALK || activation.accepts(frame);
                    if (send != transmitting) {
                        NativeVoice.transmit(room, send);
                        transmitting = send;
                        state = send ? State.TALKING : State.LISTENING;
                    }
                    if (send && intent == capture && !closed) NativeVoice.send(room, frame);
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

    @Override public void close() { closed = true; capture = OFF; }
}
