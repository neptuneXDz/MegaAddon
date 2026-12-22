package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.IdMap;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;

public class EnchantPredictor extends Module {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MegaAddon-EnchantPredictor");
        thread.setDaemon(true);
        return thread;
    });
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private volatile List<Prediction> predictions = List.of();
    private volatile String state = "Open an enchanting table and insert an item.";
    private volatile String cacheKey = "";

    public EnchantPredictor() {
        super(AddonTemplate.CATEGORY, "enchant-predictor", "Calculates possible enchantments for the current enchanting-table offers.");
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null || !(mc.player.containerMenu instanceof EnchantmentMenu menu)) {
            predictions = List.of();
            cacheKey = "";
            state = "Open an enchanting table.";
            return;
        }
        ItemStack stack = menu.getSlot(0).getItem();
        if (stack.isEmpty() || menu.costs[0] <= 0) {
            predictions = List.of();
            state = "Insert an item to inspect offers.";
            return;
        }

        String key = menu.getEnchantmentSeed() + "|" + stack.getItem() + "|" + stack.getCount() + "|"
            + menu.costs[0] + "," + menu.costs[1] + "," + menu.costs[2] + "|"
            + menu.enchantClue[0] + "," + menu.enchantClue[1] + "," + menu.enchantClue[2] + "|"
            + menu.levelClue[0] + "," + menu.levelClue[1] + "," + menu.levelClue[2];
        if (key.equals(cacheKey) || !RUNNING.compareAndSet(false, true)) return;

        RegistryAccess access = mc.level.registryAccess();
        ItemStack snapshot = stack.copy();
        int seed = menu.getEnchantmentSeed();
        int[] costs = menu.costs.clone();
        int[] clues = menu.enchantClue.clone();
        int[] levels = menu.levelClue.clone();
        state = "Calculating offers...";
        WORKER.execute(() -> {
            try {
                Result result = solve(access, snapshot, seed, costs, clues, levels);
                predictions = result.predictions;
                state = result.ambiguous ? "Offers ready (multiple seed matches)." : "Offers ready.";
                cacheKey = key;
            } catch (Throwable throwable) {
                predictions = List.of();
                state = "Prediction failed: " + throwable.getClass().getSimpleName();
            } finally {
                RUNNING.set(false);
            }
        });
    }

    @Override
    public String getInfoString() {
        if (predictions.isEmpty()) return state;
        StringBuilder out = new StringBuilder();
        for (Prediction prediction : predictions) {
            if (out.length() > 0) out.append(" | ");
            out.append(prediction.slot + 1).append(": ");
            for (int i = 0; i < prediction.enchantments.size(); i++) {
                if (i > 0) out.append(", ");
                EnchantmentInstance enchantment = prediction.enchantments.get(i);
                out.append(enchantment.enchantment().value().description().getString()).append(" ").append(enchantment.level());
            }
        }
        return out.toString();
    }

    private static Result solve(RegistryAccess access, ItemStack stack, int rawSeed, int[] costs, int[] clueIds, int[] clueLevels) {
        Registry<Enchantment> registry = access.lookupOrThrow(Registries.ENCHANTMENT);
        IdMap<Holder<Enchantment>> idMap = registry.asHolderIdMap();
        Optional<HolderSet.Named<Enchantment>> pool = registry.get(EnchantmentTags.IN_ENCHANTING_TABLE);
        if (pool.isEmpty()) throw new IllegalStateException("Enchanting-table pool unavailable");

        RandomSource random = RandomSource.create();
        int low = rawSeed & 65535;
        Integer found = null;
        int matches = 0;
        for (int upper = 0; upper < 65536; upper++) {
            int candidate = upper << 16 | low;
            if (cluesMatch(candidate, random, stack, costs, clueIds, clueLevels, idMap, pool.get())) {
                matches++;
                if (found == null) found = candidate;
                if (matches > 1) break;
            }
        }
        if (found == null) throw new IllegalStateException("No matching seed found");

        List<Prediction> result = new ArrayList<>(3);
        for (int slot = 0; slot < 3; slot++) {
            if (costs[slot] <= 0) continue;
            List<EnchantmentInstance> list = listFor(random, found, slot, costs[slot], stack, pool.get());
            if (!list.isEmpty()) result.add(new Prediction(slot, costs[slot], list));
        }
        return new Result(result, matches > 1);
    }

    private static boolean cluesMatch(int seed, RandomSource random, ItemStack stack, int[] costs, int[] clueIds,
                                      int[] clueLevels, IdMap<Holder<Enchantment>> idMap, HolderSet<Enchantment> pool) {
        for (int slot = 0; slot < 3; slot++) {
            if (costs[slot] > 0 && clueIds[slot] >= 0) {
                List<EnchantmentInstance> list = listFor(random, seed, slot, costs[slot], stack, pool);
                if (list.isEmpty()) return false;
                EnchantmentInstance clue = list.get(random.nextInt(list.size()));
                if (idMap.getId(clue.enchantment()) != clueIds[slot] || clue.level() != clueLevels[slot]) return false;
            }
        }
        return true;
    }

    private static List<EnchantmentInstance> listFor(RandomSource random, int seed, int slot, int cost,
                                                      ItemStack stack, HolderSet<Enchantment> pool) {
        random.setSeed(seed + slot);
        List<EnchantmentInstance> list = new ArrayList<>(EnchantmentHelper.selectEnchantment(random, stack, cost, pool.stream()));
        if (stack.is(Items.BOOK) && list.size() > 1) list.remove(random.nextInt(list.size()));
        return list;
    }

    private record Prediction(int slot, int cost, List<EnchantmentInstance> enchantments) {}
    private record Result(List<Prediction> predictions, boolean ambiguous) {}
}
