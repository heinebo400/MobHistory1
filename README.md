# Mob History — Fabric 1.21.11

A client-side utility that periodically records mob entities currently loaded by your client.

## Controls
- Press **K** to toggle automatic scanning on/off (one scan per second).
- Press **J** to clear the saved flagged-chunk list.
- The first scan establishes a baseline. Later scans flag chunks containing newly observed mob UUIDs.

## Data files
Saved under `.minecraft/config/mob-history/`:
- `latest-snapshot.json` — most recent loaded-mob snapshot.
- `scan-history.jsonl` — one summary record per scan.
- `flagged-chunks.json` — packed chunk coordinates flagged by later scans.

## Important limitations
- The mod only sees mobs currently loaded on your client. It cannot inspect unloaded chunks or server history.
- A newly observed mob can have spawned naturally, moved into loaded range, or respawned. It does **not** prove that a player was nearby.
- This version records flagged chunk coordinates; it does not yet draw chunk outlines.
- Automatic random teleport is not included. Server command syntax and server rules vary, so the mod does not send repeated teleport commands.
- Entity UUIDs can change across respawns or server restarts.
- Use only where client-side mods and scanning are allowed by the server.

## Build
Requires Java 21 and internet access for Gradle dependencies:

```bash
gradle build
```

The JAR will be in `build/libs/`.
