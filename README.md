# Mob History — Fabric 1.21.11

A client-side utility that saves snapshots of **currently loaded mob entities** and compares them with the previous scan.

## Controls
- Press **K** to scan and save a snapshot.
- The first scan creates a baseline. Later scans report how many mob entities are new or no longer present compared with the previous scan.

## Data files
Saved under `.minecraft/config/mob-history/`:
- `latest-snapshot.json` — most recent mob snapshot (used as the next baseline).
- `scan-history.jsonl` — one summary record per scan.

## Important limitations
- This only sees mobs currently loaded on your client. It cannot inspect unloaded chunks or server history.
- Mobs naturally move, despawn, and respawn. Differences do **not** establish that a player visited an area.
- Entity UUIDs may change across respawns or server restarts.
- Use only where client-side mods and scanning are allowed by the server.

## Build
Requires Java 21 and internet access for Gradle dependencies:

```bash
gradle build
```

The jar will be in `build/libs/`.
