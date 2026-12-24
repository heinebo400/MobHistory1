package com.vanta.activity;

import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;

public class VantaAddon extends MeteorAddon {
    public static final Category CATEGORY = new Category("Vanta");
    public static final HudGroup HUD_GROUP = new HudGroup("Vanta");

    @Override
    public void onInitialize() {
        Modules.get().add(new VantaActivity());
        Modules.get().add(new VantaIdScanner());
        Hud.get().register(VantaActivityHud.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.vanta.activity";
    }

    @Override
    public String getWebsite() {
        return "https://github.com/heinebo400/MobHistory1";
    }
}
