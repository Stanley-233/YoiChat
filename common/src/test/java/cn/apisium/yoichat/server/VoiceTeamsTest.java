package cn.apisium.yoichat.server;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VoiceTeamsTest {
    private final VoiceTeams teams = new VoiceTeams();
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();
    private final UUID carol = UUID.randomUUID();
    private final Instant now = Instant.ofEpochSecond(1000);

    @Test void externalRostersRotateOnRemovalAndMoveAtomically() {
        var external = new ExternalVoiceTeams();
        var squad = UUID.randomUUID();
        var destination = UUID.randomUUID();
        assertEquals(Set.of(alice), external.update(Map.of(squad, Set.of(alice))));
        var firstRoom = external.room(alice);
        assertEquals(Set.of(bob, carol), external.update(Map.of(squad, Set.of(alice, bob), destination, Set.of(carol))));
        assertEquals(firstRoom, external.room(bob));
        assertEquals(Set.of(), external.update(Map.of(squad, Set.of(bob, alice))));
        var destinationRoom = external.room(carol);
        assertThrows(IllegalArgumentException.class, () -> external.update(Map.of(destination, Set.of(carol, bob))));
        assertEquals(firstRoom, external.room(bob));
        assertEquals(Set.of(alice, bob), external.update(Map.of(destination, Set.of(bob, carol), squad, Set.of(alice))));
        assertEquals(destinationRoom, external.room(bob));
        assertNotEquals(firstRoom, external.room(alice));
        assertEquals(Set.of(bob, carol), external.update(Map.of(destination, Set.of())));
        assertNull(external.room(carol));
        var restart = new ExternalVoiceTeams();
        restart.update(Map.of(squad, Set.of(alice)));
        assertNotEquals(external.room(alice), restart.room(alice));
    }

    @Test void competingInvitesCannotOverwriteOrJoinTheWrongTeam() throws Exception {
        teams.create(alice);
        teams.create(carol);
        teams.invite(alice, bob, false, now);
        assertThrows(VoiceTeams.Rejected.class, () -> teams.invite(carol, bob, false, now));
        assertNull(teams.room(bob));
        assertEquals(alice, teams.accept(bob, now));
        assertEquals(teams.room(alice), teams.room(bob));
        assertNotEquals(teams.room(carol), teams.room(bob));
        assertThrows(VoiceTeams.Rejected.class, () -> teams.dissolve(bob));
        assertEquals(Set.of(alice, bob), teams.dissolve(alice));
        assertNull(teams.room(bob));
    }

    @Test void expiredOrDissolvedInvitationCannotJoinANewRoom() throws Exception {
        teams.create(alice);
        teams.invite(alice, bob, false, now);
        assertThrows(VoiceTeams.Rejected.class, () -> teams.accept(bob, now.plusSeconds(120)));
        teams.invite(alice, bob, false, now.plusSeconds(121));
        var oldRoom = teams.room(alice);
        teams.dissolve(alice);
        teams.create(alice);
        assertNotEquals(oldRoom, teams.room(alice));
        assertThrows(VoiceTeams.Rejected.class, () -> teams.accept(bob, now.plusSeconds(122)));
    }

    @Test void memberDisconnectRotatesTheRoomAndOwnerDisconnectReturnsMembersToPublic() throws Exception {
        teams.create(alice);
        teams.invite(alice, bob, false, now);
        teams.invite(alice, carol, false, now);
        teams.accept(bob, now);
        teams.accept(carol, now);
        var oldRoom = teams.room(bob);
        assertEquals(Set.of(alice, carol), teams.disconnect(bob));
        assertNull(teams.room(bob));
        assertNotEquals(oldRoom, teams.room(alice));
        assertEquals(teams.room(alice), teams.room(carol));
        assertEquals(Set.of(carol), teams.disconnect(alice));
        assertNull(teams.room(carol));
    }

    @Test void declineConsumesInvitationAndCooldownDoesNotReserveRecipient() throws Exception {
        teams.create(alice);
        teams.create(carol);
        teams.invite(alice, bob, false, now);
        assertEquals(alice, teams.decline(bob, now));
        assertThrows(VoiceTeams.Rejected.class, () -> teams.accept(bob, now));
        assertThrows(VoiceTeams.Rejected.class, () -> teams.invite(alice, bob, true, now));
        teams.invite(carol, bob, false, now);
        assertEquals(carol, teams.accept(bob, now));
    }
}
