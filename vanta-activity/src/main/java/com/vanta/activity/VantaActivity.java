package com.vanta.activity;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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

    private final List<String> hudLines = new ArrayList<>();
    private int nearbyMobCount;
    private int tickDelay;

    public VantaActivity() {
        super(VantaAddon.CATEGORY, "vanta-activity", "Lists client-loaded mobs within a configurable radius. It does not detect or locate players.");
    }

    @Override
    public void onActivate() {
        tickDelay = 0;
        nearbyMobCount = 0;
        hudLines.clear();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.level == null || mc.player == null) {
            nearbyMobCount = 0;
            hudLines.clear();
            return;
        }

        if (++tickDelay < 5) return;
        tickDelay = 0;

        double radius = rangeChunks.get() * 16.0;
        double radiusSquared = radius * radius;
        List<MobEntry> found = new ArrayList<>();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof Mob mob) || !mob.isAlive()) continue;

            double distanceSquared = mc.player.distanceToSqr(mob);
            if (distanceSquared > radiusSquared) continue;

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
        hudLines.add("Client-loaded entities only; not player detection.");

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
