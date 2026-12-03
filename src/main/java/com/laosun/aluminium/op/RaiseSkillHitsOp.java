package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.Magnitude;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;

/**
 * {@code RAISE_SKILL_HITS}: add damage segments to a data slot, for the rest of the battle.
 *
 * <p>The DATA SLOT, not a {@code SkillType} letter: the executor knows the slot number. A negative amount takes the
 * segments back, which is how a rule states a duration.
 *
 * <p><b>An optional enemy-count window.</b> 「当场上敌方目标数量等于 3 或以上 / 2 / 1 时，终结技的弹射次数增加 1 / 2 / 4 次」
 * (1505's 行迹 瞰众乐) is one sentence with three tiers that hold on different battlefields. The window is stored with the
 * amendment and evaluated at CAST time (the executor asks "how many enemies are alive NOW"), not when the rule fires - the
 * same reading {@code RAISE_SKILL_MULTIPLIER} uses for its own window.
 *
 * <p>The effect's own helper was inlined here when its arguments moved into {@link RaiseSkillHitsArgs}: a helper that
 * takes the bean had to be skipped over on every firing, and what it held was two decisions (which slot, how many)
 * plus a loop over {@code ctx.targets()}.
 */
public final class RaiseSkillHitsOp implements OpHandler<RaiseSkillHitsArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RAISE_SKILL_HITS;
    }

    @Override
    public RaiseSkillHitsArgs parse(EffectSpec effect) {
        return new RaiseSkillHitsArgs(effect.getSkillId() == null ? 0 : effect.getSkillId(), effect,
                effect.getMinEnemies(), effect.getMaxEnemies());
    }

    @Override
    public void validate(RaiseSkillHitsArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (args.slot() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs \"skill_id\": the data slot whose hit count changes (source: "
                            + rule.getSource() + ")");
        }
        TriggerValidator.requireAmount(effect, op, rule);
        if (args.minEnemies() != null && args.minEnemies() < 1) {
            throw new IllegalArgumentException(
                    "Op " + op + " bounds the enemy count, so \"min_enemies\" is at least 1 (source: "
                            + rule.getSource() + ")");
        }
        if (args.maxEnemies() != null && args.maxEnemies() < 1) {
            throw new IllegalArgumentException(
                    "Op " + op + " bounds the enemy count, so \"max_enemies\" is at least 1 (source: "
                            + rule.getSource() + ")");
        }
        if (args.minEnemies() != null && args.maxEnemies() != null && args.maxEnemies() < args.minEnemies()) {
            throw new IllegalArgumentException(
                    "Op " + op + " states an empty enemy window: min_enemies " + args.minEnemies()
                            + " > max_enemies " + args.maxEnemies()
                            + " (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, RaiseSkillHitsArgs args) {
        CanHit owner = ctx.firing().owner();
        if (owner == null) {
            throw new IllegalStateException(
                    "RAISE_SKILL_HITS ran without a rule owner, so there is no combatant whose hits to raise; this is "
                            + "an engine fault");
        }
        Magnitude magnitude = args.magnitude();
        int amount = magnitude.getValue() != null
                ? (int) Math.round(TriggerMagnitudes.valueOf(magnitude, ctx.firing()))
                : magnitude.getAmount() == null ? 0 : (int) Math.round(magnitude.getAmount());
        for (CanHit target : ctx.targets()) {
            target.raiseSkillHits(args.slot(), amount, args.minEnemies(), args.maxEnemies());
        }
    }
}
