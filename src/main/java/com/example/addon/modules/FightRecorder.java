package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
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
import java.util.Comparator;
import java.util.List;

/**
 * Records fight snapshots and can play the most recently recorded fight back
 * as lightweight, translucent positional ghost outlines.
 */
public class FightRecorder extends Module {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final int TICKS_PER_SECOND = 20;

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgReplay = settings.createGroup("Replay");
    private final SettingGroup sgRender = settings.createGroup("Replay Render");

    private final Setting<Integer> endDelay = sgGeneral.add(new IntSetting.Builder()
        .name("end-delay-seconds")
        .description("Seconds without observed combat activity before a recording is saved.")
        .defaultValue(8).min(2).max(60).sliderMax(30).build());

    private final Setting<Integer> maxDuration = sgGeneral.add(new IntSetting.Builder()
        .name("maximum-duration-seconds")
        .description("Maximum length of a single fight recording.")
        .defaultValue(300).min(30).max(1800).sliderMax(600).build());

    private final Setting<Double> replaySpeed = sgReplay.add(new DoubleSetting.Builder()
        .name("replay-speed")
        .description("Playback speed for the positional replay.")
        .defaultValue(1.0).range(0.25, 3.0).sliderRange(0.25, 3.0).build());

    private final Setting<Boolean> replayPaused = sgReplay.add(new BoolSetting.Builder()
        .name("replay-paused")
        .description("Pause or resume the current replay.")
        .defaultValue(false).build());

    private final Setting<Boolean> showPlayerGhost = sgRender.add(new BoolSetting.Builder()
        .name("show-your-ghost")
        .description("Render your recorded position as a translucent outline.")
        .defaultValue(true).build());

    private final Setting<Boolean> showOpponentGhost = sgRender.add(new BoolSetting.Builder()
        .name("show-opponent-ghost")
        .description("Render the opponent's recorded position as a translucent outline.")
        .defaultValue(true).build());

    private final Setting<SettingColor> playerSide = sgRender.add(new ColorSetting.Builder()
        .name("your-ghost-side").defaultValue(new SettingColor(70, 170, 255, 35)).build());
    private final Setting<SettingColor> playerLine = sgRender.add(new ColorSetting.Builder()
        .name("your-ghost-outline").defaultValue(new SettingColor(70, 170, 255, 210)).build());
    private final Setting<SettingColor> opponentSide = sgRender.add(new ColorSetting.Builder()
        .name("opponent-ghost-side").defaultValue(new SettingColor(255, 90, 90, 35)).build());
    private final Setting<SettingColor> opponentLine = sgRender.add(new ColorSetting.Builder()
        .name("opponent-ghost-outline").defaultValue(new SettingColor(255, 90, 90, 210)).build());

    private final List<String> frames = new ArrayList<>();
    private final List<Frame> replayFrames = new ArrayList<>();
    private final List<FightOption> fightOptions = new ArrayList<>();
    private Path recordingsDirectory;
    private Player opponent;
    private float previousHealth;
    private int quietTicks;
    private int fightTicks;
    private int incomingHitCount;
    private boolean recording;
    private boolean replaying;
    private double replayTick;
    private double replayAnchorX;
    private double replayAnchorY;
    private double replayAnchorZ;
    private double replayYawRadians;

    public FightRecorder() {
        super(AddonTemplate.COMBAT_TRAIN, "fight-recorder",
            "Records player fights and lets you manually play the last fight back with positional ghost outlines.");
    }

    @Override
    public void onActivate() {
        clearRecording();
        replaying = false;
        replayFrames.clear();
        refreshFightOptions();
        if (mc.player != null) previousHealth = mc.player.getHealth();
        info("Ready. Recording starts when you attack a player, or after you take more than 6 hits while a player is nearby.");
    }

    @Override
    public void onDeactivate() {
        if (recording) finishRecording("module disabled");
        replaying = false;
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

        for (FightOption option : fightOptions) {
            if (option.playSetting.get()) {
                option.playSetting.set(false);
                loadReplay(option);
                break;
            }
        }

        if (replaying) {
            if (!replayPaused.get()) {
                replayTick += replaySpeed.get();
                if (replayTick >= replayFrames.size() - 1) {
                    replayTick = Math.max(0, replayFrames.size() - 1);
                    replaying = false;
                    replayPaused.set(false);
                    info("Replay finished.");
                }
            }
            if (!recording) return;
        }

        float health = mc.player.getHealth();
        boolean tookDamage = health < previousHealth;
        previousHealth = health;

        if (!recording && tookDamage) {
            Player nearby = mc.level.getEntitiesOfClass(Player.class, mc.player.getBoundingBox().inflate(12),
                player -> player != mc.player && player.isAlive())
                .stream().min((a, b) -> Double.compare(mc.player.distanceToSqr(a), mc.player.distanceToSqr(b)))
                .orElse(null);

            if (nearby == null) {
                incomingHitCount = 0;
            } else {
                incomingHitCount++;
                if (incomingHitCount > 6) {
                    startRecording(nearby);
                    incomingHitCount = 0;
                }
            }
        }

        if (!recording) return;
        if (opponent == null || opponent.isRemoved() || !opponent.isAlive()) {
            finishRecording("opponent unavailable");
            return;
        }

        if (tookDamage) quietTicks = 0;
        else quietTicks++;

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
        incomingHitCount = 0;
        replaying = false;
        replayFrames.clear();
        quietTicks = 0;
        fightTicks = 0;
        frames.clear();
        previousHealth = mc.player.getHealth();
        frames.add("tick,player_x,player_y,player_z,player_yaw,player_pitch,player_health,opponent_x,opponent_y,opponent_z,opponent_yaw,opponent_pitch,opponent_health");
        info("Fight detected. Recording vs " + target.getName().getString() + ".");
    }

