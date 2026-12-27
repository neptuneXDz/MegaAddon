package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Resource-focused mining automation. This first release implements the Ore Hunt
 * workflow; additional mining patterns can build on the same target/progress system.
 */
public class MegaMining extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgSafety = settings.createGroup("Safety");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<List<Block>> targets = sgGeneral.add(new BlockListSetting.Builder()
        .name("target-blocks")
        .description("Blocks MegaMining is allowed to mine. Remove blocks you do not want.")
        .defaultValue(
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE,
            Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE,
            Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE,
            Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE,
            Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
            Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE,
            Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS
        )
        .build());

    private final Setting<Integer> targetCount = sgGeneral.add(new IntSetting.Builder()
        .name("target-block-count")
        .description("Stop after this many selected target blocks have been mined. Set target-blocks to one resource for an exact resource mission.")
        .defaultValue(64)
        .min(1)
        .sliderRange(1, 256)
        .build());

    private final Setting<Integer> range = sgGeneral.add(new IntSetting.Builder()
        .name("search-range")
        .description("Maximum distance to search around you for target blocks, including ores behind mineable blocks.")
        .defaultValue(6)
        .min(2)
        .sliderRange(2, 12)
        .build());

    private final Setting<Integer> scanInterval = sgGeneral.add(new IntSetting.Builder()
        .name("scan-interval")
        .description("Ticks between ore scans. Higher values reduce client workload.")
        .defaultValue(10)
        .min(2)
        .sliderRange(2, 40)
        .build());

    private final Setting<Boolean> walkToOre = sgSafety.add(new BoolSetting.Builder()
        .name("walk-to-ore")
        .description("Walk directly toward the selected ore while clearing a player-sized tunnel.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> collectOreDrops = sgSafety.add(new BoolSetting.Builder()
        .name("collect-ore-drops")
        .description("Automatically walk over nearby dropped ore resources and pick them up.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> autoTool = sgSafety.add(new BoolSetting.Builder()
        .name("auto-tool")
        .description("Select the fastest suitable hotbar tool for the current target.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> stopAtGoal = sgSafety.add(new BoolSetting.Builder()
        .name("stop-at-goal")
        .description("Automatically disable MegaMining when the target block count is reached.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> renderTarget = sgRender.add(new BoolSetting.Builder()
        .name("render-target")
        .description("Highlight the ore currently being mined.")
        .defaultValue(true)
        .build());

    private final Setting<SettingColor> targetColor = sgRender.add(new ColorSetting.Builder()
        .name("target-color")
        .description("Colour used to highlight the current mining target.")
        .defaultValue(new SettingColor(255, 190, 55, 70))
        .build());

    private final Setting<SettingColor> targetLineColor = sgRender.add(new ColorSetting.Builder()
        .name("target-line-color")
        .description("Outline colour for the current mining target.")
        .defaultValue(new SettingColor(255, 190, 55, 230))
        .build());

    private BlockPos activeTarget;
    private BlockPos activeOre;
    private int scanTicks;
    private int minedBlocks;
    private int previousSlot = -1;
    private boolean goalMessageSent;
    private boolean walkingForced;
    private boolean jumpForced;

    public MegaMining() {
        super(AddonTemplate.CATEGORY, "mega-mining",
            "Mines configured resource blocks nearby, manages tool selection and tracks mission progress.");
    }

    @Override
    public void onActivate() {
        activeTarget = null;
        activeOre = null;
        scanTicks = scanInterval.get();
        minedBlocks = 0;
        previousSlot = -1;
        goalMessageSent = false;
        ChatUtils.sendMsg(Component.literal("Ore Hunt started. Searching for " + targetCount.get() + " selected target blocks."));
    }

    @Override
    public void onDeactivate() {
        restoreSlot();
        activeTarget = null;
        activeOre = null;
        stopWalking();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null) return;

        if (minedBlocks >= targetCount.get()) {
            finishGoal();
            return;
        }

        if (activeOre != null && mc.level.getBlockState(activeOre).isAir()) {
            activeOre = null;
            stopWalking();
        }

        if (activeTarget != null) {
            BlockState state = mc.level.getBlockState(activeTarget);
            if (state.isAir() || !BlockUtils.canBreak(activeTarget, state)) {
                activeTarget = null;
                restoreSlot();
            } else {
                if (!isWithinRange(activeTarget)) {
                    activeTarget = null;
                    restoreSlot();
                } else {
                    updateWalking(true);
                    BlockUtils.breakBlock(activeTarget, true);
                    return;
                }
            }
        }

        // Only search for a new ore on the configured interval. Once an ore is
        // selected, keep advancing the tunnel every tick instead of pausing
        // between each obstruction.
        if (activeOre == null) {
            if (++scanTicks < scanInterval.get()) return;
            scanTicks = 0;
            activeOre = findNearestTarget();
            if (activeOre == null) return;
        }

        BlockPos nextBlock = findNextBlockToward(activeOre);
        if (nextBlock == null) {
            // Do not keep forcing forward movement when there is no reachable
            // block to clear. This prevents Walk to Ore from pinning the player
            // against an obstruction and restricting manual movement.
            stopWalking();
            return;
        }

        updateWalking(true);
        activeTarget = nextBlock;
        if (autoTool.get()) selectBestTool(mc.level.getBlockState(nextBlock));
        BlockUtils.breakBlock(nextBlock, true);
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (activeTarget == null || !activeTarget.equals(event.pos)) return;
        if (event.oldState.isAir() || !event.newState.isAir()) return;

        if (targets.get().contains(event.oldState.getBlock())) {
            minedBlocks++;
            ChatUtils.sendMsg(Component.literal("Mined " + event.oldState.getBlock().getName().getString()
                + " | Progress: " + minedBlocks + "/" + targetCount.get()));
        }

        activeTarget = null;
        if (targets.get().contains(event.oldState.getBlock())) {
            activeOre = null;
            scanTicks = scanInterval.get() - 1;
            stopWalking();
        }
        restoreSlot();
        if (minedBlocks >= targetCount.get()) finishGoal();
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!renderTarget.get() || activeTarget == null || mc.level == null) return;
        if (mc.level.getBlockState(activeTarget).isAir()) return;
        event.renderer.box(activeTarget, targetColor.get(), targetLineColor.get(), ShapeMode.Both, 0);
    }

    // Prioritise collecting resource drops before resuming the current mining target.
    private boolean collectNearbyOreDrops() {
        if (mc.player == null || mc.level == null) return false;

        ItemEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        double searchDistance = (double) range.get() * range.get();
        for (ItemEntity itemEntity : mc.level.getEntitiesOfClass(
            ItemEntity.class, mc.player.getBoundingBox().inflate(range.get()),
            entity -> isOreDrop(entity.getItem().getItem())
        )) {
            double distance = mc.player.distanceToSqr(itemEntity);
            if (distance > searchDistance || distance >= nearestDistance) continue;
            nearest = itemEntity;
            nearestDistance = distance;
        }

        if (nearest == null) return false;
        if (nearestDistance <= 1.8 * 1.8) {
            stopWalking();
            return false;
        }

        // Walk directly to the item; vanilla item pickup handles the actual collection.
        double dx = nearest.getX() - mc.player.getX();
        double dz = nearest.getZ() - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYRot(yaw);
        mc.options.keyUp.setDown(true);
        walkingForced = true;
        return true;
    }

    private boolean isOreDrop(Item item) {
        return item == Items.COAL
            || item == Items.RAW_IRON
            || item == Items.RAW_COPPER
            || item == Items.RAW_GOLD
            || item == Items.GOLD_NUGGET
            || item == Items.REDSTONE
            || item == Items.LAPIS_LAZULI
            || item == Items.DIAMOND
            || item == Items.EMERALD
            || item == Items.QUARTZ
            || item == Items.ANCIENT_DEBRIS;
    }

    private BlockPos findNearestTarget() {
        BlockPos origin = mc.player.blockPosition();
        int r = range.get();
        double maxDistance = (double) r * r;
        double nearestDistance = Double.MAX_VALUE;
        BlockPos nearest = null;

        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    double distance = (double) x * x + (double) y * y + (double) z * z;
                    if (distance > maxDistance || distance >= nearestDistance) continue;

                    BlockPos pos = origin.offset(x, y, z);
                    BlockState state = mc.level.getBlockState(pos);
                    if (!targets.get().contains(state.getBlock())) continue;

                    nearest = pos.immutable();
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }


    // Finds the first solid block intersecting the player's actual collision
    // footprint while following the route to the ore. Sampling the full player
    // bounding box (rather than a single centre line) clears the extra corner
    // blocks needed to walk diagonally without clipping into walls.
    private BlockPos findNextBlockToward(BlockPos target) {
        AABB playerBox = mc.player.getBoundingBox();
        double dx = target.getX() + 0.5 - mc.player.getX();
        double dy = target.getY() - mc.player.getY();
        double dz = target.getZ() + 0.5 - mc.player.getZ();
        double longestAxis = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        int steps = Math.max(1, (int) Math.ceil(longestAxis * 10.0));

        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            AABB sweptBox = playerBox.move(dx * t, dy * t, dz * t);

            int minX = net.minecraft.core.BlockPos.containing(sweptBox.minX + 1.0E-5, 0, 0).getX();
            int minY = net.minecraft.core.BlockPos.containing(0, sweptBox.minY + 1.0E-5, 0).getY();
            int minZ = net.minecraft.core.BlockPos.containing(0, 0, sweptBox.minZ + 1.0E-5).getZ();
            int maxX = (int) Math.floor(sweptBox.maxX - 1.0E-5);
            int maxY = (int) Math.floor(sweptBox.maxY - 1.0E-5);
            int maxZ = (int) Math.floor(sweptBox.maxZ - 1.0E-5);

            BlockPos nearestObstruction = null;
            double nearestDistance = Double.MAX_VALUE;
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    for (int z = minZ; z <= maxZ; z++) {
                        BlockPos pos = new BlockPos(x, y, z);
                        BlockState state = mc.level.getBlockState(pos);
                        if (state.isAir() || state.getCollisionShape(mc.level, pos).isEmpty()) continue;

                        double distance = mc.player.distanceToSqr(
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5
                        );
                        if (distance < nearestDistance) {
                            nearestObstruction = pos;
                            nearestDistance = distance;
                        }
                    }
                }
            }

            if (nearestObstruction != null) {
                if (nearestDistance > 4.5 * 4.5) return null;
                BlockState state = mc.level.getBlockState(nearestObstruction);
                if (!BlockUtils.canBreak(nearestObstruction, state)) return null;
                return nearestObstruction.immutable();
            }
        }
        return null;
    }

    // Lightweight built-in steering; avoids an external pathfinder dependency.
    // Approaches the ore in a straight line and stops close enough for mining.
    private void updateWalking(boolean hasReachableTarget) {
        if (mc.player == null || !walkToOre.get() || activeOre == null || !hasReachableTarget) {
            stopWalking();
            return;
        }

        double dx = activeOre.getX() + 0.5 - mc.player.getX();
        double dy = activeOre.getY() - mc.player.getY();
        double dz = activeOre.getZ() + 0.5 - mc.player.getZ();
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);

        // Hold jump while the selected ore is meaningfully above the player.
        // This lets vanilla jumping climb the cleared staircase/tunnel as
        // MegaMining removes the next blocks in the swept player-sized route.
        boolean shouldJump = dy > 0.8;
        if (shouldJump) {
            mc.options.keyJump.setDown(true);
            jumpForced = true;
        } else if (jumpForced) {
            mc.options.keyJump.setDown(false);
            jumpForced = false;
        }

        if (horizontalDistance <= 1.2) {
            stopForwardMovement();
            return;
        }

        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        mc.player.setYRot(yaw);
        mc.options.keyUp.setDown(true);
        walkingForced = true;
    }

    private void stopForwardMovement() {
        if (mc.options != null && walkingForced) {
            mc.options.keyUp.setDown(false);
            walkingForced = false;
        }
    }

    private void stopWalking() {
        // Only release movement keys that MegaMining itself forced.
        if (mc.options != null) {
            stopForwardMovement();
            if (jumpForced) {
                mc.options.keyJump.setDown(false);
                jumpForced = false;
            }
        }
    }

    private boolean isWithinRange(BlockPos pos) {
        double max = (double) range.get() * range.get();
        return mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= max;
    }

    private void selectBestTool(BlockState state) {
        FindItemResult tool = InvUtils.findFastestTool(state);
        if (!tool.found()) return;
        int selected = mc.player.getInventory().getSelectedSlot();
        if (tool.slot() == selected) return;
        if (previousSlot == -1) previousSlot = selected;
        InvUtils.swap(tool.slot(), false);
    }

    private void restoreSlot() {
        if (previousSlot == -1 || mc.player == null) return;
        InvUtils.swap(previousSlot, false);
        previousSlot = -1;
    }

    private void finishGoal() {
        if (goalMessageSent) return;
        goalMessageSent = true;
        ChatUtils.sendMsg(Component.literal("Mining goal reached: " + minedBlocks + "/" + targetCount.get() + " target blocks mined."));
        if (stopAtGoal.get()) toggle();
    }
}
