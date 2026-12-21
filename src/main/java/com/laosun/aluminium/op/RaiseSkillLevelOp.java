package com.laosun.aluminium.op;

import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerInterpreter;
import com.laosun.aluminium.trigger.TriggerValidator;

import java.util.Locale;

/**
 * {@code RAISE_SKILL_LEVEL}: raise one of the owner's skill slots by N levels for this battle.
 *
 * <p>The level a skill is read at is character data plus this battle's raises, and one op raises it - never a second
 * copy of the rule at another level. The ways to name the slot ({@code skill}, {@code skills}, a character's own
 * data slot as {@code skill_id}, and a memosprite's data slot as {@code memosprite + skill_id}) are mutually
 * exclusive, because each names a different thing.
 */
public final class RaiseSkillLevelOp implements OpHandler<RaiseSkillLevelArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.RAISE_SKILL_LEVEL;
    }

    @Override
    public RaiseSkillLevelArgs parse(EffectSpec effect) {
        double delta = effect.getAmount() == null ? 0 : effect.getAmount();
        return new RaiseSkillLevelArgs(delta,
                Boolean.TRUE.equals(effect.getMemosprite()),
                effect.getSkillId(),
                effect.getSkills() == null ? null : java.util.List.copyOf(effect.getSkills()),
                effect.getSkill());
    }

    @Override
    public void validate(RaiseSkillLevelArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        TriggerValidator.requireEvent(rule, op, TriggerEvent.BATTLE_START);
        if (Boolean.TRUE.equals(effect.getMemosprite())) {
            // "忆灵技等级+1": the OWNER's memosprite, addressed by its DATA SLOT. Both halves are stated because each is
            // a different mistake: `skill` would name a character slot, and no `skill_id` would raise nothing at all.
            if (effect.getSkills() != null) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"memosprite\" and \"skills\": a memosprite's slots are data "
                                + "slots, stated one at a time as \"skill_id\"; \"skills\" lists character "
                                + "SkillType slots (source: " + rule.getSource() + ")");
            }
            if (effect.getSkill() != null && !effect.getSkill().isBlank()) {
                throw new IllegalArgumentException(
                        "Op " + op + " states both \"skill\" and \"memosprite\": a memosprite's skills are "
                                + "addressed by \"skill_id\" (their data slot), while \"skill\" names one of "
                                + "the CHARACTER's SkillType slots - which is a different skill "
                                + "(source: " + rule.getSource() + ")");
            }
            if (effect.getSkillId() == null || effect.getSkillId() <= 0) {
                throw new IllegalArgumentException(
                        "Op " + op + " states \"memosprite\" but no \"skill_id\": name the memosprite's DATA "
                                + "SLOT there (a positive number, e.g. 1) "
                                + "(source: " + rule.getSource() + ")");
            }
        } else if (effect.getSkills() != null) {
            if (effect.getSkill() != null && !effect.getSkill().isBlank()) {
                throw new IllegalArgumentException(
                        "Op " + op + " states both \"skill\" and \"skills\": state one slot as \"skill\" or "
                                + "several as \"skills\" (source: " + rule.getSource() + ")");
            }
            if (effect.getSkillId() != null) {
                throw new IllegalArgumentException(
                        "Op " + op + " combines \"skills\" with \"skill_id\" without \"memosprite\": a data slot is "
                                + "raised one at a time with \"skill_id\", not beside a list of SkillType slots "
                                + "(source: " + rule.getSource() + ")");
            }
            requireSkillSlots(effect.getSkills(), op, rule);
        } else {
            if (effect.getSkillId() != null) {
                if (effect.getSkill() != null && !effect.getSkill().isBlank()) {
                    throw new IllegalArgumentException(
                            "Op " + op + " states both \"skill\" and \"skill_id\": a character's slot is named either "
                                    + "by SkillType or by its data slot, never both "
                                    + "(source: " + rule.getSource() + ")");
                }
                if (effect.getSkillId() <= 0) {
                    throw new IllegalArgumentException(
                            "Op " + op + " states \"skill_id\" " + effect.getSkillId()
                                    + ": a character skill's data slot is a positive number "
                                    + "(source: " + rule.getSource() + ")");
                }
            } else {
                TriggerValidator.requireSkill(effect, op, rule);
            }
        }
        double amount = effect.getAmount() == null ? 0 : effect.getAmount();
        if (amount < 1 || amount != Math.floor(amount)) {
            throw new IllegalArgumentException(
                    "Op " + op + " raises a skill's level, so \"amount\" is a count of levels: a whole number "
                            + ">= 1, got " + (effect.getAmount() == null ? "nothing" : amount)
                            + " (source: " + rule.getSource() + ")");
        }
        rejectSkillLevelExtras(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, RaiseSkillLevelArgs args) {
        TriggerInterpreter.raiseSkillLevel(args, ctx.firing());
    }

    /**
     * Validates a {@code skills} list: at least one slot, every name a {@link SkillType}, and no slot twice.
     *
     * <p>A duplicate is refused because each entry raises the same slot again: {@code ["SKILL", "SKILL"]} with
     * {@code amount: 9} would raise it by 18, which is not "the file's slots are nine levels up" but a counting
     * accident that looks exactly like the intended line.
     */
    private static void requireSkillSlots(java.util.List<String> skills, String op, TriggerSpec spec) {
        if (skills.isEmpty()) {
            throw new IllegalArgumentException(
                    "Op " + op + " states an empty \"skills\": list at least one slot, or omit the field to raise "
                            + "one \"skill\" (source: " + spec.getSource() + ")");
        }
        java.util.Set<String> seen = new java.util.LinkedHashSet<>();
        for (String raw : skills) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException(
                        "Op " + op + " has a blank entry in \"skills\"; every entry must name a skill slot "
                                + "(source: " + spec.getSource() + ")");
            }
            String slot = raw.trim().toUpperCase(Locale.ROOT);
            try {
                SkillType.valueOf(slot);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Op " + op + " names an unknown skill slot '" + raw + "' in \"skills\" "
                                + "(source: " + spec.getSource() + ")");
            }
            if (!seen.add(slot)) {
                throw new IllegalArgumentException(
                        "Op " + op + " names the skill slot '" + raw + "' twice in \"skills\"; each entry raises "
                                + "that slot, so the duplicate would raise it twice "
                                + "(source: " + spec.getSource() + ")");
            }
        }
    }


    /**
     * Refuses every field a {@code RAISE_SKILL_LEVEL} effect does not read.
     *
     * <p>Note: It cannot reuse {@code rejectAmendmentExtras}: that one forbids {@code skill} outright (a
     * {@code MODIFY_RULE} names a <b>rule</b>, never a slot), and this op's whole meaning is <b>which</b> slot is
     * raised. Written out rather than parameterised because the two lists really are different statements - the
     * shared-looking version made the op refuse the field it needs (measured: five cases went red with
     * "raises exactly one number on the rule it names").
     */
    private static void rejectSkillLevelExtras(EffectSpec effect, String op, TriggerSpec spec) {
        if (effect.getPercent() != null || effect.getScale() != null || effect.getTurns() != null
                || effect.getPermanent() != null || effect.getUntil() != null
                || effect.getAttribute() != null || effect.getBuff() != null
                || effect.getTarget() != null || effect.getResource() != null
                || effect.getDamageParam() != null || effect.getDamageLevel() != null
                || effect.getElement() != null || effect.getControl() != null
                || effect.getBaseChance() != null || effect.getKind() != null
                || effect.getStacks() != null || effect.getTicksOn() != null
                || effect.getAsAttack() != null || effect.getPerTarget() != null
                || effect.getCritRate() != null || effect.getCritDamage() != null
                || effect.getRule() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " raises skill slots' levels and states nothing else: \"skill\" (one slot) or "
                            + "\"skills\" (several) and \"amount\" (how many levels), and it reads no other field "
                            + "(source: " + spec.getSource() + ")");
        }
    }
}
