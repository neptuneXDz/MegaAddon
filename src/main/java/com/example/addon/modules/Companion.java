package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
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
    private static final String OWNER_NAME = "Neptune_XD";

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
        if (mc.player == null || mc.level == null || mc.gui == null) return;

        String line = event.getMessage().getString().trim();
        Player sender = null;
        String command = null;

        // Extract the speaker token first, then resolve that exact username.
        // Matching a separate regex for every online player can misidentify a
        // sender when names also appear in rank/prefix text or message content.
        Matcher angleChat = Pattern.compile(
            "^\\s*(?:\\[[^\\]]+\\]\\s*)*<([^>]+)>\\s*(.*)$"
        ).matcher(line);
        Matcher colonChat = Pattern.compile(
            "^\\s*(?:\\[[^\\]]+\\]\\s*)*([^:]+):\\s*(.*)$"
        ).matcher(line);

        String speakerName = null;
        if (angleChat.matches()) {
            speakerName = angleChat.group(1).trim();
            command = angleChat.group(2).trim();
        } else if (colonChat.matches()) {
            speakerName = colonChat.group(1).trim();
            command = colonChat.group(2).trim();
        }

        if (speakerName != null) {
            for (Player candidate : mc.level.players()) {
                if (candidate.getName().getString().equalsIgnoreCase(speakerName)) {
                    sender = candidate;
                    break;
                }
            }
        }

        if (sender == null || command == null || !command.startsWith("+")) return;
        if (mc.player.distanceTo(sender) > commandRange.get()) {
            notify("Ignored command from " + sender.getName().getString() + " (outside command range).");
            return;
        }

        String[] parts = command.split("\\s+", 2);
        String action = parts[0].toLowerCase(Locale.ROOT);
        String argument = parts.length > 1 ? parts[1].trim() : "";
        String senderName = sender.getName().getString();

        // Only the owner may change the whitelist. Targets must be online so
        // approvals are stored against verified UUIDs, not spoofable names.
        if (action.equals("+whitelist")) {
            if (!senderName.equalsIgnoreCase(OWNER_NAME)) {
                notify("Only " + OWNER_NAME + " can whitelist players.");
                return;
            }
            if (argument.isEmpty()) {
                notify("Usage: +whitelist <player>");
                return;
            }
            Player target = findPlayer(argument);
            if (target == null || target == mc.player) {
                notify("Could not whitelist " + argument + ": player is not online.");
                return;
            }
            if (whitelist.add(target.getUUID())) notify("Whitelisted " + target.getName().getString() + ".");
            else notify(target.getName().getString() + " is already whitelisted.");
            return;
        }

        if (!senderName.equalsIgnoreCase(OWNER_NAME) && !whitelist.contains(sender.getUUID())) {
            notify("Ignored command from non-whitelisted player " + senderName + ".");
            return;
        }

        switch (action) {
            case "+follow", "+come" -> {
                Player target = argument.isEmpty() || argument.equalsIgnoreCase("me")
                    ? sender : findPlayer(argument);
                if (target == null) {
                    notify("Follow target not found: " + argument + ".");
                    return;
                }
                controller = target.getUUID();
                protectedPlayers.clear();
                mode = Mode.FOLLOW;
                notify("Following " + target.getName().getString() + " (requested by " + senderName + ").");
            }
            case "+wander" -> {
                controller = sender.getUUID();
                protectedPlayers.clear();
                mode = Mode.WANDER;
                chooseWanderDirection();
                notify(senderName + " commanded me to wander.");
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
                    notify("Protecting " + (argument.isEmpty() ? senderName : argument) + ".");
                } else notify("No valid players found to protect.");
            }
            case "+guard" -> {
                protectedPlayers.clear();
                protectedPlayers.add(sender.getUUID());
                controller = sender.getUUID();
                mode = Mode.GUARD;
                notify("Guarding " + senderName + ".");
            }
            case "+stay" -> {
                controller = sender.getUUID();
                protectedPlayers.clear();
                mode = Mode.STAY;
                notify("Staying in place.");
            }
            case "+stop" -> {
                controller = null;
                protectedPlayers.clear();
                mode = Mode.IDLE;
                notify("Commands stopped.");
            }
            default -> notify("Unknown command: " + action + ".");
        }
    }

    private void notify(String message) {
        ChatUtils.sendMsg(Component.literal("§8[§bCompanion§8] §f" + message));
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        if (attackCooldown > 0) attackCooldown--;
        if (mode == Mode.WANDER && --wanderTicks <= 0) chooseWanderDirection();
        if (mode == Mode.FOLLOW || mode == Mode.PROTECT || mode == Mode.WANDER) updateMovement();
        if ((mode == Mode.PROTECT || mode == Mode.GUARD) && defendMobs.get()) defendProtectedPlayers();
    }

    // PlayerMoveEvent is observational in Meteor: changing its Vec3 does not
    // alter Entity.move's argument. Drive the local player's velocity instead.
    private void updateMovement() {
        Vec3 destination;
        double stopDistance = followDistance.get();

        if (mode == Mode.FOLLOW) {
            Player target = findPlayer(controller);
            if (target == null) {
                mode = Mode.IDLE;
                controller = null;
                notify("Follow target left or is no longer available.");
                return;
            }
            destination = target.position();
        } else if (mode == Mode.PROTECT) {
            Player target = nearestProtectedPlayer();
            if (target == null) {
                mode = Mode.IDLE;
                protectedPlayers.clear();
                notify("No protected players are available.");
                return;
            }
            destination = target.position();
            stopDistance = Math.max(3.0, followDistance.get());
        } else if (mode == Mode.WANDER) {
            destination = mc.player.position().add(wanderX * 8.0, 0, wanderZ * 8.0);
            stopDistance = 0.5;
        } else return;

        double dx = destination.x - mc.player.getX();
        double dz = destination.z - mc.player.getZ();
        double distance = Math.sqrt(dx * dx + dz * dz);
        if (distance <= stopDistance || distance < 1.0E-4) {
            Vec3 velocity = mc.player.getDeltaMovement();
            mc.player.setDeltaMovement(0, velocity.y, 0);
            return;
        }

        double speed = moveSpeed.get();
        double scale = mode == Mode.WANDER ? speed
            : Math.min(speed, Math.max(0.08, (distance - stopDistance) * 0.12));
        mc.player.setDeltaMovement(dx / distance * scale, mc.player.getDeltaMovement().y, dz / distance * scale);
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
