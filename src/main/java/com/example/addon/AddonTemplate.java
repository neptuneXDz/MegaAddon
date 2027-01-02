package com.example.addon;

import com.example.addon.commands.CommandExample;
import com.example.addon.commands.DebugModeCommand;
import com.example.addon.hud.HudExample;
import com.example.addon.modules.ModuleExample;
import com.example.addon.modules.FancyChat;
import com.example.addon.modules.Emotes;
import com.example.addon.modules.AttackEffects;
import com.example.addon.modules.AutoJump;
import com.example.addon.modules.TargetStrafe;
import com.example.addon.modules.UwU;
import com.example.addon.modules.BaseFinder;
import com.example.addon.modules.InfiniteElytra;
import com.example.addon.modules.InfiniteTools;
import com.example.addon.modules.KnockbackModifier;
import com.example.addon.modules.ChunkBorders;
import com.example.addon.modules.ShieldSwap;
import com.example.addon.modules.SpawnerEsp;
import com.example.addon.modules.BundleCopy;
import com.example.addon.modules.Cape;
import com.example.addon.modules.Perfect180;
import com.example.addon.modules.MaceAura;
import com.example.addon.modules.ElytraTarget;
import com.example.addon.modules.AntiInvis;
import com.example.addon.modules.ChestStealer;
import com.example.addon.modules.NoTextureRotation;
import com.example.addon.modules.EventlessFly;
import com.example.addon.modules.UiUtils;
import com.example.addon.modules.ChestTracker;
import com.example.addon.modules.AreaTools;
import com.example.addon.modules.CombatCoach;
import com.example.addon.modules.PulseOutline;
import com.example.addon.modules.OreGlow;
import com.example.addon.modules.StunSlam;
import com.example.addon.modules.ShieldPunish;
import com.example.addon.modules.Companion;
import com.example.addon.modules.GrimAura;
import com.example.addon.modules.SmoothAim;
import com.example.addon.modules.FightRecorder;
import com.example.addon.modules.GrimBridge;
import orbiter.modules.misc.AntiStaff;
import orbiter.modules.misc.EnchCracker;
import orbiter.modules.misc.ItemStealer;
import orbiter.modules.world.WorldDownloader;
import orbiter.modules.combat.MaceAssist;
import orbiter.modules.movement.AutoClutch;
import orbiter.commands.EnchCrackCommand;
import orbiter.commands.GivePresetItemsCommand;
import orbiter.commands.ItemStealerCommand;
import orbiter.systems.combat.CombatEngine;
import com.mojang.logging.LogUtils;
import meteordevelopment.meteorclient.MeteorClient;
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
    public static final Category CATEGORY = new Category("MegaAddon");
    public static final Category COMBAT_TRAIN = new Category("Combat Train");
    public static final HudGroup HUD_GROUP = new HudGroup("MegaAddon");

    @Override
    public void onInitialize() {
        LOG.info("Initializing MegaAddon");
        // Register Orbit lambda access for the imported Orbiter event listeners.
        MeteorClient.EVENT_BUS.registerLambdaFactory("orbiter", (lookup, klass) -> (java.lang.invoke.MethodHandles.Lookup) lookup.invoke(null, klass, java.lang.invoke.MethodHandles.lookup()));
        CombatEngine.get().init();

        // Existing modules
        Modules.get().add(new ModuleExample());
        Modules.get().add(new FancyChat());
        Modules.get().add(new Emotes());
        Modules.get().add(new AttackEffects());
        Modules.get().add(new AutoJump());
        Modules.get().add(new TargetStrafe());
        Modules.get().add(new UwU());

        // Trouser-Streak ports
        Modules.get().add(new BaseFinder());
        Modules.get().add(new InfiniteElytra());
        Modules.get().add(new InfiniteTools());
        Modules.get().add(new KnockbackModifier());
        Modules.get().add(new ChunkBorders());
        Modules.get().add(new ShieldSwap());
        Modules.get().add(new SpawnerEsp());
        Modules.get().add(new BundleCopy());
        Modules.get().add(new Cape());
        Modules.get().add(new Perfect180());
        Modules.get().add(new MaceAura());
        Modules.get().add(new ElytraTarget());
        Modules.get().add(new AntiInvis());
        Modules.get().add(new MaceAssist());
        Modules.get().add(new AutoClutch());
        Modules.get().add(new AntiStaff());
        Modules.get().add(new ItemStealer());
        Modules.get().add(new EnchCracker());
        Modules.get().add(new WorldDownloader());
        Modules.get().add(new ChestStealer());
        Modules.get().add(new NoTextureRotation());
        Modules.get().add(new EventlessFly());
        Modules.get().add(new UiUtils());
        Modules.get().add(new ChestTracker());
        Modules.get().add(new AreaTools());
        Modules.get().add(new StunSlam());
        Modules.get().add(new ShieldPunish());
        Modules.get().add(new Companion());
        Modules.get().add(new CombatCoach());
        Modules.get().add(new PulseOutline());
        Modules.get().add(new OreGlow());
        Modules.get().add(new GrimAura());
        Modules.get().add(new SmoothAim());
        Modules.get().add(new FightRecorder());
        Modules.get().add(new GrimBridge());

        // Commands
        Commands.add(new CommandExample());
        Commands.add(new DebugModeCommand());
        Commands.add(new EnchCrackCommand());
        Commands.add(new GivePresetItemsCommand());
        Commands.add(new ItemStealerCommand());

        // HUD
        Hud.get().register(HudExample.INFO);
    }

    @Override
    public void onRegisterCategories() {
        Modules.registerCategory(CATEGORY);
        Modules.registerCategory(COMBAT_TRAIN);
    }

    @Override
    public String getPackage() {
        return "com.example.addon";
    }

    @Override
    public GithubRepo getRepo() {
        return new GithubRepo("neptuneXDz", "MegaAddon");
    }
}