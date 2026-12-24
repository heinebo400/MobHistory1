package com.vanta.activity;

import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.Color;

import java.util.List;
import java.util.ArrayList;

public class VantaActivityHud extends HudElement {
    public static final HudElementInfo<VantaActivityHud> INFO = new HudElementInfo<>(
        VantaAddon.HUD_GROUP,
        "vanta-activity",
        "Displays loaded mob activity from Vanta Activity.",
        VantaActivityHud::new
    );

    private static final Color BACKGROUND = new Color(12, 16, 24, 190);
    private static final Color TITLE = new Color(110, 190, 255);
    private static final Color TEXT = new Color(235, 240, 248);
    private static final Color MUTED = new Color(155, 165, 180);

    public VantaActivityHud() {
        super(INFO);
    }

    @Override
    public void tick(HudRenderer renderer) {
        List<String> lines = getLines();
        double width = renderer.textWidth("VANTA ACTIVITY", true);
        double height = renderer.textHeight(true) + 6;

        for (String line : lines) {
            width = Math.max(width, renderer.textWidth(line, true));
            height += renderer.textHeight(true) + 2;
        }

        setSize(width + 12, height + 10);
    }

    @Override
    public void render(HudRenderer renderer) {
        renderer.quad(x, y, getWidth(), getHeight(), BACKGROUND);
        double drawY = y + 5;

        renderer.text("VANTA ACTIVITY", x + 6, drawY, TITLE, true);
        drawY += renderer.textHeight(true) + 6;

        VantaActivity module = Modules.get().get(VantaActivity.class);
        if (module == null || !module.isActive()) {
            renderer.text("Module disabled", x + 6, drawY, MUTED, true);
            return;
        }

        List<String> lines = module.getHudLines();
        VantaIdScanner scanner = Modules.get().get(VantaIdScanner.class);
        if (scanner != null && scanner.isActive()) {
            List<String> combined = new ArrayList<>(lines);
            combined.addAll(scanner.getHudLines());
            lines = combined;
        }
        for (int i = 0; i < lines.size(); i++) {
            renderer.text(lines.get(i), x + 6, drawY, i < 2 ? MUTED : TEXT, true);
            drawY += renderer.textHeight(true) + 2;
        }
    }

    private List<String> getLines() {
        VantaActivity module = Modules.get().get(VantaActivity.class);
        if (module == null || !module.isActive()) return List.of("Module disabled");
        return module.getHudLines();
    }
}
