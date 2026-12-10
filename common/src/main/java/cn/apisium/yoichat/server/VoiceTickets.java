package cn.apisium.yoichat.server;

import com.google.gson.JsonObject;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Base64;
import java.util.Properties;
import java.util.UUID;

public final class VoiceTickets {
    private static final Base64.Encoder BASE64 = Base64.getUrlEncoder().withoutPadding();
    private final String endpoint;
    private final String key;
    private final String room;
    private final SecretKeySpec secret;

    private VoiceTickets(Properties config) {
        endpoint = required(config, "url");
        URI uri;
        try { uri = URI.create(endpoint); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("Invalid LiveKit endpoint URL"); }
        if (uri.getHost() == null || !("wss".equals(uri.getScheme()) || "ws".equals(uri.getScheme()))
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalArgumentException("url must be a ws:// or wss:// LiveKit endpoint");
        }
        key = required(config, "api_key");
        room = required(config, "room");
        secret = new SecretKeySpec(required(config, "api_secret").getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    private static String required(Properties config, String name) {
        String value = config.getProperty(name, "").strip();
        if (value.isEmpty()) throw new IllegalArgumentException("Missing " + name);
        return value;
    }

    public static VoiceTickets load(Path file) throws IOException {
        if (Files.notExists(file)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, """
                    # Set the endpoint reachable by players, then restart the Minecraft server.
                    url=
                    api_key=
                    api_secret=
                    room=yoichat-%s
                    """.formatted(UUID.randomUUID()));
            return null;
        }
        Properties config = new Properties();
        try (var reader = Files.newBufferedReader(file)) { config.load(reader); }
        return config.getProperty("url", "").isBlank() ? null : new VoiceTickets(config);
    }

    public String endpoint() { return endpoint; }

    public String issue(UUID player) {
        return issue(player, null);
    }

    public String issue(UUID player, UUID teamRoom) {
        JsonObject grant = new JsonObject();
        grant.addProperty("room", teamRoom == null ? room : room + "-team-" + teamRoom);
        grant.addProperty("roomJoin", true);
        grant.addProperty("canSubscribe", true);
        grant.addProperty("canPublish", true);
        grant.addProperty("canPublishData", false);
        var sources = new com.google.gson.JsonArray();
        sources.add("microphone");
        grant.add("canPublishSources", sources);
        JsonObject claims = new JsonObject();
        claims.addProperty("iss", key);
        claims.addProperty("sub", player.toString());
        claims.addProperty("exp", Instant.now().plusSeconds(300).getEpochSecond());
        claims.add("video", grant);
        String signed = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}") + "." + encode(claims.toString());
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(secret);
            return signed + "." + BASE64.encodeToString(mac.doFinal(signed.getBytes(StandardCharsets.US_ASCII)));
        } catch (GeneralSecurityException e) { throw new IllegalStateException("Cannot sign voice ticket", e); }
    }

    private static String encode(String text) { return BASE64.encodeToString(text.getBytes(StandardCharsets.UTF_8)); }
}
