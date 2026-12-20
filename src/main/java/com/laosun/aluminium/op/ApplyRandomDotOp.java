package com.laosun.aluminium.op;

import com.laosun.aluminium.buff.BuffManager;
import com.laosun.aluminium.buff.DotBuff;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.model.DotOption;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerValidator;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code APPLY_RANDOM_DOT}: applies ONE DoT option per target, uniformly among the options whose state the
 * target does not already hold (if every state is present, among all options).
 *
 * <p>Reader: 1410 Hysilens's Talent chooses one of Wind Shear / Bleed / Burn / Shock on every ally attack and
 * prefers a different state. Each option brings its own magnitude spelling - the three ATK-based DoTs use the
 * same skill row while Bleed is a share of the target's Max HP with an ATK-derived ceiling.
 */
public final class ApplyRandomDotOp implements OpHandler<RandomDotArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.APPLY_RANDOM_DOT;
    }

    @Override
    public RandomDotArgs parse(EffectSpec effect) {
        return new RandomDotArgs(effect.getDotOptions() == null ? List.of() : new ArrayList<>(effect.getDotOptions()));
    }

    @Override
    public void validate(RandomDotArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requirePositiveTurns(effect, op().name(), rule);
        TriggerValidator.requireBaseChance(effect, op().name(), rule);
        if (args.options().isEmpty()) {
            throw new IllegalArgumentException("Op " + op().name() + " needs \"dot_options\" (source: "
                    + rule.getSource() + ")");
        }
        ApplyDotOp dot = new ApplyDotOp();
        for (DotOption option : args.options()) {
            if (option.getElement() == null || DamageElement.fromString(option.getElement()) == null) {
                throw new IllegalArgumentException("Op " + op().name() + " has an option with unknown element '"
                        + option.getElement() + "' (source: " + rule.getSource() + ")");
            }
            double fallbackCap = option.getCapPercent() == null ? 1.0 : option.getCapPercent().doubleValue();
            EffectSpec probe = effect.withDotOption(option, fallbackCap);
            dot.validate(new ApplyDotArgs(option.getElement(), probe, effect.getTurns(), option.getBuff(),
                    effect.getMaxStacks()), probe, rule);
        }
    }

    @Override
    public void apply(OpContext ctx, RandomDotArgs args) {
        String op = op().name();
        for (CanHit target : ctx.targets()) {
            if (target == null || target.isDeath()) {
                continue;
            }
            List<DotOption> pool = new ArrayList<>();
            for (DotOption option : args.options()) {
                if (option.getBuff() == null || !target.getBuffManager().hasState(option.getBuff())) {
                    pool.add(option);
                }
            }
            if (pool.isEmpty()) {
                pool.addAll(args.options());
            }
            DotOption chosen = pool.get(ctx.rng().nextInt(pool.size()));
            double cap = chosen.getCapPercent() == null ? 0.0 : chosen.getCapPercent();
            if (chosen.getCapPercentFromSkillParam() != null) {
                EffectSpec share = ctx.effect().withShareFromSkillParam(chosen.getCapScale(),
                        chosen.getCapPercentFromSkillParam());
                cap = TriggerMagnitudes.shareOf(share, ctx.firing());
            }
            EffectSpec probe = ctx.effect().withDotOption(chosen, cap);
            DamageElement element = DamageElement.fromString(chosen.getElement());
            // The magnitude may read THIS victim (Bleed is target_max_hp * share, capped by the owner's ATK).
            // Evaluating with the original event's target makes a multi-target APPLY_RANDOM_DOT (all_enemies) fail,
            // or worse, price every victim from one unrelated unit; withSubject(candidate) is the per-target view.
            com.laosun.aluminium.trigger.TriggerTable.TriggerContext perTarget = ctx.firing().withSubject(target);
            double damage = TriggerMagnitudes.dotMagnitude(probe, perTarget);
            Double statedChance = TriggerMagnitudes.baseChanceOf(probe, perTarget);
            double baseChance = statedChance == null ? 1.0 : statedChance;
            DotBuff dot = new DotBuff(ctx.firing().owner(), element, damage, ctx.effect().getTurns(),
                    ctx.effect().getMaxStacks() == null ? 0 : ctx.effect().getMaxStacks(), chosen.getBuff());
            if (ctx.battle().tryApplyDebuff(ctx.firing().owner(), target, dot, baseChance, null)) {
                ctx.battle().recordCastApplied(BuffManager.dotStateName(element));
                // 1410 E1: the Talent's chosen state is additionally applied once more, same type and coexisting.
                if (ctx.effect().getExtraCopyFromEidolon() != null
                        && ctx.firing().owner() instanceof com.laosun.aluminium.entity.Character owner
                        && owner.getEidolonRank() >= ctx.effect().getExtraCopyFromEidolon()) {
                    DotBuff extra = new DotBuff(ctx.firing().owner(), element, damage, ctx.effect().getTurns(),
                            ctx.effect().getMaxStacks() == null ? 0 : ctx.effect().getMaxStacks(), chosen.getBuff());
                    if (ctx.battle().tryApplyDebuff(ctx.firing().owner(), target, extra, baseChance, null)) {
                        ctx.battle().recordCastApplied(BuffManager.dotStateName(element));
                    }
                }
            }
        }
    }
}
