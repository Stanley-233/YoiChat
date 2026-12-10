package cn.apisium.yoichat.client;

import java.nio.ByteBuffer;

/** A bounded mono PCM queue between the LiveKit worker and the Minecraft sound thread. */
public final class SpeakerPcm {
    private final byte[] ring = new byte[19200]; // 200 ms
    private int head;
    private int size;
    private volatile long lastFrame = System.nanoTime();

    public synchronized void offer(byte[] pcm, boolean audible) {
        int count = Math.min(pcm.length, ring.length);
        int overflow = Math.max(0, size + count - ring.length);
        head = (head + overflow) % ring.length;
        size -= overflow;
        int tail = (head + size) % ring.length;
        int first = Math.min(count, ring.length - tail);
        System.arraycopy(pcm, pcm.length - count, ring, tail, first);
        System.arraycopy(pcm, pcm.length - count + first, ring, 0, count - first);
        size += count;
        if (audible) lastFrame = System.nanoTime();
    }

    public boolean idle() { return System.nanoTime() - lastFrame > 600_000_000L; }

    public synchronized void read(ByteBuffer dest) {
        int count = Math.min(size, dest.remaining());
        int first = Math.min(count, ring.length - head);
        dest.put(ring, head, first);
        dest.put(ring, 0, count - first);
        head = (head + count) % ring.length;
        size -= count;
        while (dest.hasRemaining()) dest.put((byte) 0);
    }
}
