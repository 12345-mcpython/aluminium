package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerTargets;
import com.laosun.aluminium.trigger.TriggerValidator;
import com.laosun.aluminium.trigger.TriggerVocabulary;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.state.Resource;

import java.util.List;

/**
 * {@code DAMAGE}: settle one damage instance per victim, {@code times} over.
 *
 * <p>{@code times} repeats the <b>whole</b> settlement and the target is re-drawn inside the loop, which is what
 * "randomly a single enemy, each time" means. {@code split} makes the stated magnitude the <b>total</b>, divided among
 * the victims that can really take it - an invulnerable victim is counted (its share is simply not settled) but a
 * corpse is not, because counting it would make part of the total vanish with nothing to see.
 *
 * <p><b>Two ways to state the base</b>, and the check below is mostly about keeping them apart: a SKILL ROW
 * ({@code skill} + {@code damage_param}), or a LITERAL ratio ({@code scale} + {@code percent}, plus {@code element}
 * because no skill lends one). A literal ratio may also be a {@code parts} sum, the event's own amount, the settled
 * total, the original damage, or a share of a Max HP - each with its own requirement, and each refused beside the
 * others because two bases would mean the number twice.
 */
public final class DamageOp implements OpHandler<DamageArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.DAMAGE;
    }

    @Override
    public DamageArgs parse(EffectSpec effect) {
        return new DamageArgs(
                effect.getAttacker(),
                effect.getBlast(),
                effect.getSkill(),
                effect.getElement(),
                effect.getElationFrom(),
                Boolean.TRUE.equals(effect.getElationBoostFromOwnerIfHigher()),
                effect.getDamageType(),
                effect.getPercentPerAllyState(),
                effect.getAllyState(),
                effect.getAllyStates() == null ? null : java.util.List.copyOf(effect.getAllyStates()),
                Boolean.TRUE.equals(effect.getOrdinary()),
                effect.getStance(),
                Boolean.TRUE.equals(effect.getIgnoreWeakness()),
                effect.getCritRate(),
                effect.getCritDamage(),
                effect.getCastCategory(),
                Boolean.TRUE.equals(effect.getUnboosted()),
                Boolean.TRUE.equals(effect.getJointAttack()),
                effect.getCountedLaughs(),
                effect.getCountedLaughsAtLeast(),
                Boolean.TRUE.equals(effect.getSplit()),
                Boolean.TRUE.equals(effect.getPerTarget()),
                effect.getTimes(),
                effect.getStackCostBuff(),
                effect.getStackCostPerHit(),
                effect.getStackCostRecord());
    }

    @Override
    public void validate(DamageArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        // `times` says "settle N independent times"; `per_target` says "multiply this one settlement by the event's
        // hit count". Together they have two readings, so the pair is refused.
        if (effect.getTimes() != null && effect.getTimes() < 1) {
            throw new IllegalArgumentException(
                    "Op " + op + " states \"times\" = " + effect.getTimes() + ", which settles nothing: "
                            + "it must be at least 1 (source: " + rule.getSource() + ")");
        }
        if (effect.getTimes() != null && Boolean.TRUE.equals(effect.getPerTarget())) {
            throw new IllegalArgumentException(
                    "Op " + op + " cannot combine \"times\" with \"per_target\": one repeats the whole "
                            + "settlement and the other multiplies a single one, so the pair has two "
                            + "readings (source: " + rule.getSource() + ")");
        }
        boolean costBuffered = effect.getStackCostBuff() != null && !effect.getStackCostBuff().isBlank();
        String perTargetCounter = TriggerInterpreter.targetStacksCounter(effect);
        if (perTargetCounter != null) {
            if (perTargetCounter.isEmpty()) {
                throw new IllegalArgumentException("Op " + op + " states a blank target_stacks counter in \"times_from\" "
                        + "(source: " + rule.getSource() + ")");
            }
            if (effect.getSplit() != null || costBuffered) {
                throw new IllegalArgumentException("Op " + op + " cannot combine per-target target_stacks repetition "
                        + "with split or a stack cost (source: " + rule.getSource() + ")");
            }
        }
        if (costBuffered != (effect.getStackCostPerHit() != null)) {
            throw new IllegalArgumentException(
                    "Op " + op + " needs \"stack_cost_buff\" and \"stack_cost_per_hit\" together: the named stack "
                            + "counter and the layers each delivered instance spends (source: " + rule.getSource() + ")");
        }
        if (costBuffered && effect.getStackCostPerHit() < 1) {
            throw new IllegalArgumentException(
                    "Op " + op + " has \"stack_cost_per_hit\" = " + effect.getStackCostPerHit()
                            + "; a delivered instance must cost at least one layer (source: " + rule.getSource() + ")");
        }
        if (!costBuffered && effect.getStackCostRecord() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " states \"stack_cost_record\" without a stack cost; there is nothing to record "
                            + "(source: " + rule.getSource() + ")");
        }
        if (effect.getStackCostRecord() != null && effect.getStackCostRecord().isBlank()) {
            throw new IllegalArgumentException(
                    "Op " + op + " states a blank \"stack_cost_record\"; name the counter that records the paid layers "
                            + "(source: " + rule.getSource() + ")");
        }
        // "造成 90% 的虚数属性欢愉伤害，由敌方全体均分": the stated magnitude is the TOTAL, divided among the victims.
        if (Boolean.TRUE.equals(effect.getSplit())) {
            if (Boolean.TRUE.equals(effect.getPerTarget())) {
                throw new IllegalArgumentException(
                        "Op " + op + " states both \"split\" and \"per_target\": one divides the stated total "
                                + "among the victims and the other multiplies it by how many were hit, so the "
                                + "pair has two readings (source: " + rule.getSource() + ")");
            }
            String splitTarget = TriggerTargets.normalizeTarget(effect);
            // A split total can also target the cast's actual hit set: Cipher's Ultimate spreads its true-damage
            // total only over the designated target and its adjacent targets. `all_hit_enemies` resolves to that
            // hit set, so it has the same divisor semantics as `all_enemies`.
            boolean splitReachesSeveral = TriggerVocabulary.TARGET_ALL_ENEMIES.equals(splitTarget)
                    || "all_hit_enemies".equals(splitTarget);
            if (!splitReachesSeveral) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"split\" with target \"" + splitTarget + "\": the divisor IS how "
                                + "many units the effect reaches, so the field only says something for a "
                                + "selector that reaches several - write \"" + TriggerVocabulary.TARGET_ALL_ENEMIES
                                + "\" (source: " + rule.getSource() + ")");
            }
        }
        if (effect.getSkill() == null || effect.getSkill().isBlank()) {
            String literalScale = effect.getScale() == null ? "" : effect.getScale().trim();
            if (effect.getParts() != null && !effect.getParts().isEmpty()) {
                // 「100% 攻击力 + 150% 防御力」: several base terms summed into ONE instance. The rest of this chain
                // describes a SINGLE base, so the two spellings are mutually exclusive; every term faces the same
                // requirement a lone base would (a scale plus a share).
                if (!literalScale.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Op " + op + " states both \"parts\" and \"scale\": the parts ARE the base "
                                    + "(source: " + rule.getSource() + ")");
                }
                for (EffectSpec.Part part : effect.getParts()) {
                    if (part.getScale() == null || part.getScale().isBlank()) {
                        throw new IllegalArgumentException(
                                "Op " + op + " has a part with no \"scale\": every term needs the base it is a share of "
                                        + "(source: " + rule.getSource() + ")");
                    }
                    if (part.getPercent() == null && part.getPercentFromSkillParam() == null) {
                        throw new IllegalArgumentException(
                                "Op " + op + " has a part stating no share: give it \"percent\" or "
                                        + "\"percent_from_skill_param\" (source: " + rule.getSource() + ")");
                    }
                }
                TriggerValidator.requireElement(effect, op, rule, false);
            } else if (Boolean.TRUE.equals(effect.getAmountFromEvent())) {
                // 「等同于本次攻击总伤害值 #1% 的真实伤害」: the base is the number the event ANNOUNCES, and only one
                // event announces an attack's settled total. It is `amount_from_event` (+ `percent`), NOT
                // `scale: "event_amount"` - that spelling was withdrawn as a duplicate; what was missing is this reader.
                TriggerValidator.requireEvent(rule, op, TriggerEvent.ATTACK_FINISHED);
                if (!literalScale.isEmpty()) {
                    throw new IllegalArgumentException(
                            "Op " + op + " states both \"amount_from_event\" and \"scale\": the event's amount "
                                    + "and a scale are two different bases (source: " + rule.getSource() + ")");
                }
                TriggerValidator.requirePercent(effect, op, rule);
                TriggerValidator.requireElement(effect, op, rule, true);
                // The announced total has already been through every zone: a rider that settles through them again
                // multiplies them a second time, and a sum has no single factor to divide by.
                requireTrueDamage(effect, op, rule);
            } else if (TriggerInterpreter.SETTLED_DAMAGE_THIS_EVENT.equals(literalScale)) {
                // "equal to X% of the TOTAL damage value of this one": the share is taken of the SETTLED total, which
                // has already been through every zone. A rider settled through the zones again would multiply them a
                // second time, and a SUM over several instances has no single factor to divide by - so the only honest
                // reader of this scale is true damage.
                TriggerValidator.requirePercent(effect, op, rule);
                TriggerValidator.requireElement(effect, op, rule, true);
                requireTrueDamage(effect, op, rule);
            } else if ("original_damage".equals(literalScale)) {
                TriggerValidator.requireEvent(rule, op, TriggerEvent.DAMAGE_SETTLED);
                TriggerValidator.requirePercent(effect, op, rule);
                TriggerValidator.requireElement(effect, op, rule, true);
            } else {
                boolean maxHpShare = "owner_max_hp".equals(literalScale) || "target_max_hp".equals(literalScale)
                        || "actor_max_hp".equals(literalScale);
                if (maxHpShare) {
                    TriggerValidator.requirePercent(effect, op, rule);
                } else {
                    // `true` = 「原伤害的 50%」: `percent` may be a FRACTION of the one row share stated beside it. It is
                    // the damage path's own reading; every other op keeps the "exactly one share" refusal.
                    TriggerValidator.requireDerivedScale(effect, op, rule, false, true);
                }
                TriggerValidator.requireElement(effect, op, rule, true);
            }
        } else {
            TriggerValidator.requireSkill(effect, op, rule);
            TriggerValidator.requireDamageParam(effect, op, rule);
        }
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        requireFixedCrit(effect, op, rule);
        // 「该次欢愉伤害使用【美学底本】的属性值计算」: there is no Elation formula to redirect unless this IS Elation
        // damage, and the base it borrows is the table's row for the HOLDER's level - so the pair is required.
        if (effect.getElationFrom() != null) {
            if (effect.getElationFrom().isBlank()) {
                throw new IllegalArgumentException(
                        "Op " + op + " states a blank \"elation_from\": name the state whose holder the "
                                + "un-underlined terms come from (source: " + rule.getSource() + ")");
            }
            if (!"ELATION".equalsIgnoreCase(
                    effect.getDamageType() == null ? "" : effect.getDamageType().trim())) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"elation_from\" without \"damage_type\": \"ELATION\": the Elation "
                                + "formula is the only thing whose terms can be borrowed, so the field says "
                                + "nothing here (source: " + rule.getSource() + ")");
            }
            if (!"elation_base".equals(effect.getScale() == null ? "" : effect.getScale().trim())) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"elation_from\" with scale \""
                                + (effect.getScale() == null ? "(none)" : effect.getScale())
                                + "\": the borrowed base IS the level table's row, so the scale must be "
                                + "\"elation_base\" (source: " + rule.getSource() + ")");
            }
        }
    }

    @Override
    public void apply(OpContext ctx, DamageArgs args) {
        // `times` may be a provider ("once per stack") or the event's hit count, so the count itself is still resolved at
        // fire time; only what the sentence STATES is in the arguments.
        boolean stackFinanced = args.stackCostBuff() != null && !args.stackCostBuff().isBlank();
        // Who deals these instances - the same answer the damage path gets, asked once, because the attack announcement
        // below needs it too.
        CanHit attacker = TriggerInterpreter.attackAttacker(args, ctx.firing());
        String counter = TriggerInterpreter.targetStacksCounter(ctx.effect());
        if (counter != null) {
            java.util.Set<CanHit> hit = new java.util.LinkedHashSet<>();
            for (CanHit victim : ctx.targets()) {
                if (victim == null || victim.isDeath()) {
                    continue;
                }
                int repeats = victim.getBuffManager().stacksOf(counter);
                for (int i = 0; i < repeats; i++) {
                    hit.add(victim);
                    TriggerInterpreter.damage(args, ctx.effect(), ctx.battle(), ctx.firing(), victim, 1);
                }
            }
            if (!hit.isEmpty() && attacker instanceof com.laosun.aluminium.entity.Summon summon) {
                ctx.battle().fireSummonAttack(summon, hit.iterator().next(), java.util.List.copyOf(hit));
            }
            return;
        }
        int times = TriggerInterpreter.timesCount(ctx.battle(), ctx.effect(), ctx.firing());
        if (stackFinanced && ctx.effect().getTimes() == null && ctx.effect().getTimesFrom() == null) {
            // No stated count: a stack-financed chain continues for as long as it can pay for the next delivered
            // instance and its target selector still finds a living target.
            times = Integer.MAX_VALUE;
        }
        if (times <= 0) {
            return;
        }
        Resource spentLedger = null;
        if (stackFinanced && args.stackCostRecord() != null) {
            spentLedger = attacker.getResources() == null ? null : attacker.getResources().get(args.stackCostRecord());
            if (spentLedger == null) {
                throw new IllegalStateException("Op DAMAGE records its spent stack layers in \""
                        + args.stackCostRecord() + "\", but " + attacker.getName() + " does not declare that counter");
            }
            spentLedger.setExactValue(0);
        }
        java.util.Set<CanHit> hit = new java.util.LinkedHashSet<>();
        CanHit firstHit = null;
        boolean cannotPay = false;
        for (int repeat = 0; repeat < times && !cannotPay; repeat++) {
            List<CanHit> victims = ctx.targets();
            if (stackFinanced && victims.stream().noneMatch(victim -> victim != null && !victim.isDeath())) {
                break;
            }
            int divisor = 1;
            if (args.split()) {
                divisor = 0;
                for (CanHit victim : victims) {
                    if (victim != null && !victim.isDeath()) {
                        divisor++;
                    }
                }
                divisor = Math.max(1, divisor);
            }
            for (CanHit victim : victims) {
                if (victim == null || victim.isDeath()) {
                    TriggerInterpreter.damage(args, ctx.effect(), ctx.battle(), ctx.firing(), victim, divisor);
                    continue;
                }
                if (stackFinanced) {
                    int stacks = attacker.getBuffManager().stacksOf(args.stackCostBuff().trim());
                    if (stacks < args.stackCostPerHit()) {
                        cannotPay = true;
                        break;
                    }
                    int removed = attacker.getBuffManager().removeNamedStacks(args.stackCostBuff().trim(),
                            args.stackCostPerHit());
                    if (removed < args.stackCostPerHit()) {
                        cannotPay = true;
                        break;
                    }
                    if (spentLedger != null) {
                        spentLedger.setExactValue(spentLedger.exactValue() + removed);
                    }
                }
                hit.add(victim);
                TriggerInterpreter.damage(args, ctx.effect(), ctx.battle(), ctx.firing(), victim, divisor);
            }
        }
        // 「【神君】行动时…」: a rule-delivered attack by a SUMMON is that summon's attack, so it announces itself the same way
        // a real cast does (EnemySkill / SkillExecutor fire this very event). Without it the event only ever came from a
        // cast, and rules keyed on it - 1204's "after the Lord acts" pair, 1505's 行裁断 - never fired: measured, the
        // Lord's attack segments stayed at 7 after its own turn instead of resetting to 3.
        if (!hit.isEmpty() && attacker instanceof com.laosun.aluminium.entity.Summon summon) {
            ctx.battle().fireSummonAttack(summon, hit.iterator().next(), java.util.List.copyOf(hit));
        }
    }

    /**
     * Validates that the effect states <b>true damage</b>.
     *
     * <p>Required by the one scale that reads an <b>already settled</b> total
     * ({@link TriggerInterpreter#SETTLED_DAMAGE_THIS_EVENT}): that number has been through every zone once. A rider settled through the
     * zones again would land at an unknown multiple of the share its text states, and - unlike {@code original_damage},
     * which divides by the ONE triggering instance's own factor - a sum over several instances has no single factor to
     * divide out. True damage settles at exactly 1, which is what makes a stated "20%" mean 20%.
     */
    private static void requireTrueDamage(EffectSpec effect, String op, TriggerSpec spec) {
        String stated = effect.getDamageType() == null ? "" : effect.getDamageType().trim();
        if (!"TRUE".equalsIgnoreCase(stated)) {
            throw new IllegalArgumentException(
                    "Op " + op + " scales by the SETTLED total damage of the firing, so it must state \"damage_type\": "
                            + "\"TRUE\": the total has already been through every damage zone, and a rider that went "
                            + "through them again would settle at an unknown multiple of the share it states (it says '"
                            + (stated.isEmpty() ? "(none)" : stated) + "') (source: " + spec.getSource() + ")");
        }
    }

    /**
     * Validates a <b>stated crit</b> on a damage instance: {@code crit_rate: 1} (or {@code 0}), optionally together
     * with {@code crit_damage: X}.
     *
     * <p>Note: <b>Two legal rates, and they are the two ways of taking the roll away</b>:
     * {@code 1.0} = "always crits, no roll" (1505's riders) and {@code 0.0} = "<b>never</b> crits, no roll" - the
     * second one exists because a rule that copies a settled damage needs a <b>controlled</b> comparison: two battles
     * consume {@code Random} differently, so without it one instance crits and the other does not, and the ratio reads
     * exactly like a zone discrepancy (measured: 260.23584 -> 520.45168, a clean 2.0 that cost four rounds).
     * Note: Any other number is still refused: a probabilistic rate is the {@code CRIT_CHANCE} attribute, and these two
     * are not probabilities at all - they mean "the roll does not happen".
     *
     * <p>Note: <b>{@code crit_damage} is optional, and that is the sentence which fixes the RATE only</b> (8007/8008
     * Eidolon 6: the ultimate's crit rate is fixed at 100%). Stated alone, the rate takes the roll away and the crit
     * damage stays the attacker's own sheet - read exactly as a rolled crit reads it, after {@code DEALING_DAMAGE}, so
     * an instance-level crit-damage rider still applies. Stated together, the number wins over the sheet (that pair is
     * what a rider copying a settled damage uses). A {@code crit_damage} WITHOUT a rate is still refused: it says which
     * number a roll nobody described would use.
     */
    private static void requireFixedCrit(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.getCritRate() == null && effect.getCritDamage() == null) {
            return;
        }
        if (effect.getCritRate() == null) {
            throw new IllegalArgumentException(
                    "Op " + op + " states \"crit_damage\" without \"crit_rate\": a crit damage says which number a "
                            + "crit would use, and without the rate nothing says the roll does not happen "
                            + "(source: " + spec.getSource() + ")");
        }
        if (effect.getCritRate() != 1.0 && effect.getCritRate() != 0.0) {
            throw new IllegalArgumentException(
                    "Op " + op + " has \"crit_rate\": " + effect.getCritRate() + ", but the spellings this engine has "
                            + "are 1.0 (\"always crits, no roll\") and 0.0 (\"never crits, no roll\"): a probabilistic "
                            + "crit rate is the CRIT_CHANCE attribute, and \"fixed\" means the roll does not happen at "
                            + "all (source: " + spec.getSource() + ")");
        }
        if (effect.getCritDamage() != null && effect.getCritRate() == 1.0 && effect.getCritDamage() <= 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " has \"crit_damage\": " + effect.getCritDamage() + ", which is not a crit damage "
                            + "(1.5 = 150%) (source: " + spec.getSource() + ")");
        }
    }
}
