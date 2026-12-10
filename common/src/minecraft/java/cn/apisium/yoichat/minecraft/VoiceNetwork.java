package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.YoiChat;
import cn.apisium.yoichat.server.VoiceTickets;
import cn.apisium.yoichat.server.VoiceTeams;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.networking.NetworkManager;
import dev.architectury.platform.Platform;
import dev.architectury.utils.Env;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.util.HashSet;
import java.util.UUID;

public final class VoiceNetwork {
    private static VoiceTickets tickets;
    private static VoiceTeams teams = new VoiceTeams();
    private static final HashSet<UUID> issued = new HashSet<>();

    static VoiceTeams teams() { return teams; }

    static boolean ready(ServerPlayer player) { return tickets != null && issued.contains(player.getUUID()); }

    static void sendRoom(ServerPlayer player) {
        var team = teams.room(player.getUUID());
        NetworkManager.sendToPlayer(player, new Join(tickets.endpoint(), tickets.issue(player.getUUID(), team), team != null));
    }
    public record Hello() implements CustomPacketPayload {
        public static final Type<Hello> TYPE = new Type<>(Identifier.fromNamespaceAndPath(YoiChat.ID, "hello_v2"));
        public Type<Hello> type() { return TYPE; }
    }
    public record Join(String url, String token, boolean team) implements CustomPacketPayload {
        public static final Type<Join> TYPE = new Type<>(Identifier.fromNamespaceAndPath(YoiChat.ID, "join_v2"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Join> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(2048), Join::url, ByteBufCodecs.stringUtf8(8192), Join::token,
                ByteBufCodecs.BOOL, Join::team, Join::new);
        public Type<Join> type() { return TYPE; }
        @Override public String toString() { return "YoiChat join ticket"; }
    }

    public static void register() {
        CommandRegistrationEvent.EVENT.register((dispatcher, context, selection) -> TeamCommands.register(dispatcher));
        if (Platform.getEnvironment() == Env.SERVER) NetworkManager.registerS2CPayloadType(Join.TYPE, Join.CODEC);
        NetworkManager.registerC2S(Hello.TYPE, StreamCodec.unit(new Hello()), (hello, context) -> context.queue(() -> {
            if (tickets != null && context.getPlayer() instanceof ServerPlayer player && issued.add(player.getUUID())) {
                sendRoom(player);
            }
        }));
        LifecycleEvent.SERVER_STARTING.register(server -> {
            var config = Platform.getConfigFolder().resolve("yoichat.properties");
            try {
                tickets = VoiceTickets.load(config);
                if (tickets == null) LoggerFactory.getLogger(YoiChat.ID).info("Set up {} to enable voice.", config);
            } catch (IOException | IllegalArgumentException e) {
                LoggerFactory.getLogger(YoiChat.ID).error("Cannot load voice config at {}: {}", config, e.getMessage());
            }
        });
        PlayerEvent.PLAYER_QUIT.register(player -> {
            issued.remove(player.getUUID());
            boolean disbanded = teams.isOwner(player.getUUID());
            var others = teams.disconnect(player.getUUID());
            for (var id : others) {
                var member = player.level().getServer().getPlayerList().getPlayer(id);
                if (member != null && ready(member)) {
                    sendRoom(member);
                    member.sendSystemMessage(disbanded ? TeamCommands.message("owner_left", player.getName())
                            : TeamCommands.message("member_left", player.getName()));
                }
            }
        });
        LifecycleEvent.SERVER_STOPPING.register(server -> { teams = new VoiceTeams(); issued.clear(); });
        LifecycleEvent.SERVER_STOPPED.register(server -> { tickets = null; issued.clear(); });
    }
}
