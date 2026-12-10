package cn.apisium.yoichat.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Game-thread projection of an external team's stable identity onto revocable LiveKit rooms. */
public final class ExternalVoiceTeams {
    private record Room(UUID id, Set<UUID> members) {}
    private final Map<UUID, Room> squads = new HashMap<>();
    private final Map<UUID, UUID> players = new HashMap<>();

    public UUID room(UUID player) {
        return players.get(player);
    }

    /** Replace complete rosters for the affected squads together. An empty roster dissolves its squad. */
    public Set<UUID> update(Map<UUID, Set<UUID>> changes) {
        var next = new HashMap<UUID, Room>();
        var previous = new HashMap<UUID, UUID>();
        var incoming = new HashSet<UUID>();
        for (var entry : changes.entrySet()) {
            var members = Set.copyOf(entry.getValue());
            var old = squads.get(entry.getKey());
            if (old != null) {
                for (var player : old.members) previous.put(player, old.id);
            }
            for (var player : members) {
                if (!incoming.add(player)) throw new IllegalArgumentException("Player occurs in two squads");
            }
            if (!members.isEmpty()) {
                var room = old != null && members.containsAll(old.members) ? old.id : UUID.randomUUID();
                next.put(entry.getKey(), new Room(room, members));
            }
        }
        for (var player : incoming) {
            if (players.containsKey(player) && !previous.containsKey(player)) {
                throw new IllegalArgumentException("A move must include both squad rosters");
            }
        }
        changes.keySet().forEach(squads::remove);
        previous.keySet().forEach(players::remove);
        squads.putAll(next);
        next.values().forEach(room -> room.members.forEach(player -> players.put(player, room.id)));
        incoming.addAll(previous.keySet());
        incoming.removeIf(player -> java.util.Objects.equals(previous.get(player), players.get(player)));
        return incoming;
    }
}
