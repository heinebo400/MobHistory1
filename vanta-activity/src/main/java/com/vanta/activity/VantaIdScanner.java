package com.vanta.activity;

import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class VantaIdScanner extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<String> entityTypeIds = sgGeneral.add(new StringSetting.Builder()
        .name("entity-type-ids")
        .description("Comma-separated mob registry IDs, for example minecraft:zombie,minecraft:skeleton.")
        .defaultValue("minecraft:zombie,minecraft:skeleton,minecraft:creeper")
        .build()
    );

    private final Setting<Integer> rangeChunks = sgGeneral.add(new IntSetting.Builder()
        .name("range-chunks")
        .description("Scan radius in chunks. Only client-loaded entities are visible.")
        .defaultValue(15).range(1, 32).sliderRange(1, 32).build()
    );

    private final Setting<Integer> minimumCount = sgGeneral.add(new IntSetting.Builder()
        .name("minimum-matches")
        .description("Flag a chunk when it contains at least this many matching loaded mobs.")
        .defaultValue(2).range(1, 30).sliderRange(1, 15).build()
    );

    private final Setting<Boolean> renderChunks = sgGeneral.add(new BoolSetting.Builder()
        .name("render-matching-chunks")
        .description("Draw a filled outlined column over chunks meeting the selected ID count.")
        .defaultValue(true).build()
    );

    private final Map<Long, Integer> countsByChunk = new HashMap<>();
    private final List<String> hudLines = new ArrayList<>();
    private int ticks;

    public VantaIdScanner() {
        super(VantaAddon.CATEGORY, "vanta-id-scanner", "Counts selected mob registry IDs in client-loaded chunks and highlights matching activity.");
    }

    @Override
    public void onActivate() {
        ticks = 0;
        countsByChunk.clear();
        hudLines.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null || mc.player == null) {
            countsByChunk.clear();
            hudLines.clear();
            return;
        }
        if (++ticks < 5) return;
        ticks = 0;

        List<String> wanted = new ArrayList<>();
        for (String part : entityTypeIds.get().split(",")) {
            String id = part.trim().toLowerCase(Locale.ROOT);
            if (!id.isEmpty()) wanted.add(id);
        }

        countsByChunk.clear();
        double radius = rangeChunks.get() * 16.0;
        double radiusSquared = radius * radius;
        int totalMatches = 0;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive()) continue;
            if (mc.player.distanceToSqr(mob) > radiusSquared) continue;

            String id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
            if (!wanted.contains(id)) continue;

            long key = chunkKey(mob.blockPosition().getX() >> 4, mob.blockPosition().getZ() >> 4);
            countsByChunk.merge(key, 1, Integer::sum);
            totalMatches++;
        }

        hudLines.clear();
        hudLines.add("ID Scanner matches: " + totalMatches);
        hudLines.add("IDs: " + String.join(", ", wanted));
        int flagged = 0;
        for (int count : countsByChunk.values()) if (count >= minimumCount.get()) flagged++;
        hudLines.add("Matching chunks: " + flagged + " (minimum " + minimumCount.get() + ")");
        hudLines.add("Loaded mob IDs only; not hidden-player detection.");
    }

    @EventHandler
    private void onRender3D(Render3DEvent event) {
        if (!renderChunks.get() || mc.level == null) return;
        Color fill = new Color(55, 190, 255, 35);
        Color outline = new Color(55, 190, 255, 230);
        int minY = mc.level.getMinY();
        int maxY = mc.level.getMaxY();

        for (Map.Entry<Long, Integer> entry : countsByChunk.entrySet()) {
            if (entry.getValue() < minimumCount.get()) continue;
            int chunkX = (int) (entry.getKey() >> 32);
            int chunkZ = (int) entry.getKey().longValue();
            double x = chunkX * 16.0;
            double z = chunkZ * 16.0;
            event.renderer.box(x, minY, z, x + 16.0, maxY, z + 16.0, fill, outline, ShapeMode.Both, 0);
        }
    }

    public List<String> getHudLines() {
        return List.copyOf(hudLines);
    }

    private static long chunkKey(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }
}
