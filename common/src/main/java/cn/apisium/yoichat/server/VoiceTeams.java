package cn.apisium.yoichat.server;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Temporary voice teams. All changes run on the Minecraft server thread. */
public final class VoiceTeams {
    private static final class Team {
        final UUID owner;
        final Set<UUID> members = new HashSet<>();
        UUID room = UUID.randomUUID();

        Team(UUID owner) {
            this.owner = owner;
            members.add(owner);
        }
    }

    private record Invitation(UUID owner, Instant expires) {}
    private final Map<UUID, Team> memberships = new HashMap<>();
    private final Map<UUID, Invitation> incoming = new HashMap<>();

    public static final class Rejected extends Exception {
        private Rejected(String reason) { super(reason); }
    }

    public UUID room(UUID player) {
        var team = memberships.get(player);
        return team == null ? null : team.room;
    }

    public boolean isOwner(UUID player) {
        var team = memberships.get(player);
        return team != null && team.owner.equals(player);
    }

    public void create(UUID player) throws Rejected {
        if (memberships.containsKey(player)) throw new Rejected("already_member");
        incoming.remove(player);
        memberships.put(player, new Team(player));
    }

    public void invite(UUID sender, UUID target, boolean blocked, Instant now) throws Rejected {
        if (!isOwner(sender)) throw new Rejected("owner_only");
        if (sender.equals(target)) throw new Rejected("self_invite");
        if (memberships.containsKey(target)) throw new Rejected("target_member");
        if (blocked) throw new Rejected("blocked");
        if (pending(target, now) != null) throw new Rejected("target_pending");
        incoming.put(target, new Invitation(sender, now.plusSeconds(120)));
    }

    private Invitation pending(UUID player, Instant now) {
        var invite = incoming.get(player);
        if (invite != null && !now.isBefore(invite.expires)) {
            incoming.remove(player);
            return null;
        }
        return invite;
    }

    public UUID decline(UUID player, Instant now) throws Rejected {
        var invite = pending(player, now);
        if (invite == null) throw new Rejected("no_invite");
        incoming.remove(player);
        return invite.owner;
    }

    public UUID accept(UUID player, Instant now) throws Rejected {
        if (memberships.containsKey(player)) throw new Rejected("already_member");
        var invite = pending(player, now);
        if (invite == null) throw new Rejected("no_invite");
        var team = memberships.get(invite.owner);
        incoming.remove(player);
        team.members.add(player);
        memberships.put(player, team);
        return team.owner;
    }

    public Set<UUID> dissolve(UUID owner) throws Rejected {
        if (!isOwner(owner)) throw new Rejected("owner_only");
        return disband(memberships.get(owner));
    }

    private Set<UUID> disband(Team team) {
        incoming.values().removeIf(invite -> invite.owner.equals(team.owner));
        team.members.forEach(memberships::remove);
        return Set.copyOf(team.members);
    }

    /** Remaining players need a fresh ticket when a former member still holds a token for the old room. */
    public Set<UUID> disconnect(UUID player) {
        incoming.remove(player);
        var team = memberships.remove(player);
        if (team == null) return Set.of();
        team.members.remove(player);
        if (team.owner.equals(player)) return disband(team);
        team.room = UUID.randomUUID();
        return Set.copyOf(team.members);
    }
}
