package cn.apisium.yoichat.client;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Properties;

public record VoiceSettings(boolean microphoneEnabled, Trigger trigger) {
    public enum Trigger { PUSH_TO_TALK, AUTOMATIC }
    public static final VoiceSettings DEFAULT = new VoiceSettings(false, Trigger.PUSH_TO_TALK);

    public static VoiceSettings load(Path file) throws IOException {
        if (Files.notExists(file)) return DEFAULT;
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return new VoiceSettings(Boolean.parseBoolean(properties.getProperty("microphone_enabled")),
                Trigger.valueOf(properties.getProperty("trigger", "push_to_talk").toUpperCase(Locale.ROOT)));
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "yoichat-client-", ".tmp");
        try {
            Files.writeString(temporary, "microphone_enabled=" + microphoneEnabled
                    + "\ntrigger=" + trigger.name().toLowerCase(Locale.ROOT) + "\n");
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
