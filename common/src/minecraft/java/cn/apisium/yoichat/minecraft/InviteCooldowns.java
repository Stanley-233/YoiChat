package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.YoiChat;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.CommandStorage;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

final class InviteCooldowns {
    private static final Pattern DURATION = Pattern.compile("([0-9]+)([smhd]?)");
    private static final SimpleCommandExceptionType INVALID = new SimpleCommandExceptionType(
            Component.translatable("yoichat.team.invalid_duration"));

    static long expiresAt(String duration, long now) throws CommandSyntaxException {
        var parts = DURATION.matcher(duration);
        if (!parts.matches()) throw INVALID.create();
        long unit = switch (parts.group(2)) {
            case "m" -> 60_000;
            case "h" -> 3_600_000;
            case "d" -> 86_400_000;
            default -> 1_000;
        };
        try {
            return Math.addExact(now, Math.multiplyExact(Long.parseLong(parts.group(1)), unit));
        } catch (NumberFormatException | ArithmeticException e) {
            throw INVALID.create();
        }
    }

    private static Identifier key(UUID recipient) {
        return Identifier.fromNamespaceAndPath(YoiChat.ID, "invite_cooldowns/" + recipient);
    }

    static boolean blocked(CommandStorage storage, UUID recipient, UUID sender, long now) {
        return storage.get(key(recipient)).getLongOr(sender.toString(), 0) > now;
    }

    static void block(CommandStorage storage, UUID recipient, UUID sender, long until, long now) {
        if (until == now) return;
        var key = key(recipient);
        var entries = storage.get(key).copy();
        for (var id : List.copyOf(entries.keySet())) {
            if (entries.getLongOr(id, 0) <= now) entries.remove(id);
        }
        entries.putLong(sender.toString(), until);
        storage.set(key, entries);
    }
}
