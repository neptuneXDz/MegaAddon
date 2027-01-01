package com.example.addon.modules;

import com.example.addon.AddonTemplate;
import meteordevelopment.meteorclient.events.entity.player.AttackEntityEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;

/**
 * Observes manually initiated fights and reports basic combat performance.
 * It never sends attacks, changes slots, or controls player movement.
 */
public class CombatCoach extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();

    private final Setting<Double> range = sgGeneral.add(new DoubleSetting.Builder()
        .name("tracking-range")
        .description("Maximum distance at which the current opponent is tracked.")
        .defaultValue(8)
        .range(2, 16)
        .sliderMax(16)
        .build());

    private final Setting<Boolean> liveTips = sgGeneral.add(new BoolSetting.Builder()
        .name("live-tips")
        .description("Show cautious feedback based on observed health changes and attack timing.")
        .defaultValue(false)
        .build());

    private final Setting<Boolean> fightReports = sgGeneral.add(new BoolSetting.Builder()
        .name("fight-reports")
        .description("Print a summary after combat has been inactive for a short time.")
        .defaultValue(true)
        .build());

    private LivingEntity opponent;
    private float previousOpponentHealth;
    private float previousPlayerHealth;
    private float damageDealt;
    private float damageReceived;
    private int attacks;
    private int observedDamageEvents;
    private int ticksSinceActivity;
    private int ticksSinceAttack;
    private double distanceTotal;
    private int distanceSamples;
    private int attackIntervalSamples;
    private int attackIntervalMin = Integer.MAX_VALUE;
    private int attackIntervalMax;
    private double tickDistanceTotal;
    private int tickDistanceSamples;

    public CombatCoach() {
        super(AddonTemplate.COMBAT_TRAIN, "combat-coach",
            "Analyses manually initiated fights using observed health changes and attack timing; damage events are estimates, not definitive hit detection.");
    }

    @Override
    public void onActivate() {
        resetFight();
        if (mc.player != null) previousPlayerHealth = mc.player.getHealth();
    }

    @Override
    public void onDeactivate() {
        resetFight();
    }

    @EventHandler
    private void onAttack(AttackEntityEvent event) {
        if (mc.player == null || mc.level == null) return;
        if (!(event.entity instanceof LivingEntity target) || target == mc.player) return;
        if (!target.isAlive() || mc.player.distanceTo(target) > range.get()) return;

        if (opponent != target) {
            finishFight();
            startFight(target);
        }

        if (attacks > 0) {
            attackIntervalSamples++;
            attackIntervalMin = Math.min(attackIntervalMin, ticksSinceAttack);
            attackIntervalMax = Math.max(attackIntervalMax, ticksSinceAttack);
        }
        attacks++;
        ticksSinceActivity = 0;
        ticksSinceAttack = 0;
        previousOpponentHealth = target.getHealth();
        if (distanceSamples < 1000) {
            distanceTotal += mc.player.distanceTo(target);
            distanceSamples++;
        }
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;

        float playerHealth = mc.player.getHealth();
        if (previousPlayerHealth > playerHealth) {
            damageReceived += previousPlayerHealth - playerHealth;
            ticksSinceActivity = 0;
        }
        previousPlayerHealth = playerHealth;

        if (opponent == null) return;
        if (!opponent.isAlive() || opponent.isRemoved()
            || mc.player.distanceTo(opponent) > range.get()) {
            finishFight();
            resetFight();
            return;
        }

        double currentDistance = mc.player.distanceTo(opponent);
        tickDistanceTotal += currentDistance;
        tickDistanceSamples++;

        float health = opponent.getHealth();
        if (health < previousOpponentHealth) {
            float dealt = previousOpponentHealth - health;
            damageDealt += dealt;
            observedDamageEvents++;
            ticksSinceActivity = 0;
            if (liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] Opponent health decreased by "
                    + String.format(java.util.Locale.ROOT, "%.1f", dealt) + " (observed)."));
            }
        }
        previousOpponentHealth = health;

        ticksSinceActivity++;
        ticksSinceAttack++;
        if (ticksSinceActivity >= 100) {
            finishFight();
            resetFight();
        }
    }

    private void startFight(LivingEntity target) {
        opponent = target;
        previousOpponentHealth = target.getHealth();
        previousPlayerHealth = mc.player != null ? mc.player.getHealth() : 0;
        damageDealt = 0;
        damageReceived = 0;
        attacks = 0;
        observedDamageEvents = 0;
        ticksSinceActivity = 0;
        ticksSinceAttack = 0;
        distanceTotal = 0;
        distanceSamples = 0;
        attackIntervalSamples = 0;
        attackIntervalMin = Integer.MAX_VALUE;
        attackIntervalMax = 0;
        tickDistanceTotal = 0;
        tickDistanceSamples = 0;
    }

    private void finishFight() {
        if (opponent == null || attacks == 0) return;
        int unconfirmedAttacks = Math.max(0, attacks - observedDamageEvents);
        double averageDistance = distanceSamples == 0 ? 0 : distanceTotal / distanceSamples;

        if (fightReports.get()) {
            ChatUtils.sendMsg(Component.literal("[Combat Coach] Fight vs "
                + opponent.getName().getString() + " | Observed damage events: " + observedDamageEvents + " / " + attacks + " attacks"
                + " | Opponent health lost: " + String.format(java.util.Locale.ROOT, "%.1f", damageDealt)
                + " | Your health lost: " + String.format(java.util.Locale.ROOT, "%.1f", damageReceived)
                + " | Avg. range: " + String.format(java.util.Locale.ROOT, "%.1f", averageDistance)
                + " blocks."));
            if (unconfirmedAttacks > observedDamageEvents && liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] Many attacks had no matching observed health decrease. This is an estimate, not definitive hit detection."));
            } else if (damageReceived > damageDealt && liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] Your health loss exceeded the opponent's observed health loss. Some damage may have come from other sources."));
            }
            if (averageDistance > 4.0 && liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] Your average engagement range was high. Close distance before committing to melee attacks."));
            }
            if (attackIntervalSamples >= 4 && attackIntervalMax - attackIntervalMin <= 1 && liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] Your attack timing was very repetitive. Vary your approach to avoid predictable rhythms."));
            }
            if (tickDistanceSamples > 0 && tickDistanceTotal / tickDistanceSamples > 5.0 && liveTips.get()) {
                ChatUtils.sendMsg(Component.literal("[Combat Coach] You spent much of the fight outside close range. Reposition before trading hits."));
            }
        }
    }

    private void resetFight() {
        opponent = null;
        damageDealt = 0;
        damageReceived = 0;
        attacks = 0;
        observedDamageEvents = 0;
        ticksSinceActivity = 0;
        ticksSinceAttack = 0;
        distanceTotal = 0;
        distanceSamples = 0;
        attackIntervalSamples = 0;
        attackIntervalMin = Integer.MAX_VALUE;
        attackIntervalMax = 0;
        tickDistanceTotal = 0;
        tickDistanceSamples = 0;
    }
}
