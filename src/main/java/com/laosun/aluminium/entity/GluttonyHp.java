package com.laosun.aluminium.entity;

import com.laosun.aluminium.data.GluttonyRules;
import com.laosun.aluminium.enums.AttributeType;

/**
 * 贪饕侵蚀的血量状态: the extra life, the grey (dirty) suppression bar and the eventual execution.
 *
 * <p><b>What one hit does.</b> After the ordinary damage has been taken, a monster that has already
 * survived its first mortal hit loses an additional {@code dirtyConvertValue} HP:
 * {@code min(hit * ratio, hpBefore * ratio / (1 + ratio))}. {@code ratio} is the attack's conversion
 * value — normal damage uses {@code NormalDamageConvertRatio}, 欢愉伤害 uses
 * {@code ElationDamageConvertRatio}. The same value is added to the suppression progress (capped at
 * 1), divided by the current Max HP. Once progress reaches {@code KillThresh}, the lock is released
 * and the next lethal hit kills normally.
 *
 * <p><b>The first mortal hit.</b> Nothing accumulates before it. The monster survives at one HP,
 * then its ceiling is rescaled and it is healed to full. The game's task multiplies {@code BaseHP},
 * {@code HPDelta} and {@code HPConvert} by the level's max-HP ratio ({@code MaxHPRatio} for a
 * single-bar monster, {@code MaxHPRatioForMultHP} for a multi-bar one). This is the size of the new
 * 贪饕血条 relative to the bar it replaces: a ratio above 1 (levels 3 and 4 with several bars)
 * therefore raises the ceiling rather than lowering it.
 *
 * <p><b>Phase.</b> Stage invasion arms the rule only in the monster's last bar
 * ({@code activePhase == 0}). The boss's own Unique rule names phase 2 exactly. Before that phase
 * there is no lock, no extra conversion and no progress; after it the rule is inert. A disabled rule
 * (progress reached) falls back to ordinary damage, including the existing HP-bar hand-off.
 *
 * <p>This is a model of the observable HP, not a port of the task graph: the 1-point lock is applied
 * directly, a blocked mortal hit is followed by the game's full heal, and visuals/UI/inserted boss
 * actions, the delayed heal window and interruption of a multi-hit cast are not reproduced. The
 * source task also rescales {@code HPDelta} and {@code HPConvert}; this engine has neither, so only
 * the HEALTH attribute's base is rescaled.
 */
public final class GluttonyHp {

    private final Enemy owner;
    private final GluttonyRules.Params params;
    private final int activePhase;
    private double dirtyRatio;
    private boolean firstTriggered;
    private boolean disabled;

    /**
     * @param owner       the monster carrying the rule
     * @param params      its five invasion parameters
     * @param activePhase 0 = the monster's last HP bar, otherwise an exact 1-based monster phase
     */
    public GluttonyHp(Enemy owner, GluttonyRules.Params params, int activePhase) {
        if (owner == null || params == null) {
            throw new IllegalArgumentException("gluttony needs an owner and parameters");
        }
        if (activePhase < 0 || activePhase > owner.getHpBarCount()) {
            throw new IllegalArgumentException("no monster phase " + activePhase + " on " + owner.getHpBarCount() + " HP bars");
        }
        this.owner = owner;
        this.params = params;
        this.activePhase = activePhase;
    }

    /** @return the five parameters this rule runs with */
    public GluttonyRules.Params getParams() {
        return params;
    }

    /**
     * @return 0 when armed at the last HP bar, otherwise the exact 1-based phase
     */
    public int getActivePhase() {
        return activePhase;
    }

    /** @return whether the monster is currently in the phase where this rule applies */
    public boolean isEligible() {
        int phase = owner.getHpBarIndex() + 1;
        return activePhase == 0 ? phase == owner.getHpBarCount() : phase == activePhase;
    }

    /**
     * Whether damage still meets the 贪饕 lock (as opposed to being in another phase or already
     * released at the kill threshold).
     *
     * @return true when the next lethal hit must be stopped
     */
    public boolean isActive() {
        return !disabled && !owner.isDeath() && isEligible();
    }

    /** @return suppression progress in [0, 1]; it survives the full heals and never resets */
    public double getDirtyRatio() {
        return dirtyRatio;
    }

    /** @return whether the first mortal hit has already been survived */
    public boolean isFirstTriggered() {
        return firstTriggered;
    }

    /** @return whether progress reached {@code KillThresh}, releasing the lock for good */
    public boolean isDisabled() {
        return disabled;
    }

    /**
     * Applies the rule's consequences after the ordinary part of a damaging hit has already been
     * taken with {@code mayDie = false}. The service calls this only while {@link #isActive()}.
     *
     * @param hpBefore HP immediately before the ordinary damage
     * @param elation  whether this hit is 欢愉伤害 (it uses the Elation conversion ratio)
     */
    public void afterOrdinaryDamage(double hpBefore, boolean elation) {
        if (!isActive() || owner.isDeath()) {
            return;
        }
        double afterOrdinary = owner.getCurrentHp();
        double damage = hpBefore - afterOrdinary;
        if (!(damage > 0)) {
            return;
        }
        if (!firstTriggered) {
            if (afterOrdinary > 0) {
                return;
            }
            firstTriggered = true;
            rescaleCeiling();
            owner.setCurrentHpForEffect(owner.getMaxHp());
            return;
        }
        if (afterOrdinary <= 0) {
            // A mortal hit while the bar has already been triggered: OnBeforeMortallyWonded re-locks
            // the 1-point threshold; OnLockHPThresholdReached then heals to full again. The hit does
            // not add progress (it never lowers HP below the lock).
            owner.setCurrentHpForEffect(owner.getMaxHp());
            return;
        }

        double ratio = elation ? params.elationConvertRatio() : params.normalConvertRatio();
        double maxHp = Math.max(1, owner.getMaxHp());
        double converted = Math.min(damage * ratio, hpBefore * ratio / (1 + ratio));
        if (!(converted > 0)) {
            return;
        }
        dirtyRatio = Math.min(1, dirtyRatio + converted / maxHp);
        if (dirtyRatio + 1e-12 >= params.killThreshold()) {
            disabled = true;
        }

        double afterConverted = afterOrdinary - converted;
        if (afterConverted > 0) {
            owner.setCurrentHpForEffect(afterConverted);
        } else if (disabled) {
            // The converted loss itself emptied the bar after the threshold was reached.
            owner.setCurrentHpForEffect(0);
        } else {
            // Another mortal boundary: the lock restores the monster to full; progress is kept.
            owner.setCurrentHpForEffect(owner.getMaxHp());
        }
    }

    private void rescaleCeiling() {
        double ratio = owner.getHpBarCount() > 1
                ? params.multiBarMaxHpRatio()
                : params.maxHpRatio();
        if (ratio == 1.0) {
            return;
        }
        var health = owner.getAttribute(AttributeType.HEALTH);
        health.base(health.baseValue() * ratio);
    }
}
