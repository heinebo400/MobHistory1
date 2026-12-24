package com.example.mobhistory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShapes;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class MobHistoryClient implements ClientModInitializer {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path DATA_DIR = MinecraftClient.getInstance().runDirectory.toPath()
            .resolve("config").resolve("mob-history");
    private static final Path LATEST_FILE = DATA_DIR.resolve("latest-snapshot.json");
    private static final Path LOG_FILE = DATA_DIR.resolve("scan-history.jsonl");
    private static final Path FLAGGED_FILE = DATA_DIR.resolve("flagged-chunks.json");
    private static final int SCAN_INTERVAL_TICKS = 20;

    private KeyBinding scanToggleKey;
    private KeyBinding clearFlagsKey;
    private KeyBinding outlineToggleKey;
    private boolean scanning = false;
    private boolean outlinesVisible = true;
    private int tickCounter = 0;
    private Map<String, MobRecord> previous = new HashMap<>();
    private final Set<Long> flaggedChunks = new HashSet<>();

    @Override
    public void onInitializeClient() {
        scanToggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mobhistory.toggle_scan", GLFW.GLFW_KEY_K, KeyBinding.Category.MISC));
        clearFlagsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mobhistory.clear_flags", GLFW.GLFW_KEY_J, KeyBinding.Category.MISC));
        outlineToggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.mobhistory.toggle_outlines", GLFW.GLFW_KEY_L, KeyBinding.Category.MISC));
        previous = loadPrevious();
        loadFlaggedChunks();

        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(context -> renderFlaggedChunks());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (scanToggleKey.wasPressed()) {
                scanning = !scanning;
                tickCounter = 0;
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("[Mob History] Auto-scan "
                            + (scanning ? "ON" : "OFF") + " (K)."), false);
                }
            }
            while (clearFlagsKey.wasPressed()) {
                flaggedChunks.clear();
                saveFlaggedChunks();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("[Mob History] Flagged chunk list cleared (J)."), false);
                }
            }
            while (outlineToggleKey.wasPressed()) {
                outlinesVisible = !outlinesVisible;
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("[Mob History] Chunk outlines "
                            + (outlinesVisible ? "ON" : "OFF") + " (L)."), false);
                }
            }

            if (!scanning || client.player == null || client.world == null) return;
            if (++tickCounter >= SCAN_INTERVAL_TICKS) {
                tickCounter = 0;
                scan(client);
            }
        });
    }

    private void renderFlaggedChunks() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!outlinesVisible || client.player == null || client.world == null || flaggedChunks.isEmpty()) return;

        var cameraPos = client.gameRenderer.getCamera().getPos();
        var matrices = client.getEntityRenderDispatcher().getRotation();
        // Render a vertical outline for each flagged chunk, relative to the active camera.
        var stack = client.getBufferBuilders().getEntityVertexConsumers();
        VertexConsumer lines = stack.getBuffer(RenderLayer.getLines());
        var matrixStack = new net.minecraft.client.util.math.MatrixStack();
        matrixStack.multiplyPositionMatrix(client.gameRenderer.getBasicProjectionMatrix(client.options.getFov().getValue()));
        int minY = client.world.getBottomY();
        int maxY = client.world.getTopY();

        for (long packed : flaggedChunks) {
            ChunkPos pos = new ChunkPos(packed);
            Box box = new Box(0, 0, 0, 16, maxY - minY, 16);
            matrixStack.push();
            matrixStack.translate(pos.getStartX() - cameraPos.x, minY - cameraPos.y, pos.getStartZ() - cameraPos.z);
            VertexRendering.drawOutline(matrixStack, lines, VoxelShapes.cuboid(box), 0, 0, 0, 0xFFFFAA00, 2.0f);
            matrixStack.pop();
        }
        stack.draw();
    }

    private void scan(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        Map<String, MobRecord> current = new HashMap<>();
        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof MobEntity mob) || !mob.isAlive()) continue;
            Identifier typeId = Registries.ENTITY_TYPE.getId(mob.getType());
            ChunkPos chunk = new ChunkPos(mob.getBlockPos());
            MobRecord record = new MobRecord(
                    mob.getUuid().toString(), typeId.toString(),
                    mob.getBlockPos().getX(), mob.getBlockPos().getY(), mob.getBlockPos().getZ(),
                    chunk.x, chunk.z);
            current.put(record.uuid, record);
        }

        Set<String> added = new HashSet<>(current.keySet());
        added.removeAll(previous.keySet());
        Set<String> missing = new HashSet<>(previous.keySet());
        missing.removeAll(current.keySet());

        // The first scan after launch is a baseline; only later changes flag chunks.
        if (!previous.isEmpty()) {
            for (String uuid : added) {
                MobRecord record = current.get(uuid);
                if (record != null) flaggedChunks.add(ChunkPos.toLong(record.chunkX, record.chunkZ));
            }
        }

        saveSnapshot(current);
        saveFlaggedChunks();
        appendLog(current, added.size(), missing.size());
        previous = current;

        client.player.sendMessage(Text.literal("[Mob History] "
                + current.size() + " loaded mobs | new: " + added.size()
                + " | no longer loaded: " + missing.size()
                + " | flagged chunks: " + flaggedChunks.size()
                + ". Mob changes are not proof of nearby players."), false);
    }

    private Map<String, MobRecord> loadPrevious() {
        Map<String, MobRecord> result = new HashMap<>();
        if (!Files.exists(LATEST_FILE)) return result;
        try (Reader reader = Files.newBufferedReader(LATEST_FILE)) {
            JsonArray array = JsonParser.parseReader(reader).getAsJsonArray();
            for (JsonElement element : array) {
                MobRecord record = GSON.fromJson(element, MobRecord.class);
                if (record != null && record.uuid != null) result.put(record.uuid, record);
            }
        } catch (Exception ignored) {
            // A damaged or incompatible previous snapshot is treated as no baseline.
        }
        return result;
    }

    private void loadFlaggedChunks() {
        if (!Files.exists(FLAGGED_FILE)) return;
        try (Reader reader = Files.newBufferedReader(FLAGGED_FILE)) {
            JsonArray array = JsonParser.parseReader(reader).getAsJsonArray();
            for (JsonElement element : array) {
                if (element.isJsonPrimitive()) flaggedChunks.add(element.getAsLong());
            }
        } catch (Exception ignored) {
            flaggedChunks.clear();
        }
    }

    private void saveFlaggedChunks() {
        try {
            Files.createDirectories(DATA_DIR);
            JsonArray array = new JsonArray();
            for (Long chunk : flaggedChunks) array.add(chunk);
            try (Writer writer = Files.newBufferedWriter(FLAGGED_FILE)) {
                GSON.toJson(array, writer);
            }
        } catch (IOException exception) {
            reportSaveError(exception);
        }
    }

    private void saveSnapshot(Map<String, MobRecord> records) {
        try {
            Files.createDirectories(DATA_DIR);
            JsonArray array = new JsonArray();
            for (MobRecord record : records.values()) array.add(GSON.toJsonTree(record));
            try (Writer writer = Files.newBufferedWriter(LATEST_FILE)) {
                GSON.toJson(array, writer);
            }
        } catch (IOException exception) {
            reportSaveError(exception);
        }
    }

    private void appendLog(Map<String, MobRecord> records, int added, int missing) {
        try {
            Files.createDirectories(DATA_DIR);
            JsonObject entry = new JsonObject();
            entry.addProperty("timestamp", Instant.now().toString());
            entry.addProperty("loadedMobCount", records.size());
            entry.addProperty("newSincePreviousScan", added);
            entry.addProperty("notPresentInCurrentScan", missing);
            entry.addProperty("flaggedChunkCount", flaggedChunks.size());
            entry.addProperty("note", "Loaded mob changes are not proof of player presence.");
            try (Writer writer = Files.newBufferedWriter(LOG_FILE,
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND)) {
                writer.write(GSON.toJson(entry));
                writer.write(System.lineSeparator());
            }
        } catch (IOException exception) {
            reportSaveError(exception);
        }
    }

    private void reportSaveError(IOException exception) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            client.player.sendMessage(Text.literal(
                    "[Mob History] Could not save data: " + exception.getMessage()), false);
        }
    }

    private static final class MobRecord {
        String uuid;
        String typeId;
        int x, y, z;
        int chunkX, chunkZ;

        MobRecord(String uuid, String typeId, int x, int y, int z, int chunkX, int chunkZ) {
            this.uuid = uuid;
            this.typeId = typeId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
        }
    }
}
