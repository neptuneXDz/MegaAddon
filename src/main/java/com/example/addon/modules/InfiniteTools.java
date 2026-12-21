package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.BreakBlockEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class InfiniteTools extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Boolean> autoSlot = sgGeneral.add(new BoolSetting.Builder()
        .name("swap-to-weakest-tool")
        .description("Selects the slowest matching tool in your hotbar to preserve the better tool.")
        .defaultValue(true).build());

    private final Setting<Integer> targetSlot = sgGeneral.add(new IntSetting.Builder()
        .name("target-slot").description("Hotbar slot to use when automatic selection is disabled.")
        .defaultValue(1).min(1).sliderRange(1, 9).visible(() -> !autoSlot.get()).build());

    private final Setting<Boolean> swapBack = sgGeneral.add(new BoolSetting.Builder()
        .name("swap-back").description("Returns to the original slot after a short delay.")
        .defaultValue(true).build());

    private final Setting<Integer> delay = sgGeneral.add(new IntSetting.Builder()
        .name("swap-back-delay").description("Ticks to wait before returning to the original slot.")
        .defaultValue(1).min(1).sliderRange(1, 20).visible(swapBack::get).build());

    private final Setting<List<Block>> blacklist = sgGeneral.add(new BlockListSetting.Builder()
        .name("no-swap-on-these-blocks")
        .description("Blocks that should not trigger a tool swap.")
        .build());

    private int previousSlot = -1;
    private int swapDelay;

    public InfiniteTools() {
        super(AddonTemplate.CATEGORY, "InfiniteTools",
            "Uses a weaker matching hotbar tool when mining to conserve the durability of better tools.");
    }

    @EventHandler
    private void onBreakBlock(BreakBlockEvent event) {
        if (mc.player == null || mc.level == null) return;
        BlockState state = mc.level.getBlockState(event.blockPos);
        if (blacklist.get().contains(state.getBlock())) return;

        int selected = mc.player.getInventory().getSelectedSlot();
        int target = autoSlot.get() ? findWeakestTool(selected, state) : targetSlot.get() - 1;
        if (target == selected) return;

        if (swapBack.get()) previousSlot = selected;
        InvUtils.swap(target, false);
        if (swapBack.get()) swapDelay = delay.get();
    }

    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (swapDelay <= 0 || mc.player == null) return;
        if (--swapDelay == 0 && previousSlot != -1) {
            InvUtils.swap(previousSlot, false);
            previousSlot = -1;
        }
    }

    private int findWeakestTool(int selected, BlockState state) {
        ItemStack current = mc.player.getInventory().getItem(selected);
        TagKey<Item> toolTag = getToolTag(current);
        if (toolTag == null) return selected;

        int result = selected;
        float slowestSpeed = current.getDestroySpeed(state);
        for (int slot = 0; slot < 9; slot++) {
            ItemStack candidate = mc.player.getInventory().getItem(slot);
            if (candidate.isEmpty() || !candidate.tags().toList().contains(toolTag)) continue;
            float speed = candidate.getDestroySpeed(state);
            if (speed < slowestSpeed) {
                slowestSpeed = speed;
                result = slot;
            }
        }
        return result;
    }

    private TagKey<Item> getToolTag(ItemStack stack) {
        if (stack.tags().toList().contains(ItemTags.PICKAXES)) return ItemTags.PICKAXES;
        if (stack.tags().toList().contains(ItemTags.AXES)) return ItemTags.AXES;
        if (stack.tags().toList().contains(ItemTags.SHOVELS)) return ItemTags.SHOVELS;
        if (stack.tags().toList().contains(ItemTags.HOES)) return ItemTags.HOES;
        if (stack.tags().toList().contains(ItemTags.SWORDS)) return ItemTags.SWORDS;
        return null;
    }
}
