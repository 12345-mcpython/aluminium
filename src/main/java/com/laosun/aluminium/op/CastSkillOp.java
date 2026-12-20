package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.SkillType;

import java.util.Locale;

/**
 * {@code CAST_SKILL}: perform a whole skill as an effect of a rule.
 *
 * <p>The escape hatch for "immediately casts X": it runs the normal cast pipeline, so the skill's own zones, targets and
 * misses all apply. It names the skill either as a {@code SkillType} slot or as a memosprite data slot, and refuses the
 * row fields - the named skill is executed by the engine's own path, so there is no column to name.
 */
public final class CastSkillOp implements OpHandler<CastSkillArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.CAST_SKILL;
    }

    @Override
    public CastSkillArgs parse(EffectSpec effect) {
        return new CastSkillArgs(
                effect.getSkill(),
                effect.getSkillId(),
                effect.getCastTarget(),
                effect.getCastCountedLaughs(),
                Boolean.TRUE.equals(effect.getAsFollowUp()));
    }

    @Override
    public void validate(CastSkillArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        if (effect.getSkillId() == null && (effect.getSkill() == null || effect.getSkill().isBlank())) {
            throw new IllegalArgumentException("Op " + op + " requires skill (a SkillType slot name) or skill_id "
                    + "(a memosprite data slot) (source: " + rule.getSource() + ")");
        }
        if (effect.getSkill() == null || effect.getSkill().isBlank()) {
            requireNoRowArguments(effect, op, rule);
            return;
        }
        try {
            SkillType.valueOf(effect.getSkill().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException notASlot) {
            throw new IllegalArgumentException("Op " + op + " names skill \"" + effect.getSkill()
                    + "\", which is not a SkillType (source: " + rule.getSource() + ")");
        }
        requireNoRowArguments(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, CastSkillArgs args) {
        TriggerEffects.castSkill(ctx, args);
    }

    /**
     * Refuses the magnitude family ({@code amount} / {@code scale} / {@code percent} / {@code attribute} /
     * {@code buff}) on an op that has no use for any of them.
     * <p>Same reasoning as {@code requireNoTarget} and {@code requireNoStackArguments}: a field the interpreter
     * never reads is a rule that says one thing and does another. The message names the field, because
     * "which of my six fields was ignored" is otherwise a guessing game.
     * Refuses the fields that would be a <b>second reading</b> of a skill's row, on the ops that cast a named skill
     * through the engine's own {@code SkillExecutor} path ({@code CAST_SKILL}).
     *
     * <p>Why this is a refusal rather than "just ignore it": the op reads the multiplier from the row's first column,
     * the neighbouring column for a blast, the element, the base attribute and the damage type from the skill's own
     * data. An author who writes {@code damage_param} is asking for a different reading -- and the honest answer is
     * no, because a second reading is how this op came to be broken in three ways at once (see {@code castSkill}).
     * A field the engine silently ignores is the failure mode this project ranks worst.
     */
    private static void requireNoRowArguments(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.getDamageParam() != null || effect.getDamageLevel() != null || effect.getAttribute() != null
                || effect.getElement() != null || effect.getAmount() != null || effect.getScale() != null
                || effect.getPercent() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " casts the named skill with that skill's OWN row, so it takes no "
                            + "\"damage_param\" / \"damage_level\" / \"attribute\" / \"element\" / \"amount\" / "
                            + "\"scale\" / \"percent\": those would be a second reading of numbers the engine "
                            + "already reads once, and the engine's own cast path would ignore them without a word "
                            + "(source: " + spec.getSource() + ")");
        }
    }
}
