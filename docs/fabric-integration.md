# Fabric integration on Minecraft 26.3

YoiChat exposes versioned Fabric Loader method entrypoints. A consumer can resolve each entrypoint with a public
single-method interface matching the signature below, selecting the provider with mod ID `yoichat`.
Resolve a complete set for the relevant side before enabling that feature. Older releases expose no v1 entrypoints.

| Client entrypoint | Method signature |
| --- | --- |
| `yoichat:microphone_v1` | `boolean get()` |
| `yoichat:automatic_v1` | `boolean get()` |
| `yoichat:configure_v1` | `boolean set(boolean microphoneEnabled, boolean automatic)` |
| `yoichat:talk_key_v1` | `KeyMapping get()` |
| `yoichat:rebind_v1` | `void set(InputConstants.Key key)` |

Call the client methods on the game thread after client initialization. The settings apply immediately.
The configure result reports whether the settings were saved. Use the key mapping for display and the rebind
entrypoint for changes so YoiChat resets capture and saves the binding.

| Server entrypoint | Method signature |
| --- | --- |
| `yoichat:manage_teams_v1` | `void start(MinecraftServer server, String managementCommand)` |
| `yoichat:update_teams_v1` | `void update(MinecraftServer server, Map<UUID, Set<UUID>> rosters)` |

Claim team management once per server at startup, before players join. On the server thread, submit the complete
initial roster once storage is ready, including an empty map for a new world. Pending handshakes then receive tickets.
Keys are stable squad UUIDs and values are the complete member account UUIDs, including offline members.
For later changes, send only affected squads. Include both squads in one update for a move, and an empty set for a
dissolved squad. Removing a member rotates the remaining team's LiveKit room. Repeated identical rosters preserve
active calls. YoiChat clears the projection when the Minecraft server stops.
