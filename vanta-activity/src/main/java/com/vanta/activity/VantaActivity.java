package com.vanta.activity;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Map;
import java.util.HashMap;
import java.util.Locale;

public class VantaActivity extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Integer> rangeChunks = sgGeneral.add(new IntSetting.Builder()
        .name("range-chunks")
        .description("Horizontal radius around you, measured in chunks. Only client-loaded mobs can be listed.")
        .defaultValue(15)
        .range(1, 32)
        .sliderRange(1, 32)
        .build()
    );

    private final Setting<Integer> maxEntries = sgGeneral.add(new IntSetting.Builder()
        .name("max-mobs")
        .description("Maximum number of nearby loaded mobs shown in the HUD.")
        .defaultValue(8)
        .range(1, 30)
        .sliderRange(1, 20)
        .build()
    );

    private final Setting<Boolean> showUuid = sgGeneral.add(new BoolSetting.Builder()
        .name("show-mob-uuid")
        .description("Shows a shortened UUID for each listed mob.")
        .defaultValue(false)
        .build()
    );

    private final Setting<Boolean> showNetworkId = sgGeneral.add(new BoolSetting.Builder()
        .name("show-entity-id")
        .description("Shows the temporary client entity ID for each listed mob.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> anomalyMobThreshold = sgGeneral.add(new IntSetting.Builder()
        .name("chunk-mob-anomaly-threshold")
        .description("Flags loaded chunks with at least this many mobs. This is an activity anomaly, not proof of a player.")
        .defaultValue(5)
        .range(2, 30)
        .sliderRange(2, 15)
        .build()
    );

    private final Setting<Boolean> renderAnomalyChunks = sgGeneral.add(new BoolSetting.Builder()
        .name("render-flagged-chunks")
        .description("Draws a filled, outlined vertical column over each loaded chunk that meets the mob anomaly threshold.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> autoRtp = sgGeneral.add(new BoolSetting.Builder()
        .name("auto-rtp")
        .description("Periodically sends RTP until another player is present in a nearby client-loaded chunk.")
        .defaultValue(false)
        .build()
    );

    private final Setting<String> rtpCommand = sgGeneral.add(new StringSetting.Builder()
        .name("rtp-command")
        .description("Server RTP command without the leading slash.")
        .defaultValue("rtp")
        .build()
    );

    private final Setting<Integer> rtpInterval = sgGeneral.add(new IntSetting.Builder()
        .name("rtp-interval-seconds")
        .description("Minimum time between RTP command attempts.")
        .defaultValue(30)
        .range(5, 300)
        .sliderRange(5, 120)
        .build()
    );

    private final List<String> hudLines = new ArrayList<>();
    private final Set<String> flaggedChunks = new LinkedHashSet<>();
    private final Map<String, Integer> mobCountsByChunk = new HashMap<>();
    private int rtpTicks;
    private boolean rtpPausedByFlag;
    private int nearbyMobCount;
    private int tickDelay;

    public VantaActivity() {
        super(VantaAddon.CATEGORY, "vanta-activity", "Analyzes loaded mob activity by chunk and flags chunks containing loaded players. Mob anomalies are not proof of players.");
    }

    @Override
    public void onActivate() {
        tickDelay = 0;
        nearbyMobCount = 0;
        hudLines.clear();
        flaggedChunks.clear();
        mobCountsByChunk.clear();
        rtpTicks = 0;
        rtpPausedByFlag = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null || mc.player == null) {
            nearbyMobCount = 0;
            hudLines.clear();
            flaggedChunks.clear();
            mobCountsByChunk.clear();
            rtpTicks = 0;
            return;
        }

        if (++tickDelay < 5) return;
        tickDelay = 0;

        double radius = rangeChunks.get() * 16.0;
        double radiusSquared = radius * radius;
        List<MobEntry> found = new ArrayList<>();
        flaggedChunks.clear();
        mobCountsByChunk.clear();

        // Use the world's player list for player flags rather than the render-entity iterator.
        for (Player player : mc.level.players()) {
            if (player == mc.player || !player.isAlive()) continue;
            double distanceSquared = mc.player.distanceToSqr(player);
            if (distanceSquared > radiusSquared) continue;

            int chunkX = player.blockPosition().getX() >> 4;
            int chunkZ = player.blockPosition().getZ() >> 4;
            flaggedChunks.add(chunkX + ", " + chunkZ);
        }

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive()) continue;

            double distanceSquared = mc.player.distanceToSqr(mob);
            if (distanceSquared > radiusSquared) continue;

            int mobChunkX = mob.blockPosition().getX() >> 4;
            int mobChunkZ = mob.blockPosition().getZ() >> 4;
            String mobChunkKey = mobChunkX + ", " + mobChunkZ;
            mobCountsByChunk.merge(mobChunkKey, 1, Integer::sum);

            found.add(new MobEntry(
                BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString(),
                mob.getId(),
                mob.getUUID().toString(),
                mob.blockPosition().getX(),
                mob.blockPosition().getY(),
                mob.blockPosition().getZ(),
                Math.sqrt(distanceSquared)
            ));
        }

        found.sort(Comparator.comparingDouble(MobEntry::distance));
        nearbyMobCount = found.size();
        hudLines.clear();

        hudLines.add("Loaded mobs: " + nearbyMobCount + " | Range: " + rangeChunks.get() + " chunks");

        List<String> anomalyChunks = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : mobCountsByChunk.entrySet()) {
            if (entry.getValue() >= anomalyMobThreshold.get()) {
                anomalyChunks.add(entry.getKey() + " (" + entry.getValue() + " mobs)");
            }
        }
        anomalyChunks.sort(String::compareTo);
        if (anomalyChunks.isEmpty()) {
            hudLines.add("Flagged activity chunks: none (mob threshold " + anomalyMobThreshold.get() + ")");
        } else {
            hudLines.add("FLAGGED ACTIVITY CHUNKS: " + String.join("; ", anomalyChunks));
        }

        if (flaggedChunks.isEmpty()) {
            hudLines.add("Player flags: none in loaded chunks");
        } else {
            hudLines.add("Player-present chunks: " + String.join("; ", flaggedChunks));
        }

        int limit = Math.min(maxEntries.get(), found.size());
        for (int i = 0; i < limit; i++) {
            MobEntry mob = found.get(i);
            StringBuilder line = new StringBuilder();
            line.append(mob.type()).append("  ").append(String.format(Locale.ROOT, "%.1fm", mob.distance()));

            if (showNetworkId.get()) line.append("  EID:").append(mob.entityId());
            line.append("  ").append(mob.x()).append(" ").append(mob.y()).append(" ").append(mob.z());

            if (showUuid.get()) line.append("  UUID:").append(mob.uuid(), 0, 8);
            hudLines.add(line.toString());
        }

        if (found.isEmpty()) hudLines.add("No loaded mobs in range.");

        // A flag means another player entity is actually present in a loaded client chunk.
        if (!flaggedChunks.isEmpty() || !anomalyChunks.isEmpty()) {
            rtpPausedByFlag = true;
            rtpTicks = 0;
        } else {
            rtpPausedByFlag = false;
            if (autoRtp.get()) {
                rtpTicks += 5;
                if (rtpTicks >= rtpInterval.get() * 20) {
                    String command = rtpCommand.get().trim();
                    while (command.startsWith("/")) command = command.substring(1);
                    if (!command.isEmpty()) mc.player.connection.sendCommand(command);
                    rtpTicks = 0;
                }
            } else {
                rtpTicks = 0;
            }
        }

        if (autoRtp.get()) {
            if (rtpPausedByFlag) {
                if (!flaggedChunks.isEmpty()) {
                    hudLines.add("RTP: PAUSED - loaded player in chunk " + String.join("; ", flaggedChunks));
                } else {
                    hudLines.add("RTP: PAUSED - mob anomaly in chunk " + String.join("; ", anomalyChunks));
                }
            } else {
                int remainingSeconds = Math.max(0, (rtpInterval.get() * 20 - rtpTicks + 19) / 20);
                int minutes = remainingSeconds / 60;
                int seconds = remainingSeconds % 60;
                hudLines.add(String.format(Locale.ROOT, "NEXT RTP ATTEMPT IN: %02d:%02d", minutes, seconds));
            }
        }
    }


    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (!renderAnomalyChunks.get() || mc.level == null || mobCountsByChunk.isEmpty()) return;

        Color fill = new Color(255, 145, 30, 38);
        Color outline = new Color(255, 145, 30, 230);
        int minY = mc.level.getMinY();
        int maxY = mc.level.getMaxY();

        for (Map.Entry<String, Integer> entry : mobCountsByChunk.entrySet()) {
            if (entry.getValue() < anomalyMobThreshold.get()) continue;

            String[] coords = entry.getKey().split(", ");
            if (coords.length != 2) continue;

            int chunkX;
            int chunkZ;
            try {
                chunkX = Integer.parseInt(coords[0]);
                chunkZ = Integer.parseInt(coords[1]);
            } catch (NumberFormatException ignored) {
                continue;
            }

            double x1 = chunkX * 16.0;
            double z1 = chunkZ * 16.0;
            event.renderer.box(
                x1, minY, z1,
                x1 + 16.0, maxY, z1 + 16.0,
                fill, outline, ShapeMode.Both, 0
            );
        }
    }

    public int getNearbyMobCount() {
        return nearbyMobCount;
    }

    public int getRangeChunks() {
        return rangeChunks.get();
    }

    public List<String> getHudLines() {
        return List.copyOf(hudLines);
    }

    @Override
    public String getInfoString() {
        return Integer.toString(nearbyMobCount);
    }

    private record MobEntry(String type, int entityId, String uuid, int x, int y, int z, double distance) {
    }
}
