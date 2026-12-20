package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.state.ResourceManager;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

import java.util.LinkedHashSet;
import java.util.List;

/**
 * {@code SPEND_LEAST_RESOURCE}: spends one point at a time from the least-positive option, ties in the stated order.
 *
 * <p>Reader: 1201 Qingque's basic 「使用 1 张当前花色最少的琼玉牌」 - three suit resources, pick the positive one with
 * the smallest count. A zero-count option is not a candidate (she cannot toss a tile she does not have).
 */
public final class SpendLeastResourceOp implements OpHandler<LeastResourceArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.SPEND_LEAST_RESOURCE;
    }

    @Override
    public LeastResourceArgs parse(EffectSpec effect) {
        List<String> options = effect.getResourceOptions() == null ? List.of()
                : effect.getResourceOptions().stream().map(String::trim).toList();
        int amount = effect.getAmount() == null ? 1 : Math.max(1, (int) Math.round(effect.getAmount()));
        return new LeastResourceArgs(options, amount);
    }

    @Override
    public void validate(LeastResourceArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
        if (args.resources().isEmpty()) {
            throw new IllegalArgumentException("Op SPEND_LEAST_RESOURCE needs \"resource_options\" (source: "
                    + rule.getSource() + ")");
        }
        if (new LinkedHashSet<>(args.resources()).size() != args.resources().size()) {
            throw new IllegalArgumentException("Op SPEND_LEAST_RESOURCE has duplicate options (source: "
                    + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, LeastResourceArgs args) {
        for (CanHit target : ctx.targets()) {
            ResourceManager manager = target.getResources();
            if (manager == null) {
                continue;
            }
            for (int step = 0; step < args.amount(); step++) {
                String chosen = null;
                int best = Integer.MAX_VALUE;
                for (String id : args.resources()) {
                    int v = manager.value(id);
                    if (v > 0 && v < best) {
                        best = v;
                        chosen = id;
                    }
                }
                if (chosen == null) {
                    break;
                }
                int before = manager.value(chosen);
                manager.spend(chosen, 1);
                TriggerInterpreter.fireResourceChanged(ctx.battle(), ctx.firing(), target, chosen,
                        manager.value(chosen) - before);
            }
        }
    }
}
