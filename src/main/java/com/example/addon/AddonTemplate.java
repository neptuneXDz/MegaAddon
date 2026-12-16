package com.example.addon;

import com.example.addon.commands.CommandExample;
import com.example.addon.hud.HudExample;
import com.example.addon.modules.ModuleExample;
import com.example.addon.modules.PlayerActivityAlert;
import com.example.addon.modules.LodestoneCompassFinder;
import com.example.addon.modules.PlayerBoxESP;
import com.example.addon.modules.DroppedItemESP;
import com.example.addon.modules.HostileMobESP;
import com.example.addon.modules.PlayerAlarm;
import com.example.addon.modules.ProjectileESP;
import com.example.addon.modules.AnimalESP;
import com.example.addon.modules.MobGearESP;
import com.example.addon.modules.ArmorStandESP;\nimport com.example.addon.modules.EndCrystalESP;\nimport com.example.addon.modules.VillagerESP;
import com.example.addon.modules.PrimedTntESP;
import com.example.addon.modules.FallingBlockESP;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.addons.GithubRepo;
import meteordevelopment.meteorclient.addons.MeteorAddon;
import meteordevelopment.meteorclient.commands.Commands;
import meteordevelopment.meteorclient.systems.hud.Hud;
import meteordevelopment.meteorclient.systems.hud.HudGroup;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Modules;
import org.slf4j.Logger;

public class AddonTemplate extends MeteorAddon {
    public static final Logger LOG = LogUtils.getLogger();
    public static final Category CATEGORY = new Category("Example");
    public static final HudGroup HUD_GROUP = new HudGroup("Example");

    @Override
    public void onInitialize() {
        LOG.info("Initializing Meteor Addon Template");

        // Modules
        Modules.get().add(new ModuleExample());
        Modules.get().add(new PlayerActivityAlert());
        Modules.get().add(new LodestoneCompassFinder());
        Modules.get().add(new PlayerBoxESP());
        Modules.get().add(new DroppedItemESP());
        Modules.get().add(new HostileMobESP());
        Modules.get().add(new PlayerAlarm());
        Modules.get().add(new ProjectileESP());
        Modules.get().add(new AnimalESP());
        Modules.get().add(new MobGearESP());
        Modules.get().add(new ArmorStandESP());\n        Modules.get().add(new EndCrystalESP());\n        Modules.get().add(new VillagerESP());
        Modules.get().add(new PrimedTntESP());
        Modules.get().add(new FallingBlockESP());

        // Commands
        Commands.add(new CommandExample());

        // HUD
        Hud.get().register(HudExample.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("MeteorDevelopment", "meteor-addon-template");
    }
}
