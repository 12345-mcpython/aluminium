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
 * {@code GAIN_RANDOM_RESOURCE}: gives points to a uniformly random one of the stated resource ids.
 *
 * <p>Qingque (1201) has three jade-tile suits. On every draw the suit is random; a skill draw rolls twice
 * (so two tiles may differ), while the Ultimate gives four tiles of ONE suit ({@code same_option: true}).
 * Only resources that exist and are not full can be picked.
 */
public final class GainRandomResourceOp implements OpHandler<RandomResourceArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.GAIN_RANDOM_RESOURCE;
    }

    @Override
    public RandomResourceArgs parse(EffectSpec effect) {
        List<String> options = effect.getResourceOptions() == null ? List.of()
                : effect.getResourceOptions().stream().map(String::trim).toList();
        int amount = effect.getAmount() == null ? 1 : Math.max(1, (int) Math.round(effect.getAmount()));
        return new RandomResourceArgs(options, amount, Boolean.TRUE.equals(effect.getSameOption()));
    }

    @Override
    public void validate(RandomResourceArgs args, EffectSpec effect, TriggerSpec rule) {
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
        if (args.resources().isEmpty()) {
            throw new IllegalArgumentException("Op GAIN_RANDOM_RESOURCE needs \"resource_options\" (source: "
                    + rule.getSource() + ")");
        }
        if (new LinkedHashSet<>(args.resources()).size() != args.resources().size()) {
            throw new IllegalArgumentException("Op GAIN_RANDOM_RESOURCE has duplicate options (source: "
                    + rule.getSource() + ")");
        }
    }

    @Override
    public void apply(OpContext ctx, RandomResourceArgs args) {
        for (CanHit target : ctx.targets()) {
            ResourceManager manager = target.getResources();
            if (manager == null) {
                continue;
            }
            if (args.sameOption()) {
                List<String> options = args.resources().stream().filter(manager::has).toList();
                if (options.isEmpty()) {
                    continue;
                }
                String chosen = options.get(ctx.rng().nextInt(options.size()));
                give(ctx, target, chosen, args.amount());
            } else {
                for (int i = 0; i < args.amount(); i++) {
                    List<String> options = args.resources().stream()
                            .filter(id -> manager.has(id) && !manager.isFull(id)).toList();
                    if (options.isEmpty()) {
                        break;
                    }
                    String chosen = options.get(ctx.rng().nextInt(options.size()));
                    give(ctx, target, chosen, 1);
                }
            }
        }
    }

    private static void give(OpContext ctx, CanHit target, String resource, int wanted) {
        ResourceManager manager = target.getResources();
        int before = manager.value(resource);
        int credited = manager.gain(resource, wanted);
        if (credited != 0) {
            TriggerInterpreter.fireResourceChanged(ctx.battle(), ctx.firing(), target, resource,
                    manager.value(resource) - before);
        }
    }
}
