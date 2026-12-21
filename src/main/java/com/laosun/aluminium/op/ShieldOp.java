package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerValidator;
import com.laosun.aluminium.trigger.NumberProviders;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.buff.ShieldBuff;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.TriggerEvent;

/**
 * {@code SHIELD}: install a shield, replacing or stacking as the effect states.
 *
 * <p>A shield normally <b>overwrites</b>, so "the shield amount can stack, up to 300% of the current Skill's" has to be
 * stated: {@code add_to_shield} turns it on and {@code cap_*} bounds the total. A non-positive {@code turns} is refused
 * - a timed shield that expires before it can be used is "no shield" written as a mechanic, and omitting {@code turns}
 * is how "no limit" is spelled.
 *
 * <p><b>The ceiling is parsed once ({@link ShieldArgs}).</b> Which of its three spellings the sentence used is a fact
 * about the sentence, not about the hit.
 */
public final class ShieldOp implements OpHandler<ShieldArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.SHIELD;
    }

    @Override
    public ShieldArgs parse(EffectSpec effect) {
        return new ShieldArgs(effect,
                effect.getTurns(),
                Boolean.TRUE.equals(effect.getAddToShield()),
                effect.getCapScale(),
                effect.getCapPercent(),
                effect.getCapPercentFrom(),
                effect.getCapAmount(),
                effect.getCapAmountFrom());
    }

    @Override
    public void validate(ShieldArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireAmountOrScale(effect, op, rule, TriggerValidator.SCALES, "Max HP");
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (args.capPercentFrom() != null) {
            if (args.capScale() == null || args.capScale().isBlank()) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"cap_percent_from\" without \"cap_scale\" (source: "
                                + rule.getSource() + ")");
            }
            if (args.capPercent() != null) {
                throw new IllegalArgumentException(
                        "Op " + op + " states both \"cap_percent\" and \"cap_percent_from\"; choose one (source: "
                                + rule.getSource() + ")");
            }
            NumberProviders.validate(args.capPercentFrom(),
                    "cap_percent_from", op, rule);
        }
        if (args.capAmountFrom() != null) {
            if (args.capAmount() != null) {
                throw new IllegalArgumentException(
                        "Op " + op + " states both \"cap_amount\" and \"cap_amount_from\"; choose one (source: "
                                + rule.getSource() + ")");
            }
            NumberProviders.validate(args.capAmountFrom(),
                    "cap_amount_from", op, rule);
        }
        if (args.turns() != null && args.turns() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs a positive \"turns\" when it states one (how many of the "
                            + "shielded unit's turns the shield lasts), but has " + args.turns()
                            + "; omit the field for a shield that is only removed by being used up "
                            + "(source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, ShieldArgs args) {
        CanHit owner = ctx.firing().owner();
        for (CanHit target : ctx.targets()) {
            double amount = TriggerInterpreter.grantAmount(args.magnitude(), target, ctx.firing());
            double installed = amount;
            if (args.addToShield() && target != null && !target.isDeath()
                    && (target.getShield() <= 0 || target.getShieldProvider() == owner)) {
                double standing = target.getShield();
                double wanted = standing + amount;
                if (args.capScale() != null || args.capPercent() != null || args.capPercentFrom() != null
                        || args.capAmount() != null || args.capAmountFrom() != null) {
                    double capShare = args.capPercent() != null ? args.capPercent()
                            : args.capPercentFrom() != null ? NumberProviders.resolve(
                                    args.capPercentFrom(), args.magnitude(), ctx.firing())
                            : 0.0;
                    double ceiling = args.capScale() == null ? 0.0
                            : TriggerMagnitudes.resolveScale(args.capScale(), capShare, ctx.firing());
                    ceiling += args.capAmount() != null ? args.capAmount()
                            : args.capAmountFrom() != null ? NumberProviders.resolve(
                                    args.capAmountFrom(), args.magnitude(), ctx.firing())
                            : 0.0;
                    if (ceiling > 0) {
                        wanted = Math.min(wanted, ceiling);
                    }
                }
                if (wanted <= standing) {
                    continue;   // already at the ceiling: no grant, and no fresh timer to reset
                }
                amount = wanted - standing;   // what this grant ANNOUNCES ...
                installed = wanted;           // ... while the shield itself becomes the sum
            }
            if (args.turns() == null) {
                ctx.battle().grantShield(owner, target, installed, ctx.firing().ruleId());
            } else if (target != null && !target.isDeath()) {
                target.getBuffManager().addBuff(TriggerInterpreter.withSource(
                        new ShieldBuff(owner, installed, args.turns()), ctx.firing()));
                // The timed path installs its shield through a buff, which has no BattlePort handle, so this is the
                // only place that can announce it. Fired AFTER the buff is on, so a rule that answers "when a shield
                // is gained" sees the shield it is reacting to.
                if (amount > 0) {
                    ctx.battle().fireForAlly(TriggerPayload.AllySubject.of(
                            TriggerEvent.SHIELD_GRANTED, owner, target, amount));
                }
            }
        }
    }
}
