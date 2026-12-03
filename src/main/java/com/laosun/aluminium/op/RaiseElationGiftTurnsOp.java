package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;

/**
 * {@code RAISE_ELATION_GIFT_TURNS}: 「绯英的【好活当赏】的持续时间增加 1 回合」 - lengthen the gift ONE unit receives.
 *
 * <p><b>Why this is not {@code EXTEND_BUFF}.</b> That op lengthens a state the unit already holds ("the shield the Skill
 * gave is extended by 1 turn"), and the gift is handed out by the ENGINE when the Aha moment closes - there is no rule
 * to fire beside its grant. The content states the bonus at battle start, before any gift exists.
 *
 * <p><b>Why it is not a generic state-duration op.</b> The gift is two layers - the state and the frozen laugh count -
 * and only the gift has a second layer whose duration is a constructor argument. A generic op would look like it worked
 * for every state while only the gift's countdown knew about it, which is the "validated, never consulted" failure the
 * closed vocabulary exists to prevent.
 *
 * <p>The bonus is remembered on the battle and read by both layers; see
 * {@link com.laosun.aluminium.engine.port.BattlePort#elationGiftTurnEnds} and the state layer it adds one to.
 */
public final class RaiseElationGiftTurnsOp implements OpHandler<RaiseElationGiftTurnsArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RAISE_ELATION_GIFT_TURNS;
    }

    @Override
    public RaiseElationGiftTurnsArgs parse(EffectSpec effect) {
        // Total by construction: the parse-is-total ratchet requires this to answer for a bare EffectSpec, and
        // `validate` is what refuses a missing count.
        return new RaiseElationGiftTurnsArgs(effect.getTurns() == null ? 0 : effect.getTurns());
    }

    @Override
    public void validate(RaiseElationGiftTurnsArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (args.turns() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs a positive \"turns\": how many turns the gift lasts longer, e.g. \"turns\": 1 "
                            + "(source: " + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, RaiseElationGiftTurnsArgs args) {
        for (CanHit target : ctx.targets()) {
            if (!target.isDeath()) {
                ctx.battle().raiseElationGiftTurns(target, args.turns());
            }
        }
    }
}
