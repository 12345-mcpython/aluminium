package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;

/**
 * {@code CREDIT_LAUGH_POINTS}: 「固定计入 N 点笑点」 - freeze an EXPLICIT laugh count onto a unit.
 *
 * <p><b>Why not {@code GAIN_RESOURCE 好活当赏}.</b> That path is right for every other Elation clause because the document
 * means "count the punchline you have": when the state is granted the engine freezes {@code value(笑点)}. 1511's technique
 * instead credits a NUMBER - 「使阿哈立即获得 1 个固定计入 20 点笑点的额外回合」 - and the game shows that number is raisable by
 * other content (a light cone: 「终结技触发的阿哈的额外回合固定计入笑点数提高至 #2[i] 个」), so it cannot be read off the pool.
 *
 * <p>It freezes a snapshot and does not touch the pool: the clause says the extra turn counts 20, not that the party gained 20.
 *
 * <p><b>Three ways to state a laugh count, deliberately.</b> {@code CAST_SKILL}'s {@code cast_counted_laughs} claims a count for
 * ONE commanded cast (1513's 「固定计入 20 笑点的欢愉技」); {@code GAIN_RESOURCE 好活当赏} freezes the POOL's value onto a holder
 * for its own turns (the moment-start gift); this op freezes a STATED number for a window of turns (1511's extra turn, which is
 * a turn and not a cast, so neither of the other two can say it). All three land in the same reader -
 * {@code Battle.elationLaughMultiplier()}, which prefers the cast's claim and otherwise merges the frozen snapshots.
 */
public final class CreditLaughPointsOp implements OpHandler<CreditLaughArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.CREDIT_LAUGH_POINTS;
    }

    @Override
    public CreditLaughArgs parse(EffectSpec effect) {
        // Total by construction: a bare EffectSpec (the parse-is-total ratchet) yields count 0 / one turn, and `validate`
        // is what refuses the count. Parsing must never throw.
        return new CreditLaughArgs(
                effect.getAmount() == null ? 0 : (int) Math.round(effect.getAmount()),
                effect.getTurns() == null ? 1 : effect.getTurns());
    }

    @Override
    public void validate(CreditLaughArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
        if (args.count() <= 0) {
            throw new IllegalArgumentException(
                    "Op CREDIT_LAUGH_POINTS needs a positive \"amount\": the count it credits, e.g. \"amount\": 20 "
                            + "(source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, CreditLaughArgs args) {
        CanHit holder = ctx.requireTarget("target");
        ctx.battle().noteElationGift(holder, args.count(), Math.max(1, args.turns()));
        // The third entry point of the same gift: a STATED count is still "this unit received 【好活当赏】", so it
        // announces the same event the other two do.
        ctx.battle().fireElationGiftGained(holder, args.count());
    }
}
