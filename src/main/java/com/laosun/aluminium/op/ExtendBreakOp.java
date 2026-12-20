package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code EXTEND_BREAK}: adds turns to an enemy's current weakness-break state.
 *
 * <p>Reader: 1303 Ruan Mei's 【残梅绽】 - when the broken enemy is about to recover
 * ({@code BREAK_RECOVERING}), extend the state by 1 turn. This is the enemy's own break countdown, not a generic
 * buff's duration, so {@code EXTEND_BUFF} cannot reach it.
 */
public final class ExtendBreakOp implements OpHandler<ExtendBreakArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.EXTEND_BREAK;
    }

    @Override
    public ExtendBreakArgs parse(EffectSpec effect) {
        return new ExtendBreakArgs(effect.getTurns() == null ? 0 : effect.getTurns());
    }

    @Override
    public void validate(ExtendBreakArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
        if (args.turns() <= 0) {
            throw new IllegalArgumentException(
                    "Op EXTEND_BREAK requires a positive \"turns\" (source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, ExtendBreakArgs args) {
        for (CanHit target : ctx.targets()) {
            if (target instanceof Enemy enemy && enemy.isBroken()) {
                enemy.setBrokenRemainTurns(enemy.getBrokenRemainTurns() + args.turns());
            }
        }
    }
}
