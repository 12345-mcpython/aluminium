package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerValidator;

/**
 * {@code IMPLANT_RESTRICTED_WEAKNESS}: Silver Wolf LV.999's 【禁限弱点】.
 *
 * <p>The enemy gains every elemental weakness for the rest of the battle. Its base resistance becomes zero where it
 * was positive; where it was already zero it is lowered by {@code resistance_down} instead (0.2 = -20%). Combat
 * resistance reductions still apply on top of that effective base. Unlike ADD_ELEMENTAL_WEAKNESS this carries no
 * duration and cannot be "already present" per element: a repeat implant leaves the first fallback value alone.
 */
public final class ImplantRestrictedWeaknessOp implements OpHandler<RestrictedWeaknessArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.IMPLANT_RESTRICTED_WEAKNESS;
    }

    @Override
    public RestrictedWeaknessArgs parse(EffectSpec effect) {
        return new RestrictedWeaknessArgs(effect.getResistanceDown() == null ? 0.0 : effect.getResistanceDown());
    }

    @Override
    public void validate(RestrictedWeaknessArgs args, EffectSpec effect, TriggerSpec rule) {
        if (!(args.resistanceDown() > 0) || !Double.isFinite(args.resistanceDown())) {
            throw new IllegalArgumentException("Op " + op().name() + " needs a positive finite \"resistance_down\" "
                    + "for the base-resistance-already-zero half (source: " + rule.getSource() + ")");
        }
        if (effect.getTurns() != null) {
            throw new IllegalArgumentException("Op " + op().name() + " is a battle-long implant and takes no "
                    + "\"turns\" (source: " + rule.getSource() + ")");
        }
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
    }

    @Override
    public void apply(OpContext ctx, RestrictedWeaknessArgs args) {
        for (var victim : ctx.targets()) {
            if (!(victim instanceof Enemy enemy) || enemy.hasRestrictedWeakness()) {
                continue;
            }
            enemy.implantRestrictedWeakness(args.resistanceDown());
            ctx.battle().fire(TriggerPayload.Simple.of(TriggerEvent.WEAKNESS_ADDED,
                    ctx.firing().owner(), enemy, 0, 0));
        }
    }
}
