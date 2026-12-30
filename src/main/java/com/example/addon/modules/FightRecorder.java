package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Records per-tick local-player and opponent snapshots for player fights.
 * Data is stored locally as CSV for later replay tooling.
 */
public class FightRecorder extends Module {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int TICKS_PER_SECOND = 20;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Integer> endDelay = sgGeneral.add(new IntSetting.Builder()
        .name("end-delay-seconds")
        .description("Seconds without observed combat activity before a recording is saved.")
        .defaultValue(8)
        .min(2)
        .max(60)
        .sliderMax(30)
        .build());

    private final Setting<Integer> maxDuration = sgGeneral.add(new IntSetting.Builder()
        .name("maximum-duration-seconds")
        .description("Maximum length of a single fight recording.")
        .defaultValue(300)
        .min(30)
        .max(1800)
        .sliderMax(600)
        .build());

    private final List<String> frames = new ArrayList<>();
    private Player opponent;
    private float previousHealth;
    private int quietTicks;
    private int fightTicks;
    private boolean recording;

    public FightRecorder() {
        super(AddonTemplate.COMBAT_TRAIN, "fight-recorder",
            "Records player fight movement, rotations and health snapshots locally for replay playback.");
    }

    @Override
    public void onActivate() {
        clearRecording();
        if (mc.player != null) previousHealth = mc.player.getHealth();
        info("Ready. A recording starts when you attack a player or take damage while a player is nearby.");
    }

    @Override
    public void onDeactivate() {
        if (recording) finishRecording("module disabled");
        clearRecording();
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        if (mc.player == null || mc.level == null) return;
        if (!(event.entity instanceof Player target) || target == mc.player || !target.isAlive()) return;
        if (mc.player.distanceTo(target) > 12) return;

        if (!recording || opponent != target) {
            if (recording) finishRecording("new opponent");
            startRecording(target);
        }
        quietTicks = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        float health = mc.player.getHealth();
        boolean tookDamage = health < previousHealth;
        previousHealth = health;

        if (!recording && tookDamage) {
            Player nearby = mc.level.getEntitiesOfClass(Player.class, mc.player.getBoundingBox().inflate(12),
                player -> player != mc.player && player.isAlive())
                .stream().min((a, b) -> Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b)))
                .orElse(null);
            if (nearby != null) startRecording(nearby);
        }

        if (!recording) return;
        if (opponent == null || opponent.isRemoved() || !opponent.isAlive()) {
            finishRecording("opponent unavailable");
            return;
        }

        if (tookDamage || (mc.player.distanceTo(opponent) <= 6 && mc.player.getLastHurtMob() == opponent)) {
            quietTicks = 0;
        } else {
            quietTicks++;
        }

        recordFrame();
        fightTicks++;

        if (quietTicks >= endDelay.get() * TICKS_PER_SECOND) {
            finishRecording("combat inactive");
        } else if (fightTicks >= maxDuration.get() * TICKS_PER_SECOND) {
            finishRecording("maximum duration reached");
        }
    }

    private void startRecording(Player target) {
        opponent = target;
        recording = true;
        quietTicks = 0;
        fightTicks = 0;
        frames.clear();
        previousHealth = mc.player.getHealth();
        frames.add("tick,player_x,player_y,player_z,player_yaw,player_pitch,player_health,opponent_x,opponent_y,opponent_z,opponent_yaw,opponent_pitch,opponent_health");
        info("Fight detected. Recording vs " + target.getName().getString() + ".");
    }

    private void recordFrame() {
        frames.add(fightTicks + ","
            + number(mc.player.getX()) + "," + number(mc.player.getY()) + "," + number(mc.player.getZ()) + ","
            + number(mc.player.getYRot()) + "," + number(mc.player.getXRot()) + "," + number(mc.player.getHealth()) + ","
            + number(opponent.getX()) + "," + number(opponent.getY()) + "," + number(opponent.getZ()) + ","
            + number(opponent.getYRot()) + "," + number(opponent.getXRot()) + "," + number(opponent.getHealth()));
    }

    private String number(double value) {
        return String.format(java.util.Locale.ROOT, "%.4f", value);
    }

    private void finishRecording(String reason) {
        if (!recording) return;
        recording = false;

        if (frames.size() > 1) {
            String filename = "fight-" + LocalDateTime.now().format(FILE_TIME) + ".csv";
            Path directory = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("megaaddon").resolve("fight-recordings");
            try {
                Files.createDirectories(directory);
                Path file = directory.resolve(filename);
                Files.write(file, frames, StandardCharsets.UTF_8);
                ChatUtils.sendMsg(Component.literal("[Fight Recorder] Saved " + (frames.size() - 1)
                    + " frames vs " + (opponent == null ? "unknown" : opponent.getName().getString())
                    + " (" + reason + "): " + file));
            } catch (IOException e) {
                warning("Could not save fight recording: " + e.getMessage());
            }
        }

        clearRecording();
    }

    private void clearRecording() {
        frames.clear();
        opponent = null;
        quietTicks = 0;
        fightTicks = 0;
        recording = false;
    }
}
