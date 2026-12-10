package cn.apisium.yoichat.minecraft;

import cn.apisium.yoichat.server.VoiceTeams;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.util.List;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

final class TeamCommands {
    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(literal("yoichat").requires(CommandSourceStack::isPlayer)
                .then(literal("create").executes(playerCommand(TeamCommands::create)))
                .then(literal("invite").then(argument("player", EntityArgument.player())
                        .executes(playerCommand(TeamCommands::invite))))
                .then(literal("dissolve").executes(playerCommand(TeamCommands::dissolve)))
                .then(literal("accept").executes(playerCommand(TeamCommands::accept)))
                .then(literal("decline").executes(playerCommand((ctx, player) -> decline(ctx, player, "0")))
                        .then(argument("duration", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(List.of("0", "30s", "5m", "1h", "1d"), builder))
                                .executes(playerCommand((ctx, player) -> decline(ctx, player, StringArgumentType.getString(ctx, "duration")))))));
    }

    private interface Action {
        void run(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws CommandSyntaxException, VoiceTeams.Rejected;
    }

    private static Command<CommandSourceStack> playerCommand(Action action) {
        return ctx -> {
            var player = ctx.getSource().getPlayerOrException();
            if (VoiceNetwork.teamCommand() != null) throw new SimpleCommandExceptionType(Component.translatableWithFallback(
                    "yoichat.team.managed", "Manage your voice team with %s.", VoiceNetwork.teamCommand())).create();
            if (!VoiceNetwork.ready(player)) throw new SimpleCommandExceptionType(Component.translatableWithFallback(
                    "yoichat.team.unavailable", "Voice is unavailable. Check the server configuration and client mod.")).create();
            try {
                action.run(ctx, player);
            } catch (VoiceTeams.Rejected e) {
                throw new SimpleCommandExceptionType(message(e.getMessage())).create();
            }
            return Command.SINGLE_SUCCESS;
        };
    }

    static Component message(String key, Object... args) {
        return Component.translatable("yoichat.team." + key, args);
    }

    private static void create(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws VoiceTeams.Rejected {
        VoiceNetwork.teams().create(player.getUUID());
        VoiceNetwork.sendRoom(player);
        player.sendSystemMessage(message("created"));
    }

    private static void invite(CommandContext<CommandSourceStack> ctx, ServerPlayer owner) throws CommandSyntaxException, VoiceTeams.Rejected {
        var target = EntityArgument.getPlayer(ctx, "player");
        if (!VoiceNetwork.ready(target)) throw new SimpleCommandExceptionType(message("target_unavailable")).create();
        var now = Instant.now();
        var storage = ctx.getSource().getServer().getCommandStorage();
        var blocked = InviteCooldowns.blocked(storage, target.getUUID(), owner.getUUID(), now.toEpochMilli());
        VoiceNetwork.teams().invite(owner.getUUID(), target.getUUID(), blocked, now);
        target.sendSystemMessage(message("invitation", owner.getName()));
        owner.sendSystemMessage(message("sent", target.getName()));
    }

    private static void accept(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws VoiceTeams.Rejected {
        var ownerId = VoiceNetwork.teams().accept(player.getUUID(), Instant.now());
        VoiceNetwork.sendRoom(player);
        var owner = ctx.getSource().getServer().getPlayerList().getPlayer(ownerId);
        if (owner != null) {
            player.sendSystemMessage(message("joined", owner.getName()));
            owner.sendSystemMessage(message("accepted", player.getName()));
        }
    }

    private static void decline(CommandContext<CommandSourceStack> ctx, ServerPlayer player, String duration)
            throws VoiceTeams.Rejected, CommandSyntaxException {
        var now = Instant.now();
        long until = InviteCooldowns.expiresAt(duration, now.toEpochMilli());
        var sender = VoiceNetwork.teams().decline(player.getUUID(), now);
        var server = ctx.getSource().getServer();
        InviteCooldowns.block(server.getCommandStorage(), player.getUUID(), sender, until, now.toEpochMilli());
        String displayDuration = Character.isDigit(duration.charAt(duration.length() - 1)) ? duration + "s" : duration;
        player.sendSystemMessage(until == now.toEpochMilli() ? message("declined") : message("declined_timed", displayDuration));
        var owner = server.getPlayerList().getPlayer(sender);
        if (owner != null) owner.sendSystemMessage(message("declined_by", player.getName()));
    }

    private static void dissolve(CommandContext<CommandSourceStack> ctx, ServerPlayer player) throws VoiceTeams.Rejected {
        var members = VoiceNetwork.teams().dissolve(player.getUUID());
        for (var id : members) {
            var member = ctx.getSource().getServer().getPlayerList().getPlayer(id);
            if (member != null) {
                VoiceNetwork.sendRoom(member);
                member.sendSystemMessage(message("dissolved"));
            }
        }
    }
}
