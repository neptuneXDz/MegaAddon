package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.PlayerMoveEvent;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.Random;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Chat-controlled companion with a deliberately limited, safe command allow-list. */
public class Companion extends Module {
    private static final Pattern CHAT_LINE = Pattern.compile("^<([A-Za-z0-9_]{1,16})>\\s*(.*)$");
    private static final Pattern COLON_CHAT_LINE = Pattern.compile("^([A-Za-z0-9_]{1,16}):\\s*(.*)$");

    private final Setting<Double> moveSpeed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("move-speed").description("Movement speed while following or wandering.")
        .defaultValue(0.24).range(0.08, 0.45).build());
    private final Setting<Double> followDistance = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("follow-distance").description("How close to get when following a player.")
        .defaultValue(2.5).range(1.0, 8.0).build());
    private final Setting<Double> commandRange = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("command-range").description("Only accept commands from players within this distance.")
        .defaultValue(64.0).range(8.0, 128.0).build());
    private final Setting<Boolean> defendMobs = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("defend-vs-hostile-mobs").description("Attack nearby hostile mobs threatening protected players.")
        .defaultValue(true).build());

    private final Random random = new Random();
    private final List<UUID> protectedPlayers = new ArrayList<>();
    // Session whitelist: retained while the module is toggled on and off.
    private final Set<UUID> whitelist = new HashSet<>();
    private Mode mode = Mode.IDLE;
    private UUID controller;
    private int wanderTicks;
    private double wanderX;
    private double wanderZ;
    private int attackCooldown;

    public Companion() {
        super(AddonTemplate.CATEGORY, "companion",
            "Obeys safe chat commands from Neptune_XD and whitelisted players; Neptune_XD manages +Whitelist.");
    }

    @Override
    public void onActivate() {
        mode = Mode.IDLE;
        controller = null;
        protectedPlayers.clear();
        wanderTicks = 0;
        attackCooldown = 0;
    }

    @Override
    public void onDeactivate() {
        mode = Mode.IDLE;
        controller = null;
        protectedPlayers.clear();
    }

    @EventHandler
    private void onChat(ReceiveMessageEvent event) {
        if (mc.player == null || mc.level == null) return;

        String line = event.getMessage().getString().trim();
        Matcher matcher = CHAT_LINE.matcher(line);
        if (!matcher.matches()) matcher = COLON_CHAT_LINE.matcher(line);
        if (!matcher.matches()) return;

        String senderName = matcher.group(1);
        String command = matcher.group(2).trim();
        if (!command.startsWith("+")) return;

        Player sender = findPlayer(senderName);
        if (sender == null || sender == mc.player || mc.player.distanceTo(sender) > commandRange.get()) return;

        String[] parts = command.split("\\s+", 2);
        String action = parts[0].toLowerCase(Locale.ROOT);
        String argument = parts.length > 1 ? parts[1].trim() : "";

        // Only Neptune_XD may change the whitelist. The target must be online
        // so the module stores a verified player UUID rather than a raw name.
        if (action.equals("+whitelist")) {
            if (!sender.getName().getString().equalsIgnoreCase("Neptune_XD") || argument.isEmpty()) return;
            Player target = findPlayer(argument);
            if (target != null && target != mc.player) whitelist.add(target.getUUID());
            return;
        }

        // All other commands are restricted to the owner and approved UUIDs.
        if (!sender.getName().getString().equalsIgnoreCase("Neptune_XD")
            && !whitelist.contains(sender.getUUID())) return;

        switch (action) {
            case "+follow", "+come" -> {
                Player target = argument.isEmpty() || argument.equalsIgnoreCase("me")
                    ? sender : findPlayer(argument);
                if (target != null) {
                    controller = target.getUUID();
                    protectedPlayers.clear();
                    mode = Mode.FOLLOW;
                }
            }
            case "+wander" -> {
                controller = sender.getUUID();
                protectedPlayers.clear();
                mode = Mode.WANDER;
                chooseWanderDirection();
            }
            case "+protect" -> {
                protectedPlayers.clear();
                if (argument.equalsIgnoreCase("@a")) {
                    for (Player player : mc.level.players()) {
                        if (player != mc.player) protectedPlayers.add(player.getUUID());
                    }
                } else {
                    Player target = argument.isEmpty() || argument.equalsIgnoreCase("me")
                        ? sender : findPlayer(argument);
                    if (target != null) protectedPlayers.add(target.getUUID());
                }
                if (!protectedPlayers.isEmpty()) {
                    controller = sender.getUUID();
                    mode = Mode.PROTECT;
                }
            }
            case "+guard" -> {
                protectedPlayers.clear();
                protectedPlayers.add(sender.getUUID());
                controller = sender.getUUID();
                mode = Mode.GUARD;
            }
            case "+stay" -> {
                controller = sender.getUUID();
                protectedPlayers.clear();
                mode = Mode.STAY;
            }
            case "+stop" -> {
                controller = null;
                protectedPlayers.clear();
                mode = Mode.IDLE;
            }
            default -> {
                // Unknown chat is ignored; no arbitrary commands are ever run.
            }
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (attackCooldown > 0) attackCooldown--;
        if (mode == Mode.WANDER && --wanderTicks <= 0) chooseWanderDirection();
        if ((mode == Mode.PROTECT || mode == Mode.GUARD) && defendMobs.get()) defendProtectedPlayers();
    }

    @EventHandler
    private void onMove(PlayerMoveEvent event) {
        if (mc.player == null || mc.level == null || event.movement == null) return;

        Vec3 destination;
        double stopDistance = followDistance.get();

        if (mode == Mode.FOLLOW) {
            Player target = findPlayer(controller);
            if (target == null) {
                mode = Mode.IDLE;
                controller = null;
                return;
            }
            destination = target.position();
        } else if (mode == Mode.PROTECT) {
            Player target = nearestProtectedPlayer();
            if (target == null) {
                mode = Mode.IDLE;
                protectedPlayers.clear();
                return;
            }
            destination = target.position();
            stopDistance = Math.max(3.0, followDistance.get());
        } else if (mode == Mode.WANDER) {
            destination = mc.player.position().add(wanderX * 8.0, 0, wanderZ * 8.0);
            stopDistance = 0.5;
        } else {
            return;
        }

        double dx = destination.x - mc.player.getX();
        double dz = destination.z - mc.player.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance <= stopDistance || distance < 1.0E-4) {
            event.movement = new Vec3(0, event.movement.y, 0);
            return;
        }

        double speed = moveSpeed.get();
        double scale = mode == Mode.WANDER ? speed
            : Math.min(speed, Math.max(0.08, (distance - stopDistance) * 0.12));
        event.movement = new Vec3(dx / distance * scale, event.movement.y, dz / distance * scale);
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0f));
        if (mc.player.horizontalCollision && mc.player.onGround()) mc.player.jumpFromGround();
    }

    private void defendProtectedPlayers() {
        if (attackCooldown > 0 || mc.gameMode == null) return;
        Monster closestMonster = null;
        double bestDistance = 5.0 * 5.0;

        for (UUID id : protectedPlayers) {
            Player protectedPlayer = findPlayer(id);
            if (protectedPlayer == null || !protectedPlayer.isAlive()) continue;

            for (Monster monster : mc.level.getEntitiesOfClass(
                Monster.class, protectedPlayer.getBoundingBox().inflate(5.0),
                entity -> entity.isAlive() && !entity.isRemoved())) {
                double distance = mc.player.distanceToSqr(monster);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    closestMonster = monster;
                }
            }
        }

        if (closestMonster == null || mc.player.distanceTo(closestMonster) > 4.2
            || !mc.player.hasLineOfSight(closestMonster)) return;

        double dx = closestMonster.getX() - mc.player.getX();
        double dz = closestMonster.getZ() - mc.player.getZ();
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        mc.gameMode.attack(mc.player, closestMonster);
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        attackCooldown = 12;
    }

    private void chooseWanderDirection() {
        double angle = random.nextDouble() * Math.PI * 2.0;
        wanderX = Math.cos(angle);
        wanderZ = Math.sin(angle);
        wanderTicks = 35 + random.nextInt(46);
    }

    private Player nearestProtectedPlayer() {
        Player result = null;
        double best = Double.MAX_VALUE;
        for (UUID id : protectedPlayers) {
            Player player = findPlayer(id);
            if (player == null || !player.isAlive()) continue;
            double distance = mc.player.distanceToSqr(player);
            if (distance < best) {
                best = distance;
                result = player;
            }
        }
        return result;
    }

    private Player findPlayer(UUID id) {
        if (id == null || mc.level == null) return null;
        for (Player player : mc.level.players()) {
            if (id.equals(player.getUUID())) return player;
        }
        return null;
    }

    private Player findPlayer(String name) {
        if (name == null || mc.level == null) return null;
        for (Player player : mc.level.players()) {
            if (player.getName().getString().equalsIgnoreCase(name)) return player;
        }
        return null;
    }

    private enum Mode { IDLE, FOLLOW, WANDER, PROTECT, GUARD, STAY }
}
