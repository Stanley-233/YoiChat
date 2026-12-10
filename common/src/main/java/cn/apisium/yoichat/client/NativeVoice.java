package cn.apisium.yoichat.client;

import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class NativeVoice {
    private static boolean loaded;
    private NativeVoice() {}

    static synchronized void load() throws IOException {
        if (loaded) return;
        String osName = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String os = osName.contains("windows") ? "windows" : osName.contains("mac") ? "macos" : "linux";
        String arch = switch (System.getProperty("os.arch")) {
            case "amd64", "x86_64" -> "x64";
            case "aarch64", "arm64" -> "arm64";
            default -> throw new IOException("Unsupported CPU");
        };
        String platform = os + "-" + arch;
        String resources = "/natives/" + platform + "/";
        Path cache;
        try (var id = NativeVoice.class.getResourceAsStream(resources + "bundle-id")) {
            if (id == null) throw new IOException("This YoiChat jar has no native libraries for " + platform);
            String hash = new String(id.readNBytes(65), StandardCharsets.US_ASCII);
            if (!hash.matches("[0-9a-f]{64}")) throw new IOException("Invalid native bundle ID");
            cache = Path.of(System.getProperty("user.home"), ".cache", "yoichat", platform, hash);
            Files.createDirectories(cache);
        }
        String[] libs = {"livekit_ffi", "livekit", "yoichat"};
        for (String lib : libs) {
            String name = System.mapLibraryName(lib);
            Path target = cache.resolve(name);
            if (Files.notExists(target)) {
                Path temp = Files.createTempFile(cache, "extract-", ".tmp");
                try (var stream = NativeVoice.class.getResourceAsStream(resources + name)) {
                    if (stream == null) throw new IOException("Missing native library " + name);
                    Files.copy(stream, temp, StandardCopyOption.REPLACE_EXISTING);
                    try { Files.move(temp, target); }
                    catch (FileAlreadyExistsException concurrentExtraction) { /* another client finished */ }
                } finally { Files.deleteIfExists(temp); }
            }
            System.load(target.toAbsolutePath().toString());
        }
        loaded = true;
    }

    interface Receiver { void receive(String identity, byte[] pcm); }
    static native long connect(String url, String token, boolean team);
    static native void setNearby(long handle, String[] identities);
    static native void transmit(long handle, boolean on);
    static native void send(long handle, byte[] pcm);
    static native int drain(long handle, Receiver sink);
    static native void close(long handle);
}