    private void recordFrame() {
        Frame frame = new Frame(fightTicks,
            mc.player.getX(), mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), mc.player.getHealth(),
            opponent.getX(), opponent.getY(), opponent.getZ(), opponent.getYRot(), opponent.getXRot(), opponent.getHealth());
        replayFrames.add(frame);
        frames.add(frame.toCsv());
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!replaying || replayFrames.isEmpty() || mc.player == null) return;

        int first = Math.min((int) replayTick, replayFrames.size() - 1);
        int second = Math.min(first + 1, replayFrames.size() - 1);
        double delta = replayTick - first;
        Frame a = replayFrames.get(first);
        Frame b = replayFrames.get(second);

        double playerYaw = lerpAngle(a.playerYaw, b.playerYaw, delta) + (float) Math.toDegrees(replayYawRadians);
        double opponentYaw = lerpAngle(a.opponentYaw, b.opponentYaw, delta) + (float) Math.toDegrees(replayYawRadians);
        double playerPitch = lerp(a.playerPitch, b.playerPitch, delta);
        double opponentPitch = lerp(a.opponentPitch, b.opponentPitch, delta);
        boolean playerAttack = b.opponentHealth < a.opponentHealth;
        boolean opponentAttack = b.playerHealth < a.playerHealth;

        if (showPlayerGhost.get()) {
            renderReplayMannequin(event, lerp(a.playerX, b.playerX, delta), lerp(a.playerY, b.playerY, delta),
                lerp(a.playerZ, b.playerZ, delta), playerYaw, playerPitch, playerAttack, playerSide.get(), playerLine.get());
        }
        if (showOpponentGhost.get()) {
            renderReplayMannequin(event, lerp(a.opponentX, b.opponentX, delta), lerp(a.opponentY, b.opponentY, delta),
                lerp(a.opponentZ, b.opponentZ, delta), opponentYaw, opponentPitch, opponentAttack, opponentSide.get(), opponentLine.get());
        }
    }

    private double lerpAngle(double from, double to, double delta) {
        double difference = ((to - from + 540.0) % 360.0) - 180.0;
        return from + difference * delta;
    }

    /**
     * Draws a lightweight articulated Minecraft-style mannequin from cuboids.
     * All geometry is local to the replay, so no fake entities are added to the world.
     */
    private void renderReplayMannequin(Render3DEvent event, double recordedX, double recordedY, double recordedZ,
                                       double recordedYaw, double recordedPitch, boolean attackPose,
                                       SettingColor side, SettingColor line) {
        Frame first = replayFrames.get(0);
        double dx = recordedX - first.playerX;
        double dz = recordedZ - first.playerZ;
        double cos = Math.cos(replayYawRadians);
        double sin = Math.sin(replayYawRadians);
        double x = replayAnchorX + dx * cos - dz * sin;
        double z = replayAnchorZ + dx * sin + dz * cos;
        double y = replayAnchorY + (recordedY - first.playerY);

        double yaw = Math.toRadians(recordedYaw);
        double walk = Math.min(1.0, Math.hypot(dx, dz) * 2.0);
        double stride = Math.sin(replayTick * 0.42) * 0.32 * walk;
        double armSwing = attackPose ? -0.72 : stride * 0.65;
        double pitch = Math.toRadians(recordedPitch);
        SettingColor detail = new SettingColor(
            Math.max(0, side.r - 25), Math.max(0, side.g - 25), Math.max(0, side.b - 25), side.a
        );

        // Head and torso.
        mannequinPart(event, x, y, z, yaw, 0, 1.55, 0, 0.25, 0.25, 0.25, side, line);
        mannequinPart(event, x, y, z, yaw, 0, 1.05, 0, 0.30, 0.45, 0.16, detail, line);

        // Arms: an attack pose is inferred from a recorded health decrease on the target.
        mannequinPart(event, x, y, z, yaw, -0.23, 1.10, 0.02 + armSwing * 0.12,
            0.12, 0.42, 0.13, side, line);
        mannequinPart(event, x, y, z, yaw, 0.23, 1.10, 0.02 - armSwing * 0.12,
            0.12, 0.42, 0.13, side, line);

        // Legs use opposite phases to create a simple walking cycle.
        mannequinPart(event, x, y, z, yaw, -0.09, 0.40, stride * 0.22,
            0.14, 0.48, 0.15, detail, line);
        mannequinPart(event, x, y, z, yaw, 0.09, 0.40, -stride * 0.22,
            0.14, 0.48, 0.15, detail, line);
    }

    private void mannequinPart(Render3DEvent event, double x, double y, double z, double yaw,
                               double localX, double localY, double localZ,
                               double width, double height, double depth,
                               SettingColor side, SettingColor line) {
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double centerX = x + localX * cos - localZ * sin;
        double centerZ = z + localX * sin + localZ * cos;
        double halfX = (Math.abs(cos) * width + Math.abs(sin) * depth) * 0.5;
        double halfZ = (Math.abs(sin) * width + Math.abs(cos) * depth) * 0.5;
        event.renderer.box(centerX - halfX, y + localY - height * 0.5, centerZ - halfZ,
            centerX + halfX, y + localY + height * 0.5, centerZ + halfZ,
            side, line, ShapeMode.Both, 0);
    }

    private double lerp(double from, double to, double delta) {
        return from + (to - from) * delta;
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
                replaying = false;
                refreshFightOptions();
                info("Fight saved as Fight " + fightOptions.size() + ". Select it in the Replay settings whenever you want to watch it.");
            } catch (IOException e) {
                warning("Could not save fight recording: " + e.getMessage());
            }
        }

        clearRecording();
    }


    private void refreshFightOptions() {
        if (recordingsDirectory == null) {
            recordingsDirectory = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve("megaaddon").resolve("fight-recordings");
        }

        List<Path> filesOnDisk = new ArrayList<>();
        try {
            if (Files.isDirectory(recordingsDirectory)) {
                try (var paths = Files.list(recordingsDirectory)) {
                    paths.filter(path -> path.getFileName().toString().endsWith(".csv"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .forEach(filesOnDisk::add);
                }
            }
        } catch (IOException e) {
            warning("Could not list saved fights: " + e.getMessage());
            return;
        }

        for (Path file : filesOnDisk) {
            boolean known = fightOptions.stream().anyMatch(option -> option.file.equals(file));
            if (known) continue;

            int number = fightOptions.size() + 1;
            Setting<Boolean> setting = sgReplay.add(new BoolSetting.Builder()
                .name("Fight " + number)
                .description("Set true to play this saved fight. It resets automatically.")
                .defaultValue(false)
                .build());
            fightOptions.add(new FightOption(file, setting));
        }
    }

    private void loadReplay(FightOption option) {
        try {
            List<String> lines = Files.readAllLines(option.file, StandardCharsets.UTF_8);
            List<Frame> loaded = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String[] values = lines.get(i).split(",");
                if (values.length != 13) continue;
                loaded.add(new Frame(
                    Integer.parseInt(values[0]),
                    Double.parseDouble(values[1]), Double.parseDouble(values[2]), Double.parseDouble(values[3]),
                    Float.parseFloat(values[4]), Float.parseFloat(values[5]), Float.parseFloat(values[6]),
                    Double.parseDouble(values[7]), Double.parseDouble(values[8]), Double.parseDouble(values[9]),
                    Float.parseFloat(values[10]), Float.parseFloat(values[11]), Float.parseFloat(values[12])
                ));
            }

            if (loaded.size() < 2) {
                info("That fight recording is empty or damaged.");
                return;
            }

            replayFrames.clear();
            replayFrames.addAll(loaded);

            // Anchor the replay four blocks in front of the player and rotate its saved path
            // so it follows the direction they are currently looking.
            Frame first = replayFrames.get(0);
            double yaw = Math.toRadians(mc.player.getYRot());
            replayYawRadians = yaw - Math.toRadians(first.playerYaw);
            replayAnchorX = mc.player.getX() - Math.sin(yaw) * 4.0;
            replayAnchorY = mc.player.getY();
            replayAnchorZ = mc.player.getZ() + Math.cos(yaw) * 4.0;
            replayTick = 0;
            replayPaused.set(false);
            replaying = true;
            info("Playing Fight " + (fightOptions.indexOf(option) + 1) + ".");
        } catch (IOException | NumberFormatException e) {
            warning("Could not load that fight: " + e.getMessage());
        }
    }

    private record FightOption(Path file, Setting<Boolean> playSetting) {}

    private void clearRecording() {
        frames.clear();
        opponent = null;
        quietTicks = 0;
        fightTicks = 0;
        incomingHitCount = 0;
        recording = false;
    }

    private record Frame(int tick, double playerX, double playerY, double playerZ, float playerYaw, float playerPitch, float playerHealth,
                         double opponentX, double opponentY, double opponentZ, float opponentYaw, float opponentPitch, float opponentHealth) {
        private String toCsv() {
            return tick + "," + number(playerX) + "," + number(playerY) + "," + number(playerZ) + ","
                + number(playerYaw) + "," + number(playerPitch) + "," + number(playerHealth) + ","
                + number(opponentX) + "," + number(opponentY) + "," + number(opponentZ) + ","
                + number(opponentYaw) + "," + number(opponentPitch) + "," + number(opponentHealth);
        }

        private static String number(double value) {
            return String.format(java.util.Locale.ROOT, "%.4f", value);
        }
    }

    private static String number(double value) {
        return Frame.number(value);
    }
}
