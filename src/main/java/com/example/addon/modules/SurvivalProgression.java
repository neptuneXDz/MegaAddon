package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import meteordevelopment.meteorclient.utils.player.FindItemResult;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

public class SurvivalProgression extends Module {
    private static final int MIN_LOGS_BEFORE_CRAFTING = 7;
    private final Setting<Integer> woodTarget = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("wood-target").description("Stop gathering logs after reaching this amount.")
        .defaultValue(16).range(4, 64).sliderRange(4, 32).build());
    private final Setting<Integer> scanRadius = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("scan-radius").description("Horizontal radius used to find nearby logs.")
        .defaultValue(8).range(3, 16).sliderRange(3, 12).build());
    private final Setting<Integer> verticalRange = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("vertical-range").description("Vertical radius used when searching for logs.")
        .defaultValue(4).range(1, 8).sliderRange(1, 6).build());
    private final Setting<Double> approachDistance = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("approach-distance").description("How close to approach a log before mining.")
        .defaultValue(4.0).range(2.5, 5.0).sliderRange(2.5, 5.0).build());
    private final Setting<Double> turnSpeed = settings.getDefaultGroup().add(new DoubleSetting.Builder()
        .name("turn-speed").description("Maximum camera rotation per tick.")
        .defaultValue(8.0).range(1.0, 30.0).sliderRange(1.0, 20.0).build());
    private final Setting<Boolean> pauseWhenHurt = settings.getDefaultGroup().add(new BoolSetting.Builder()
        .name("pause-when-hurt").description("Pause gathering briefly after taking damage.")
        .defaultValue(true).build());

    private BlockPos target;
    private BlockPos pendingDropPos;
    private ItemEntity pendingLogDrop;
    private int pendingDropTicks;
    private boolean woodReady;
    private boolean woodenToolsComplete;
    private boolean stoneToolsComplete;
    private boolean pendingCobblestoneDrop;
    private net.minecraft.world.item.Item pendingOreDropItem;
    private BlockPos oreTarget;
    private Direction explorationDirection;
    private float lastHealth;
    private int hurtPause;
    private net.minecraft.client.multiplayer.ClientLevel progressLevel;
    private java.util.UUID progressPlayer;

    public SurvivalProgression() {
        super(AddonTemplate.CATEGORY, "survival", "Gathers wood, crafts wooden and stone tools plus a furnace, then searches for and mines nearby coal and iron ore veins.");
    }

    @Override
    public void onActivate() {
        // Preserve progress when the user toggles the module off and on.
        // Reset only when entering a different world or changing player.
        if (mc.player != null && mc.level != null) {
            java.util.UUID currentPlayer = mc.player.getUUID();
            if (progressLevel != mc.level || !currentPlayer.equals(progressPlayer)) {
                resetProgress();
                progressLevel = mc.level;
                progressPlayer = currentPlayer;
            }
            lastHealth = mc.player.getHealth();
        }
        hurtPause = 0;
    }

    @Override
    public void onDeactivate() {
        // Keep stage flags and pending-drop tracking intact so activation resumes.
        stopMovement();
    }

    private void resetProgress() {
        target = null;
        pendingDropPos = null;
        pendingLogDrop = null;
        pendingDropTicks = 0;
        woodReady = false;
        woodenToolsComplete = false;
        stoneToolsComplete = false;
        pendingCobblestoneDrop = false;
        pendingOreDropItem = null;
        oreTarget = null;
        explorationDirection = null;
        hurtPause = 0;
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || mc.gameMode == null || mc.options == null) return;

        if (pauseWhenHurt.get()) {
            float health = mc.player.getHealth();
            if (health < lastHealth) hurtPause = 40;
            lastHealth = health;
        }
        if (hurtPause > 0) {
            hurtPause--;
            stopMovement();
            return;
        }

        // Collect each log drop before moving on to another tree or crafting.
        if (pendingDropPos != null) {
            if (pendingLogDrop == null || pendingLogDrop.isRemoved() || !pendingLogDrop.isAlive()) {
                pendingLogDrop = findPendingDrop(pendingDropPos);
            }

            if (pendingLogDrop != null && pendingLogDrop.isAlive()) {
                double dropDistance = mc.player.distanceToSqr(pendingLogDrop.position());
                if (dropDistance > 2.25) {
                    BlockPos obstruction = findPathObstruction(pendingLogDrop.position(), null);
                    if (obstruction != null && BlockUtils.canBreak(obstruction, mc.level.getBlockState(obstruction))) {
                        double obstructionDistance = mc.player.distanceToSqr(
                            obstruction.getX() + 0.5, obstruction.getY() + 0.5, obstruction.getZ() + 0.5);
                        if (obstructionDistance > 16.0) {
                            BlockPos approach = findAdjacentStandPosition(obstruction);
                            if (approach != null) walkTo(approach);
                            else stopMovement();
                        } else {
                            stopMovement();
                            aimAt(obstruction);
                            BlockUtils.breakBlock(obstruction, true);
                        }
                    } else {
                        walkTo(BlockPos.containing(pendingLogDrop.position()));
                    }
                } else {
                    stopMovement();
                }
                return;
            }

            stopMovement();
            if (--pendingDropTicks <= 0) {
                pendingDropPos = null;
                pendingLogDrop = null;
            }
            return;
        }

        // Require seven collected logs before opening or using any crafting table.
        if (!woodReady && countLogs() >= MIN_LOGS_BEFORE_CRAFTING) woodReady = true;
        if (!woodReady && mc.player.containerMenu instanceof CraftingMenu) mc.player.closeContainer();

        if (woodReady && !stoneToolsComplete) {
            // Use a nearby crafting table for the wooden tool set.
            if (mc.player.containerMenu instanceof CraftingMenu) {
                stopMovement();
                target = null;
                if (!woodenToolsComplete) progressWoodenTools();
                else if (countCobblestone() >= 14) progressStoneTools();
                else mc.player.closeContainer();
                return;
            }

            // Keep the crafting table closed while collecting cobblestone.
            // Reopen it only once the fourteen-block reserve is ready.
            if (!woodenToolsComplete || countCobblestone() >= 14) {
                BlockPos placedTable = findPlacedCraftingTable();
                if (placedTable != null) {
                    stopMovement();
                    target = null;
                    openCraftingTable(placedTable);
                    return;
                }

                // Place the crafted table before attempting recipes that need a 3x3 grid.
                if (hasCraftingTable()) {
                    stopMovement();
                    target = null;
                    placeCraftingTable();
                    return;
                }
            }
        }

        if (woodReady && woodenToolsComplete && !stoneToolsComplete) {
            mineStoneForCobblestone();
            return;
        }

        // Once the stone pickaxe and furnace are secured, continuously seek and
        // mine the nearest coal or iron ore. Clearing one block exposes adjacent
        // vein blocks, which become the next nearest target.
        if (stoneToolsComplete) {
            mineNearestOre();
            return;
        }

        // Do not craft anything until at least seven logs have been collected.
        // This reserves enough wood for the crafting table and the complete wooden tool set.
        if (countLogs() >= MIN_LOGS_BEFORE_CRAFTING) {
            stopMovement();
            craftPlanksFromLog();
            return;
        }
        if (countPlanks() >= 4) {
            stopMovement();
            craftCraftingTable();
            return;
        }

        if (target == null || !isLog(target) || !BlockUtils.canBreak(target, mc.level.getBlockState(target))) {
            target = findNearestLog();
        }
        if (target == null) {
            stopMovement();
            return;
        }

        // Clear leaf blocks that obstruct the direct route or view to the selected log.
        BlockPos leafObstruction = findLeafObstruction(target);
        if (leafObstruction != null) {
            double leafDistanceSq = mc.player.distanceToSqr(
                leafObstruction.getX() + 0.5, leafObstruction.getY() + 0.5, leafObstruction.getZ() + 0.5);
            if (leafDistanceSq > 16.0) {
                BlockPos approach = findAdjacentStandPosition(leafObstruction);
                if (approach != null) walkTo(approach);
                else stopMovement();
            } else {
                stopMovement();
                aimAt(leafObstruction);
                BlockUtils.breakBlock(leafObstruction, true);
            }
            return;
        }

        // Break solid blocks obstructing the route to the selected log as well.
        BlockPos routeObstruction = findPathObstruction(Vec3.atCenterOf(target), target);
        if (routeObstruction != null && BlockUtils.canBreak(routeObstruction, mc.level.getBlockState(routeObstruction))) {
            double obstructionDistance = mc.player.distanceToSqr(
                routeObstruction.getX() + 0.5, routeObstruction.getY() + 0.5, routeObstruction.getZ() + 0.5);
            if (obstructionDistance > 16.0) {
                BlockPos approach = findAdjacentStandPosition(routeObstruction);
                if (approach != null) walkTo(approach);
                else stopMovement();
            } else {
                stopMovement();
                aimAt(routeObstruction);
                BlockUtils.breakBlock(routeObstruction, true);
            }
            return;
        }

        double distanceSq = mc.player.distanceToSqr(
            target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
        if (distanceSq > approachDistance.get() * approachDistance.get()) {
            walkTo(target);
        } else {
            stopMovement();
            aimAt(target);
            BlockPos minedPos = target.immutable();
            BlockUtils.breakBlock(target, true);
            if (mc.level.getBlockState(target).isAir()) {
                target = null;
                pendingDropPos = minedPos;
                pendingCobblestoneDrop = false;
                pendingLogDrop = findPendingDrop(minedPos);
                pendingDropTicks = 40;
            }
        }
    }

    private int countPlanks() {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(ItemTags.PLANKS)) count += stack.getCount();
        }
        return count;
    }

    private boolean hasCraftingTable() {
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            if (mc.player.getInventory().getItem(i).is(Items.CRAFTING_TABLE)) return true;
        }
        return false;
    }

    private int findInventoryMenuSlot(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
        var menu = mc.player.inventoryMenu;
        for (int slot = 9; slot <= 44; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && stack.is(tag)) return slot;
        }
        return -1;
    }

    private boolean craftingGridIsEmpty() {
        var menu = mc.player.inventoryMenu;
        if (!menu.getCarried().isEmpty()) return false;
        for (int slot = 1; slot <= 4; slot++) {
            if (!menu.getSlot(slot).getItem().isEmpty()) return false;
        }
        return true;
    }

    private void clickInventorySlot(int slot, int button, ContainerInput type) {
        mc.gameMode.handleContainerInput(
            mc.player.inventoryMenu.containerId, slot, button, type, mc.player);
    }

    private void craftPlanksFromLog() {
        if (!craftingGridIsEmpty()) return;
        int logSlot = findInventoryMenuSlot(ItemTags.LOGS);
        if (logSlot == -1) return;

        // Right-click picks up one log; place it in the 2x2 grid and shift-click the recipe result.
        clickInventorySlot(logSlot, 1, ContainerInput.PICKUP);
        clickInventorySlot(1, 0, ContainerInput.PICKUP);
        clickInventorySlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private void craftCraftingTable() {
        if (!craftingGridIsEmpty()) return;
        int plankSlot = findInventoryMenuSlot(ItemTags.PLANKS);
        if (plankSlot == -1 || mc.player.inventoryMenu.getSlot(plankSlot).getItem().getCount() < 4) return;

        // Pick up the plank stack, place one plank in each 2x2 slot, then return the remainder.
        clickInventorySlot(plankSlot, 0, ContainerInput.PICKUP);
        for (int slot = 1; slot <= 4; slot++) clickInventorySlot(slot, 1, ContainerInput.PICKUP);
        clickInventorySlot(plankSlot, 0, ContainerInput.PICKUP);
        clickInventorySlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private void progressWoodenTools() {
        if (countLogs() > 0) {
            craftPlanksAtTable();
            return;
        }

        if (countItem(Items.STICK) < 2) {
            if (countPlanks() >= 2) craftRecipe(new int[] {2, 5}, new ItemStack[] {
                new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS)
            });
            return;
        }

        if (!hasItem(Items.WOODEN_PICKAXE)) {
            if (countPlanks() >= 3 && countItem(Items.STICK) >= 2) {
                craftRecipe(new int[] {1, 2, 3, 5, 8}, new ItemStack[] {
                    new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.OAK_PLANKS),
                    new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.STICK),
                    new ItemStack(Items.STICK)
                });
            }
            return;
        }

        woodenToolsComplete = true;
        stopMovement();
    }

    private void progressStoneTools() {
        if (countCobblestone() < 14) return;

        if (!hasItem(Items.STONE_PICKAXE)) {
            if (countCobblestone() >= 3 && countItem(Items.STICK) >= 2) {
                craftRecipe(new int[] {1, 2, 3, 5, 8}, new ItemStack[] {
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE),
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.STICK),
                    new ItemStack(Items.STICK)
                });
            }
            return;
        }

        if (!hasItem(Items.FURNACE)) {
            if (countCobblestone() >= 8) {
                craftRecipe(new int[] {1, 2, 3, 4, 6, 7, 8, 9}, new ItemStack[] {
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE),
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE),
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE),
                    new ItemStack(Items.COBBLESTONE), new ItemStack(Items.COBBLESTONE)
                });
            }
            return;
        }

        stoneToolsComplete = true;
        if (mc.player.containerMenu instanceof CraftingMenu) mc.player.closeContainer();
        stopMovement();
    }

    private int countCobblestone() {
        return countItem(Items.COBBLESTONE);
    }

    private void mineStoneForCobblestone() {
        if (countCobblestone() >= 14) {
            BlockPos table = findPlacedCraftingTable();
            if (table != null && !(mc.player.containerMenu instanceof CraftingMenu)) {
                openCraftingTable(table);
                return;
            }
            if (mc.player.containerMenu instanceof CraftingMenu) {
                progressStoneTools();
                return;
            }
            stopMovement();
            return;
        }

        // Equip the wooden pickaxe before mining natural stone. Stone (not a
        // pre-existing cobblestone block) is what drops the cobblestone needed here.
        equipWoodenPickaxe();

        // Mine the block directly beneath the player to descend one supported
        // block at a time. Stone, andesite, diorite and granite drop cobblestone.
        // Never break over a fluid pocket or unsupported drop.
        BlockPos below = mc.player.blockPosition().below();
        BlockState state = mc.level.getBlockState(below);
        if (!isShaftBlock(state) || !BlockUtils.canBreak(below, state)) {
            stopMovement();
            return;
        }
        BlockPos landing = below.below();
        BlockState landingState = mc.level.getBlockState(landing);
        if (!landingState.getFluidState().isEmpty()
            || landingState.getCollisionShape(mc.level, landing).isEmpty()) {
            stopMovement();
            return;
        }

        stopMovement();
        aimAt(below);
        boolean shouldCollectCobble = isCobblestoneSource(state);
        BlockUtils.breakBlock(below, true);
        if (shouldCollectCobble && mc.level.getBlockState(below).isAir()) {
            pendingDropPos = below.immutable();
            pendingCobblestoneDrop = true;
            pendingLogDrop = findPendingDrop(below);
            pendingDropTicks = 40;
        }
    }

    private void mineNearestOre() {
        equipStonePickaxe();

        if (oreTarget == null || !isOreBlock(oreTarget)
            || !BlockUtils.canBreak(oreTarget, mc.level.getBlockState(oreTarget))) {
            oreTarget = findNearestOre();
        }
        if (oreTarget == null) {
            exploreForOre();
            return;
        }

        BlockPos obstruction = findPathObstruction(Vec3.atCenterOf(oreTarget), oreTarget);
        if (obstruction != null && BlockUtils.canBreak(obstruction, mc.level.getBlockState(obstruction))) {
            double distance = mc.player.distanceToSqr(
                obstruction.getX() + 0.5, obstruction.getY() + 0.5, obstruction.getZ() + 0.5);
            if (distance > 16.0) {
                BlockPos approach = findAdjacentStandPosition(obstruction);
                if (approach != null) walkTo(approach);
                else stopMovement();
            } else {
                stopMovement();
                aimAt(obstruction);
                BlockUtils.breakBlock(obstruction, true);
            }
            return;
        }

        double distanceSq = mc.player.distanceToSqr(
            oreTarget.getX() + 0.5, oreTarget.getY() + 0.5, oreTarget.getZ() + 0.5);
        if (distanceSq > approachDistance.get() * approachDistance.get()) {
            walkTo(oreTarget);
            return;
        }

        stopMovement();
        aimAt(oreTarget);
        BlockPos minedPos = oreTarget.immutable();
        net.minecraft.world.item.Item expectedDrop = isCoalOre(oreTarget) ? Items.COAL : Items.RAW_IRON;
        BlockUtils.breakBlock(oreTarget, true);
        if (mc.level.getBlockState(minedPos).isAir()) {
            oreTarget = null;
            pendingDropPos = minedPos;
            pendingCobblestoneDrop = false;
            pendingOreDropItem = expectedDrop;
            pendingLogDrop = findPendingDrop(minedPos);
            pendingDropTicks = 40;
        }
    }

    private void exploreForOre() {
        // Keep a stable cardinal heading so the miner advances through new,
        // loaded blocks instead of repeatedly turning or mining in place.
        if (explorationDirection == null) {
            int heading = Mth.floor(mc.player.getYRot() / 90.0f + 0.5f) & 3;
            explorationDirection = switch (heading) {
                case 0 -> Direction.SOUTH;
                case 1 -> Direction.WEST;
                case 2 -> Direction.NORTH;
                default -> Direction.EAST;
            };
        }

        BlockPos feet = mc.player.blockPosition();
        BlockPos next = feet.relative(explorationDirection);
        BlockPos floor = next.below();
        BlockState floorState = mc.level.getBlockState(floor);

        // Never tunnel forward over a hole, fluid, or unsupported space.
        if (!floorState.getFluidState().isEmpty()
            || floorState.getCollisionShape(mc.level, floor).isEmpty()) {
            stopMovement();
            return;
        }

        // Make a two-block-high horizontal tunnel. Break the lower block first,
        // then the upper block on the next tick; keep the floor and ceiling intact.
        BlockPos lower = next;
        BlockPos upper = next.above();
        BlockPos obstruction = null;
        if (!mc.level.getBlockState(lower).getCollisionShape(mc.level, lower).isEmpty()) {
            obstruction = lower;
        } else if (!mc.level.getBlockState(upper).getCollisionShape(mc.level, upper).isEmpty()) {
            obstruction = upper;
        }

        if (obstruction != null) {
            BlockState state = mc.level.getBlockState(obstruction);
            if (!BlockUtils.canBreak(obstruction, state)) {
                stopMovement();
                return;
            }
            stopMovement();
            aimAt(obstruction);
            BlockUtils.breakBlock(obstruction, true);
            return;
        }

        // Ore is rescanned every tick by mineNearestOre(); once newly exposed or
        // newly loaded, it takes priority over continuing the exploratory tunnel.
        walkTo(next);
    }

    private void equipStonePickaxe() {
        FindItemResult hotbarPickaxe = InvUtils.findInHotbar(Items.STONE_PICKAXE);
        if (hotbarPickaxe.found()) {
            if (mc.player.getInventory().getSelectedSlot() != hotbarPickaxe.slot()) {
                InvUtils.swap(hotbarPickaxe.slot(), false);
            }
            return;
        }
        FindItemResult inventoryPickaxe = InvUtils.find(Items.STONE_PICKAXE);
        if (!inventoryPickaxe.found()) return;
        int hotbarSlot = mc.player.getInventory().getSelectedSlot();
        InvUtils.move().from(inventoryPickaxe.slot()).toHotbar(hotbarSlot);
        FindItemResult movedPickaxe = InvUtils.findInHotbar(Items.STONE_PICKAXE);
        if (movedPickaxe.found()) InvUtils.swap(movedPickaxe.slot(), false);
    }

    private BlockPos findNearestOre() {
        BlockPos origin = mc.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int radius = 24;
        int yRange = 12;
        for (int x = -radius; x <= radius; x++) {
            for (int y = -yRange; y <= yRange; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (!isOreBlock(pos)) continue;
                    BlockState state = mc.level.getBlockState(pos);
                    if (!BlockUtils.canBreak(pos, state)) continue;
                    double distance = mc.player.distanceToSqr(
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = pos.immutable();
                    }
                }
            }
        }
        return best;
    }

    private boolean isOreBlock(BlockPos pos) {
        if (mc.level == null) return false;
        BlockState state = mc.level.getBlockState(pos);
        return state.is(net.minecraft.world.level.block.Blocks.COAL_ORE)
            || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_COAL_ORE)
            || state.is(net.minecraft.world.level.block.Blocks.IRON_ORE)
            || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE);
    }

    private boolean isCoalOre(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return state.is(net.minecraft.world.level.block.Blocks.COAL_ORE)
            || state.is(net.minecraft.world.level.block.Blocks.DEEPSLATE_COAL_ORE);
    }

    private void equipWoodenPickaxe() {
        FindItemResult hotbarPickaxe = InvUtils.findInHotbar(Items.WOODEN_PICKAXE);
        if (hotbarPickaxe.found()) {
            if (mc.player.getInventory().getSelectedSlot() != hotbarPickaxe.slot()) {
                InvUtils.swap(hotbarPickaxe.slot(), false);
            }
            return;
        }

        FindItemResult inventoryPickaxe = InvUtils.find(Items.WOODEN_PICKAXE);
        if (!inventoryPickaxe.found()) return;
        int hotbarSlot = mc.player.getInventory().getSelectedSlot();
        InvUtils.move().from(inventoryPickaxe.slot()).toHotbar(hotbarSlot);
        FindItemResult movedPickaxe = InvUtils.findInHotbar(Items.WOODEN_PICKAXE);
        if (movedPickaxe.found()) InvUtils.swap(movedPickaxe.slot(), false);
    }

    private boolean isShaftBlock(BlockState state) {
        // Stone variants are mined as obstacles to continue the shaft, but only
        // regular stone is counted as a cobblestone-producing block.
        return isCobblestoneSource(state)
            || state.is(net.minecraft.world.level.block.Blocks.ANDESITE)
            || state.is(net.minecraft.world.level.block.Blocks.DIORITE)
            || state.is(net.minecraft.world.level.block.Blocks.GRANITE)
            || state.is(net.minecraft.world.level.block.Blocks.DIRT)
            || state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
            || state.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT)
            || state.is(net.minecraft.world.level.block.Blocks.ROOTED_DIRT)
            || state.is(net.minecraft.world.level.block.Blocks.GRAVEL)
            || state.is(net.minecraft.world.level.block.Blocks.SAND)
            || state.is(net.minecraft.world.level.block.Blocks.RED_SAND);
    }

    private boolean isCobblestoneSource(BlockState state) {
        // Regular stone drops cobblestone. Andesite, diorite and granite drop
        // themselves, so mine them only to get through to more stone.
        return state.is(net.minecraft.world.level.block.Blocks.STONE);
    }

    private boolean hasItem(net.minecraft.world.item.Item item) {
        return countItem(item) > 0;
    }

    private int countItem(net.minecraft.world.item.Item item) {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(item)) count += stack.getCount();
        }
        return count;
    }

    private void craftPlanksAtTable() {
        var menu = mc.player.containerMenu;
        if (!craftingGridIsEmpty(menu, 9)) return;
        int logSlot = findMenuItemSlot(ItemTags.LOGS, 10, 45);
        if (logSlot == -1) return;
        clickMenuSlot(logSlot, 0, ContainerInput.PICKUP);
        clickMenuSlot(1, 1, ContainerInput.PICKUP);
        clickMenuSlot(logSlot, 0, ContainerInput.PICKUP);
        clickMenuSlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private void craftRecipe(int[] gridSlots, ItemStack[] ingredients) {
        var menu = mc.player.containerMenu;
        if (!craftingGridIsEmpty(menu, 9) || gridSlots.length != ingredients.length) return;

        for (int i = 0; i < gridSlots.length; i++) {
            ItemStack ingredient = ingredients[i];
            int source = ingredient.is(Items.OAK_PLANKS)
                ? findMenuItemSlot(ItemTags.PLANKS, 10, 45)
                : findMenuItemSlot(ingredient.getItem(), 10, 45);
            if (source == -1) return;
            clickMenuSlot(source, 0, ContainerInput.PICKUP);
            clickMenuSlot(gridSlots[i], 1, ContainerInput.PICKUP);
            clickMenuSlot(source, 0, ContainerInput.PICKUP);
        }
        clickMenuSlot(0, 0, ContainerInput.QUICK_MOVE);
    }

    private int findMenuItemSlot(net.minecraft.world.item.Item item, int first, int last) {
        var menu = mc.player.containerMenu;
        for (int slot = first; slot <= last; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && stack.is(item)) return slot;
        }
        return -1;
    }

    private int findMenuItemSlot(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag, int first, int last) {
        var menu = mc.player.containerMenu;
        for (int slot = first; slot <= last; slot++) {
            ItemStack stack = menu.getSlot(slot).getItem();
            if (!stack.isEmpty() && stack.is(tag)) return slot;
        }
        return -1;
    }

    private boolean craftingGridIsEmpty(net.minecraft.world.inventory.AbstractContainerMenu menu, int size) {
        if (!menu.getCarried().isEmpty()) return false;
        for (int slot = 1; slot <= size; slot++) {
            if (!menu.getSlot(slot).getItem().isEmpty()) return false;
        }
        return true;
    }

    private void clickMenuSlot(int slot, int button, ContainerInput type) {
        mc.gameMode.handleContainerInput(
            mc.player.containerMenu.containerId, slot, button, type, mc.player);
    }

    private BlockPos findPlacedCraftingTable() {
        BlockPos origin = mc.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (int x = -8; x <= 8; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -8; z <= 8; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (!mc.level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE)) continue;
                    double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = pos.immutable();
                    }
                }
            }
        }
        return best;
    }

    private void openCraftingTable(BlockPos pos) {
        if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 36) return;
        Vec3 hitPos = Vec3.atCenterOf(pos).add(0, 0.5, 0);
        BlockHitResult hit = new BlockHitResult(hitPos, Direction.UP, pos, false);
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
    }

    private void placeCraftingTable() {
        FindItemResult table = InvUtils.findInHotbar(Items.CRAFTING_TABLE);
        if (!table.found()) {
            FindItemResult inventoryTable = InvUtils.find(Items.CRAFTING_TABLE);
            if (!inventoryTable.found()) return;
            int hotbarSlot = -1;
            for (int i = 0; i < 9; i++) {
                if (mc.player.getInventory().getItem(i).isEmpty()) { hotbarSlot = i; break; }
            }
            if (hotbarSlot == -1) hotbarSlot = mc.player.getInventory().getSelectedSlot();
            InvUtils.move().from(inventoryTable.slot()).toHotbar(hotbarSlot);
            table = InvUtils.findInHotbar(Items.CRAFTING_TABLE);
            if (!table.found()) return;
        }

        int previousSlot = mc.player.getInventory().getSelectedSlot();
        InvUtils.swap(table.slot(), false);

        BlockPos origin = mc.player.blockPosition();
        boolean placed = false;
        for (int radius = 1; radius <= 2 && !placed; radius++) {
            for (int dx = -radius; dx <= radius && !placed; dx++) {
                for (int dz = -radius; dz <= radius && !placed; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    BlockPos targetPos = origin.offset(dx, 0, dz);
                    BlockPos support = targetPos.below();
                    if (!mc.level.getBlockState(targetPos).canBeReplaced()) continue;
                    if (mc.player.getBoundingBox().intersects(new AABB(targetPos))) continue;
                    if (!mc.level.getBlockState(support).isFaceSturdy(mc.level, support, Direction.UP)) continue;

                    BlockHitResult hit = new BlockHitResult(
                        Vec3.atCenterOf(support).add(0, 0.5, 0), Direction.UP, support, false);
                    InteractionResult result = mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
                    if (result.consumesAction()) placed = true;
                }
            }
        }
        InvUtils.swap(previousSlot, false);
    }

    private int countLogs() {
        int count = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack stack = mc.player.getInventory().getItem(i);
            if (!stack.isEmpty() && stack.is(ItemTags.LOGS)) count += stack.getCount();
        }
        return count;
    }

    private ItemEntity findPendingDrop(BlockPos minedPos) {
        AABB searchArea = new AABB(minedPos).inflate(5.0);
        ItemEntity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, searchArea,
            entity -> entity.isAlive() && !entity.getItem().isEmpty()
                && (pendingOreDropItem != null ? entity.getItem().is(pendingOreDropItem)
                : pendingCobblestoneDrop ? entity.getItem().is(Items.COBBLESTONE) : entity.getItem().is(ItemTags.LOGS)))) {
            double distance = item.distanceToSqr(Vec3.atCenterOf(minedPos));
            if (distance < bestDistance) {
                bestDistance = distance;
                best = item;
            }
        }
        return best;
    }

    private BlockPos findPathObstruction(Vec3 destination, BlockPos ignoredBlock) {
        Vec3 start = mc.player.getEyePosition();
        // Check the direct line to the item/log first, ignoring the destination block itself.
        BlockHitResult sightHit = mc.level.clip(new ClipContext(
            start, destination, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (sightHit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
            BlockPos hitPos = sightHit.getBlockPos();
            BlockState hitState = mc.level.getBlockState(hitPos);
            if ((ignoredBlock == null || !hitPos.equals(ignoredBlock))
                && !hitState.getCollisionShape(mc.level, hitPos).isEmpty()
                && BlockUtils.canBreak(hitPos, hitState)) return hitPos.immutable();
        }

        // Scan the walking corridor at feet, body and head height for solid blocks.
        Vec3 horizontal = new Vec3(destination.x - mc.player.getX(), 0,
            destination.z - mc.player.getZ());
        double length = horizontal.length();
        if (length < 0.75) return null;
        Vec3 direction = horizontal.scale(1.0 / length);
        BlockPos feet = mc.player.blockPosition();
        for (double step = 0.75; step < Math.min(length, 12.0); step += 0.35) {
            int x = Mth.floor(mc.player.getX() + direction.x * step);
            int z = Mth.floor(mc.player.getZ() + direction.z * step);
            BlockPos[] samples = {
                new BlockPos(x, feet.getY(), z),
                new BlockPos(x, feet.getY() + 1, z),
                new BlockPos(x, feet.getY() + 2, z)
            };
            for (BlockPos sample : samples) {
                if (ignoredBlock != null && sample.equals(ignoredBlock)) continue;
                BlockState state = mc.level.getBlockState(sample);
                if (!state.getCollisionShape(mc.level, sample).isEmpty()
                    && BlockUtils.canBreak(sample, state)) return sample.immutable();
            }
        }
        return null;
    }

    private BlockPos findAdjacentStandPosition(BlockPos obstruction) {
        BlockPos feet = mc.player.blockPosition();
        BlockPos[] candidates = {
            new BlockPos(obstruction.getX() + 1, feet.getY(), obstruction.getZ()),
            new BlockPos(obstruction.getX() - 1, feet.getY(), obstruction.getZ()),
            new BlockPos(obstruction.getX(), feet.getY(), obstruction.getZ() + 1),
            new BlockPos(obstruction.getX(), feet.getY(), obstruction.getZ() - 1)
        };
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BlockPos candidate : candidates) {
            if (!isWalkableWaypoint(candidate)) continue;
            double distance = candidate.distToCenterSqr(mc.player.position());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = candidate;
            }
        }
        return best;
    }

    private BlockPos findLeafObstruction(BlockPos logPos) {
        Vec3 start = mc.player.getEyePosition();
        Vec3 end = Vec3.atCenterOf(logPos);
        BlockHitResult hit = mc.level.clip(new ClipContext(
            start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return null;
        BlockPos hitPos = hit.getBlockPos();
        if (!mc.level.getBlockState(hitPos).is(BlockTags.LEAVES)) return null;
        if (!BlockUtils.canBreak(hitPos, mc.level.getBlockState(hitPos))) return null;
        return hitPos.immutable();
    }

    private BlockPos findNearestLog() {
        BlockPos origin = mc.player.blockPosition();
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        int radius = scanRadius.get();
        int yRange = verticalRange.get();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -yRange; y <= yRange; y++) {
                for (int z = -radius; z <= radius; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    if (!isLog(pos)) continue;
                    BlockState state = mc.level.getBlockState(pos);
                    if (!BlockUtils.canBreak(pos, state)) continue;
                    double distance = mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    if (distance < bestDistance) {
                        bestDistance = distance;
                        best = pos.immutable();
                    }
                }
            }
        }
        return best;
    }

    private boolean isLog(BlockPos pos) {
        return mc.level != null && mc.level.getBlockState(pos).is(BlockTags.LOGS);
    }

    private void walkTo(BlockPos pos) {
        BlockPos waypoint = findClearWaypoint(pos);
        double dx = waypoint.getX() + 0.5 - mc.player.getX();
        double dz = waypoint.getZ() + 0.5 - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(yaw, targetPitch(waypoint));
        mc.options.keyUp.setDown(true);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(mc.player.horizontalCollision);
    }

    // If the straight walking line is blocked, choose a nearby clear, supported
    // waypoint instead of repeatedly walking into the obstacle.
    private BlockPos findClearWaypoint(BlockPos destination) {
        BlockPos feet = mc.player.blockPosition();
        double dx = destination.getX() + 0.5 - mc.player.getX();
        double dz = destination.getZ() + 0.5 - mc.player.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 0.75) return destination;
        double nx = dx / length;
        double nz = dz / length;
        BlockPos obstruction = null;
        for (double step = 0.75; step < Math.min(length, 6.0); step += 0.5) {
            int x = Mth.floor(mc.player.getX() + nx * step);
            int z = Mth.floor(mc.player.getZ() + nz * step);
            BlockPos sample = new BlockPos(x, feet.getY(), z);
            if (isMovementSolid(sample) || isMovementSolid(sample.above())) {
                obstruction = sample;
                break;
            }
        }
        if (obstruction == null) return destination;

        BlockPos left = new BlockPos(obstruction.getX() + (int) Math.round(-nz), feet.getY(),
            obstruction.getZ() + (int) Math.round(nx));
        BlockPos right = new BlockPos(obstruction.getX() + (int) Math.round(nz), feet.getY(),
            obstruction.getZ() + (int) Math.round(-nx));
        boolean leftClear = isWalkableWaypoint(left);
        boolean rightClear = isWalkableWaypoint(right);
        if (leftClear && rightClear) {
            double leftDistance = left.distSqr(destination);
            double rightDistance = right.distSqr(destination);
            return leftDistance <= rightDistance ? left : right;
        }
        if (leftClear) return left;
        if (rightClear) return right;
        return obstruction;
    }

    private boolean isMovementSolid(BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        return !state.getCollisionShape(mc.level, pos).isEmpty();
    }

    private boolean isWalkableWaypoint(BlockPos pos) {
        if (isMovementSolid(pos) || isMovementSolid(pos.above())) return false;
        BlockPos support = pos.below();
        return !mc.level.getBlockState(support).getCollisionShape(mc.level, support).isEmpty();
    }

    private void aimAt(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
        rotateToward(yaw, targetPitch(pos));
    }

    private float targetPitch(BlockPos pos) {
        double dx = pos.getX() + 0.5 - mc.player.getX();
        double dy = pos.getY() + 0.5 - mc.player.getEyeY();
        double dz = pos.getZ() + 0.5 - mc.player.getZ();
        return (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    }

    private void rotateToward(float yaw, float pitch) {
        float maxTurn = turnSpeed.get().floatValue();
        float yawDelta = Mth.wrapDegrees(yaw - mc.player.getYRot());
        float pitchDelta = pitch - mc.player.getXRot();
        mc.player.setYRot(mc.player.getYRot() + Mth.clamp(yawDelta, -maxTurn, maxTurn));
        mc.player.setXRot(Mth.clamp(mc.player.getXRot() + Mth.clamp(pitchDelta, -maxTurn, maxTurn), -90.0f, 90.0f));
    }

    private void stopMovement() {
        if (mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyDown.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
    }
}
