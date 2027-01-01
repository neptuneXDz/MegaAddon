package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.DoAttackEvent;
import meteordevelopment.meteorclient.events.entity.player.DoItemUseEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.events.world.BlockUpdateEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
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
import net.minecraft.util.Mth;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

public class AreaTools extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgAutoDig = settings.createGroup("Auto Dig");
    private final SettingGroup sgGrief = settings.createGroup("Grief Detection");
    private final SettingGroup sgBuilding = settings.createGroup("Building");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Mode> mode = sgGeneral.add(new EnumSetting.Builder<Mode>()
        .name("mode")
        .description("Choose what AreaTools does inside the selected area.")
        .defaultValue(Mode.AutoDig)
        .build());

    private final Setting<Boolean> selectArea = sgGeneral.add(new BoolSetting.Builder()
        .name("select-area")
        .description("Enable corner selection: right-click the first corner, then left-click the second.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> chatNotifications = sgGeneral.add(new BoolSetting.Builder()
        .name("chat-notifications")
        .description("Send selection, mining and detected-change messages to chat.")
        .defaultValue(true)
        .build());

    private final Setting<Boolean> autoRepair = sgBuilding.add(new BoolSetting.Builder()
        .name("auto-repair")
        .description("Keep monitoring the selected hollow shell and rebuild blocks when they are removed.")
        .defaultValue(false)
        .visible(() -> mode.get() == Mode.Building)
        .build());

    private final Setting<Integer> repairScanInterval = sgBuilding.add(new IntSetting.Builder()
        .name("repair-scan-interval")
        .description("Ticks between checks for missing shell blocks while Auto Repair is enabled.")
        .defaultValue(40)
        .min(10)
        .sliderRange(10, 200)
        .visible(() -> mode.get() == Mode.Building && autoRepair.get())
        .build());

    private final Setting<Integer> maxBuildingBlocks = sgBuilding.add(new IntSetting.Builder()
        .name("maximum-building-blocks")
        .description("Safety limit for the full building footprint and height before generating the shell.")
        .defaultValue(8192)
        .min(1)
        .sliderRange(512, 32768)
        .visible(() -> mode.get() == Mode.Building)
        .build());

    private final Setting<Integer> buildingHeight = sgBuilding.add(new IntSetting.Builder()
        .name("height")
        .description("Height of the hollow box, including its floor and roof.")
        .defaultValue(5)
        .min(2)
        .sliderRange(2, 32)
        .visible(() -> mode.get() == Mode.Building)
        .build());

    private final Setting<List<Block>> buildingWhitelist = sgBuilding.add(new BlockListSetting.Builder()
        .name("block-whitelist")
        .description("Only use these blocks when the list is non-empty.")
        .visible(() -> mode.get() == Mode.Building)
        .build());

    private final Setting<List<Block>> buildingBlacklist = sgBuilding.add(new BlockListSetting.Builder()
        .name("block-blacklist")
        .description("Never use these blocks for construction.")
        .visible(() -> mode.get() == Mode.Building)
        .build());

    private final Setting<Integer> maxAreaBlocks = sgAutoDig.add(new IntSetting.Builder()
        .name("maximum-area-blocks")
        .description("Safety limit for the total volume Auto Dig will scan.")
        .defaultValue(8192)
        .min(1)
        .sliderRange(512, 32768)
        .visible(() -> mode.get() == Mode.AutoDig)
        .build());

    private final Setting<Boolean> legitMode = sgAutoDig.add(new BoolSetting.Builder()
        .name("legit-mode")
        .description("Walks toward the nearest block and smoothly aims at it before mining.")
        .defaultValue(false)
        .visible(() -> mode.get() == Mode.AutoDig)
        .build());

    private final Setting<Integer> turnSpeed = sgAutoDig.add(new IntSetting.Builder()
        .name("aim-speed")
        .description("Maximum visible rotation change per tick while approaching a block.")
        .defaultValue(8)
        .min(1)
        .sliderRange(1, 30)
        .visible(() -> mode.get() == Mode.AutoDig && legitMode.get())
        .build());

    private final Setting<Double> approachDistance = sgAutoDig.add(new meteordevelopment.meteorclient.settings.DoubleSetting.Builder()
        .name("approach-distance")
        .description("Stop walking and start mining when this close to the block.")
        .defaultValue(3.8)
        .min(2.5)
        .sliderRange(2.5, 5.0)
        .visible(() -> mode.get() == Mode.AutoDig && legitMode.get())
        .build());

    private final Setting<Boolean> skipBlockEntities = sgAutoDig.add(new BoolSetting.Builder()
        .name("skip-block-entities")
        .description("Do not mine chests, furnaces and other blocks with block entities.")
        .defaultValue(true)
        .visible(() -> mode.get() == Mode.AutoDig)
        .build());

    private final Setting<Boolean> renderSelection = sgRender.add(new BoolSetting.Builder()
        .name("render-selection")
        .description("Draw the selected cuboid in the world.")
        .defaultValue(true)
        .build());

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("Colour of the selected area's faces.")
        .defaultValue(new SettingColor(70, 160, 255, 30))
        .build());

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("Colour of the selected area's outline.")
        .defaultValue(new SettingColor(70, 160, 255, 230))
        .build());

    private BlockPos firstCorner;
    private BlockPos secondCorner;
    private final List<BlockPos> pendingBlocks = new ArrayList<>();
    private final List<BlockPos> buildingBlocks = new ArrayList<>();
    private boolean waitingForBuildingBlocks;
    private boolean buildCompleteNotified;
    private int buildScanTicks;
    private int buildingCursor;
    private BlockPos activeTarget;
    private boolean autoDigPrepared;
    private boolean areaTooLarge;
    private boolean movementCaptured;
    private Mode lastMode;
    private boolean wasUp, wasDown, wasLeft, wasRight, wasSprint, wasJump;

    public AreaTools() {
        super(AddonTemplate.CATEGORY, "area-tools",
            "Selects a cuboid for automatic mining or detecting block placements and breaks.");
    }

    @Override
    public void onActivate() {
        firstCorner = null;
        secondCorner = null;
        pendingBlocks.clear();
        buildingBlocks.clear();
        areaTooLarge = false;
        waitingForBuildingBlocks = false;
        buildCompleteNotified = false;
        buildScanTicks = 0;
        buildingCursor = 0;
        activeTarget = null;
        autoDigPrepared = false;
        areaTooLarge = false;
        lastMode = mode.get();
        selectArea.set(true);
        message("Right-click the first corner, then left-click the second corner.");
    }

    @Override
    public void onDeactivate() {
        stopMovement();
        if (mc.gameMode != null && activeTarget != null) mc.gameMode.stopDestroyBlock();
        pendingBlocks.clear();
        buildingBlocks.clear();
        activeTarget = null;
    }

    @EventHandler
    private void onFirstCorner(DoItemUseEvent event) {
        if (!selectArea.get() || mc.player == null || !(mc.hitResult instanceof BlockHitResult hit)) return;

        event.setCancelled(true);
        firstCorner = hit.getBlockPos().immutable();
        secondCorner = null;
        pendingBlocks.clear();
        activeTarget = null;
        autoDigPrepared = false;
        message("First corner set at " + format(firstCorner) + ". Left-click the second corner.");
    }

    @EventHandler
    private void onSecondCorner(DoAttackEvent event) {
        if (!selectArea.get() || mc.player == null) return;

        event.setCancelled(true);
        if (firstCorner == null) {
            message("Set the first corner first by right-clicking a block.");
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult hit)) {
            message("Look at a block to set the second corner.");
            return;
        }

        secondCorner = hit.getBlockPos().immutable();
        selectArea.set(false);
        pendingBlocks.clear();
        activeTarget = null;
        autoDigPrepared = false;
        areaTooLarge = false;
        message("Area selected: " + dimensions() + " blocks. Mode: " + mode.get() + ".");
        if (mode.get() == Mode.AutoDig) prepareAutoDig();
        else if (mode.get() == Mode.Building) prepareBuilding();
        else message("Grief Detection is monitoring block placements and breaks in this area.");
    }

    @EventHandler
    private void onBlockUpdate(BlockUpdateEvent event) {
        if (mode.get() != Mode.GriefDetection || !hasSelection() || !inside(event.pos)) return;

        String action;
        if (event.oldState.isAir() && !event.newState.isAir()) {
            action = "placed " + event.newState.getBlock().getName().getString();
        } else if (!event.oldState.isAir() && event.newState.isAir()) {
            action = "broke " + event.oldState.getBlock().getName().getString();
        } else {
            // Ignore non-placement/break state updates such as doors, crops, switches and containers.
            return;
        }

        message("Detected " + action + " at " + format(event.pos) + " (player unknown).");
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mode.get() != lastMode) {
            stopMovement();
            if (mc.gameMode != null && activeTarget != null) mc.gameMode.stopDestroyBlock();
            activeTarget = null;
            pendingBlocks.clear();
            buildingBlocks.clear();
            autoDigPrepared = false;
            areaTooLarge = false;
            waitingForBuildingBlocks = false;
            buildCompleteNotified = false;
            buildScanTicks = 0;
            buildingCursor = 0;
            lastMode = mode.get();
            if (hasSelection() && mc.level != null) {
                if (lastMode == Mode.AutoDig) prepareAutoDig();
                else if (lastMode == Mode.Building) prepareBuilding();
                else message("Grief Detection is monitoring block placements and breaks in this area.");
            }
        }
        if (mode.get() == Mode.Building) {
            onBuildingTick();
            return;
        }
        if (mode.get() != Mode.AutoDig || !hasSelection() || mc.player == null || mc.level == null) return;
        if (!autoDigPrepared) prepareAutoDig();
        if (areaTooLarge) return;
        if (pendingBlocks.isEmpty()) {
            message("Auto Dig finished: no remaining breakable blocks in the selected area.");
            toggle();
            return;
        }

        if (activeTarget != null && !mc.level.hasChunkAt(activeTarget)) {
            // Keep unloaded positions queued and wait until their chunks are available.
            activeTarget = null;
        }

        if (activeTarget != null) {
            BlockState state = mc.level.getBlockState(activeTarget);
            if (state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(activeTarget) != null)
                || !BlockUtils.canBreak(activeTarget, state)) {
                pendingBlocks.remove(activeTarget);
                activeTarget = null;
            } else if (legitMode.get()) {
                if (inReach(activeTarget)) {
                    stopMovement();
                    aimAt(activeTarget);
                    BlockUtils.breakBlock(activeTarget, true);
                } else walkTo(activeTarget);
                return;
            } else if (inReach(activeTarget)) {
                BlockUtils.breakBlock(activeTarget, true);
                return;
            } else activeTarget = null;
        }

        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (BlockPos pos : pendingBlocks) {
            if (!mc.level.hasChunkAt(pos)) continue;
            BlockState state = mc.level.getBlockState(pos);
            if (state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(pos) != null)
                || !BlockUtils.canBreak(pos, state)) continue;

            double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            if ((legitMode.get() || distance <= 25.0) && distance < nearestDistance) {
                nearest = pos;
                nearestDistance = distance;
            }
        }

        if (nearest != null) {
            activeTarget = nearest;
            if (legitMode.get() && !inReach(activeTarget)) walkTo(activeTarget);
            else {
                stopMovement();
                if (legitMode.get()) aimAt(activeTarget);
                BlockUtils.breakBlock(activeTarget, true);
            }
        } else {
            stopMovement();
            // Remove positions which have already become air or cannot be mined.
            pendingBlocks.removeIf(pos -> {
                if (!mc.level.hasChunkAt(pos)) return false;
                BlockState state = mc.level.getBlockState(pos);
                return state.isAir() || (skipBlockEntities.get() && mc.level.getBlockEntity(pos) != null)
                    || !BlockUtils.canBreak(pos, state);
            });
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        if (!renderSelection.get() || !hasSelection()) return;

        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int minY = Math.min(firstCorner.getY(), secondCorner.getY());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX()) + 1;
        int maxY = Math.max(firstCorner.getY(), secondCorner.getY()) + 1;
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ()) + 1;

        event.renderer.box(minX, minY, minZ, maxX, maxY, maxZ,
            sideColor.get(), lineColor.get(), ShapeMode.Both, 0);
    }

    private void prepareBuilding() {
        buildingBlocks.clear();
        waitingForBuildingBlocks = false;
        buildCompleteNotified = false;
        buildScanTicks = 0;
        buildingCursor = 0;
        if (!hasSelection() || mc.level == null) return;

        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ());
        int baseY = Math.min(firstCorner.getY(), secondCorner.getY());
        int topY = baseY + buildingHeight.get() - 1;
        long width = (long) maxX - minX + 1;
        long depth = (long) maxZ - minZ + 1;
        long height = buildingHeight.get();
        long limit = maxBuildingBlocks.get();
        boolean tooLarge = width < 1 || depth < 1 || height < 1
            || width > limit || depth > limit || height > limit
            || width * depth > limit || width * depth * height > limit;
        if (tooLarge) {
            message("Building area exceeds the maximum size of " + maxBuildingBlocks.get() + " volume blocks.");
            areaTooLarge = true;
            return;
        }

        // Build the floor, four walls and roof of a hollow rectangular shell.
        for (int y = baseY; y <= topY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean floorOrRoof = y == baseY || y == topY;
                    boolean wall = x == minX || x == maxX || z == minZ || z == maxZ;
                    if (floorOrRoof || wall) buildingBlocks.add(new BlockPos(x, y, z));
                }
            }
        }
        message("Building queued " + buildingBlocks.size() + " shell positions (" + (maxX - minX + 1) + " x " + (maxZ - minZ + 1) + ", height " + buildingHeight.get() + "). Put eligible blocks in your hotbar.");
    }

    private void onBuildingTick() {
        if (!hasSelection() || mc.player == null || mc.level == null || areaTooLarge) return;

        // Only inspect loaded positions; do not trigger chunk loads or mistake unloaded chunks for air.
        buildingBlocks.removeIf(pos -> mc.level.hasChunkAt(pos) && !mc.level.getBlockState(pos).canBeReplaced());
        if (buildingBlocks.isEmpty()) {
            if (!autoRepair.get()) {
                if (!buildCompleteNotified) {
                    message("Building complete: hollow box constructed.");
                    buildCompleteNotified = true;
                }
                toggle();
                return;
            }
            if (!buildCompleteNotified) {
                message("Building complete. Auto Repair is monitoring the shell for missing blocks.");
                buildCompleteNotified = true;
            }
            if (++buildScanTicks < repairScanInterval.get()) return;
            buildScanTicks = 0;
            scanMissingBuildingBlocks();
            if (buildingBlocks.isEmpty()) return;
            buildCompleteNotified = false;
        }

        FindItemResult blockSlot = InvUtils.findInHotbar(stack -> isAllowedBuildingBlock(stack));
        if (!blockSlot.found()) {
            if (!waitingForBuildingBlocks) message("No eligible building blocks found in your hotbar. Add blocks matching the whitelist and not in the blacklist.");
            waitingForBuildingBlocks = true;
            return;
        }
        waitingForBuildingBlocks = false;

        // Rotate through the queue so unsupported positions at the front cannot starve later blocks.
        int size = buildingBlocks.size();
        if (size == 0) return;
        buildingCursor = Math.floorMod(buildingCursor, size);
        int attempts = Math.min(size, 24);
        for (int checked = 0; checked < attempts; checked++) {
            int index = (buildingCursor + checked) % size;
            BlockPos pos = buildingBlocks.get(index);
            if (!mc.level.hasChunkAt(pos)) continue;
            if (!BlockUtils.canPlaceBlock(pos, true, blockFor(blockSlot))) continue;
            if (BlockUtils.place(pos, blockSlot, false, 0)) {
                buildingBlocks.remove(index);
                buildingCursor = buildingBlocks.isEmpty() ? 0 : index % buildingBlocks.size();
                return;
            }
        }
        buildingCursor = (buildingCursor + attempts) % size;
    }

    private void scanMissingBuildingBlocks() {
        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ());
        int baseY = Math.min(firstCorner.getY(), secondCorner.getY());
        int topY = baseY + buildingHeight.get() - 1;
        for (int y = baseY; y <= topY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean shell = y == baseY || y == topY || x == minX || x == maxX || z == minZ || z == maxZ;
                    if (!shell) continue;
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!mc.level.hasChunkAt(pos)) continue;
                    if (mc.level.getBlockState(pos).canBeReplaced() && !buildingBlocks.contains(pos)) buildingBlocks.add(pos);
                }
            }
        }
    }

    private boolean isAllowedBuildingBlock(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) return false;
        Block block = blockItem.getBlock();
        List<Block> whitelist = buildingWhitelist.get();
        return (whitelist.isEmpty() || whitelist.contains(block)) && !buildingBlacklist.get().contains(block);
    }

    private Block blockFor(FindItemResult result) {
        if (result.isOffhand()) {
            ItemStack stack = mc.player.getOffhandItem();
            return ((BlockItem) stack.getItem()).getBlock();
        }
        ItemStack stack = mc.player.getInventory().getItem(result.slot());
        return ((BlockItem) stack.getItem()).getBlock();
    }

    private void prepareAutoDig() {
        autoDigPrepared = true;
        pendingBlocks.clear();
        activeTarget = null;
        if (!hasSelection() || mc.level == null) return;

        int minX = Math.min(firstCorner.getX(), secondCorner.getX());
        int minY = Math.min(firstCorner.getY(), secondCorner.getY());
        int minZ = Math.min(firstCorner.getZ(), secondCorner.getZ());
        int maxX = Math.max(firstCorner.getX(), secondCorner.getX());
        int maxY = Math.max(firstCorner.getY(), secondCorner.getY());
        int maxZ = Math.max(firstCorner.getZ(), secondCorner.getZ());

        // Convert before subtraction so extreme coordinate differences cannot overflow as ints.
        long width = (long) maxX - minX + 1L;
        long height = (long) maxY - minY + 1L;
        long depth = (long) maxZ - minZ + 1L;
        long limit = maxAreaBlocks.get();
        if (width < 1 || height < 1 || depth < 1
            || width > limit || height > limit || depth > limit
            || width * height > limit || width * height * depth > limit) {
            message("Selected area exceeds the maximum volume of " + maxAreaBlocks.get() + " blocks. Increase the limit or select a smaller area.");
            areaTooLarge = true;
            return;
        }

        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pendingBlocks.add(new BlockPos(x, y, z));
                }
            }
        }
        message("Auto Dig queued " + pendingBlocks.size() + " positions." + (legitMode.get() ? " Legit Mode will walk to the nearest block." : " Move within 5 blocks of the area to mine."));
    }

    private void walkTo(BlockPos pos) {
        if (mc.player == null) return;
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(desiredYaw, targetPitch(pos));
        captureMovementKeys();
        mc.options.keyUp.setDown(true);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(mc.player.horizontalCollision);
    }

    private void aimAt(BlockPos pos) {
        if (mc.player == null) return;
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        float desiredYaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(desiredYaw, targetPitch(pos));
    }

    private float targetPitch(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - mc.player.getEyeY();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        return (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private void rotateToward(float yaw, float pitch) {
        float maxTurn = turnSpeed.get();
        float yawDelta = Mth.wrapDegrees(yaw - mc.player.getYRot());
        float pitchDelta = pitch - mc.player.getXRot();
        mc.player.setYRot(mc.player.getYRot() + Mth.clamp(yawDelta, -maxTurn, maxTurn));
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + Mth.clamp(pitchDelta, -maxTurn, maxTurn), -90.0f, 90.0f));
    }

    private void captureMovementKeys() {
        if (movementCaptured || mc.options == null) return;
        wasUp = mc.options.keyUp.isDown();
        wasDown = mc.options.keyDown.isDown();
        wasLeft = mc.options.keyLeft.isDown();
        wasRight = mc.options.keyRight.isDown();
        wasSprint = mc.options.keySprint.isDown();
        wasJump = mc.options.keyJump.isDown();
        movementCaptured = true;
    }

    private void stopMovement() {
        if (!movementCaptured || mc.options == null) return;
        mc.options.keyUp.setDown(wasUp);
        mc.options.keyDown.setDown(wasDown);
        mc.options.keyLeft.setDown(wasLeft);
        mc.options.keyRight.setDown(wasRight);
        mc.options.keySprint.setDown(wasSprint);
        mc.options.keyJump.setDown(wasJump);
        movementCaptured = false;
    }

    private boolean inReach(BlockPos pos) {
        return mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= (legitMode.get() ? approachDistance.get() * approachDistance.get() : 25.0);
    }

    private boolean inside(BlockPos pos) {
        return pos.getX() >= Math.min(firstCorner.getX(), secondCorner.getX())
            && pos.getX() <= Math.max(firstCorner.getX(), secondCorner.getX())
            && pos.getY() >= Math.min(firstCorner.getY(), secondCorner.getY())
            && pos.getY() <= Math.max(firstCorner.getY(), secondCorner.getY())
            && pos.getZ() >= Math.min(firstCorner.getZ(), secondCorner.getZ())
            && pos.getZ() <= Math.max(firstCorner.getZ(), secondCorner.getZ());
    }

    private boolean hasSelection() {
        return firstCorner != null && secondCorner != null;
    }

    private String dimensions() {
        int x = Math.abs(firstCorner.getX() - secondCorner.getX()) + 1;
        int y = Math.abs(firstCorner.getY() - secondCorner.getY()) + 1;
        int z = Math.abs(firstCorner.getZ() - secondCorner.getZ()) + 1;
        return x + " x " + y + " x " + z;
    }

    private String format(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    private void message(String text) {
        if (chatNotifications.get()) ChatUtils.sendMsg(Component.literal("[AreaTools] " + text));
    }

    private enum Mode {
        AutoDig,
        GriefDetection,
        Building
    }
}
