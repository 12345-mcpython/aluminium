package com.laosun.aluminium.op;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerLifetimes;
import com.laosun.aluminium.trigger.TriggerValidator;

import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.buff.BuffManager;

/**
 * {@code EXTEND_BUFF}: lengthen a state that is already on the unit.
 *
 * <p>The mirror of a duration and not of a grant: applying the state again would replace it, which is why "one more
 * turn" needs its own op. It names the buffs by state or attribute and adds turns to them; {@code permanent} /
 * {@code until} describe how a NEW buff ends and are not read here.
 */
public final class ExtendBuffOp implements OpHandler<ExtendBuffArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.EXTEND_BUFF;
    }

    @Override
    public ExtendBuffArgs parse(EffectSpec effect) {
        return new ExtendBuffArgs(effect.getTurns(), effect.getKind(), effect.getBuff(), effect.getAttribute());
    }

    @Override
    public void validate(ExtendBuffArgs args, EffectSpec effect, TriggerSpec rule) {
        String op = op().name();
        requireSignedTurns(effect, op, rule);
        TriggerValidator.requireNoStackArguments(effect, op, rule);
        if (Boolean.TRUE.equals(effect.getPermanent()) || TriggerLifetimes.eventBound(effect)) {
            throw new IllegalArgumentException(
                    "Op " + op + " adds turns to a buff that already exists; \"permanent\" / \"until\" "
                            + "describe how a NEW buff ends and are not read here "
                            + "(source: " + rule.getSource() + ")");
        }
        requireExtendFilter(effect, op, rule);
    }

    @Override
    public void apply(OpContext ctx, ExtendBuffArgs args) {
        TriggerEffects.extendBuff(ctx, args);
    }

    /**
     * Validates the duration of an {@code APPLY_CONTROL} (required and positive).
     * <p>Required rather than defaulted: "enter the frozen state" with no turn count would be a <b>permanent</b> lock -
     * a wrong mechanic that reads like a working rule, which is the one thing this vocabulary refuses. The
     * documents always state it ("lasting 1 turn").
     * The delta of an EXTEND_BUFF: non-zero and signed (the game does `SetModifierValue{Add, LifeTime}` on a named modifier).
     */
    private static void requireSignedTurns(EffectSpec effect, String op, TriggerSpec spec) {
        Integer turns = effect.getTurns();
        if (turns == null || turns == 0) {
            throw new IllegalArgumentException(
                    "Op " + op + " requires a non-zero \"turns\" (add turns, or a negative number to take them away); zero would "
                            + "read like a working rule and change nothing (source: " + spec.getSource() + ")");
        }
    }

    /**
     * Validates the <b>one</b> filter {@code EXTEND_BUFF} needs: {@code "buff"} (a state's name, or shield) or
     * {@code "attribute"} (the attribute a modifier sits on).
     *
     * <p>Note: <b>Exactly one, and it is required.</b> Without a filter the op would mean "lengthen everything I have on
     * that unit", and that is a wrong number waiting to happen: Bronya (布洛妮娅)'s DEFENCE trace buff from {@code BATTLE_START}
     * is still ticking when she casts her Skill, so her Eidolon (星魂) 6 would silently lengthen that one too. Stating both is
     * refused for the same reason - there is no reading in which a buff is named by a state <i>and</i> an attribute.
     *
     * <p>The <b>name</b> is checked against the closed spellings the engine knows (the four DOT names, the three
     * control names, shield) and otherwise accepted as a {@code StateBuff} name - which is free-form by design, exactly
     * like {@code has_state}'s argument. The <b>attribute</b> is a name from {@code AttributeType}.
     */
    private static void requireExtendFilter(EffectSpec effect, String op, TriggerSpec spec) {
        boolean byName = effect.getBuff() != null && !effect.getBuff().isBlank();
        boolean byAttribute = effect.getAttribute() != null && !effect.getAttribute().isBlank();
        if (byName && byAttribute) {
            throw new IllegalArgumentException(
                    "Op " + op + " states both \"buff\" and \"attribute\"; a buff is named one way or the other "
                            + "(a state's name, or the attribute a modifier sits on) -- keep one "
                            + "(source: " + spec.getSource() + ")");
        }
        if (!byName && !byAttribute) {
            // "extend all of one's own buff effects by 1 turn" (readers: 1506 Silver Wolf (银狼) LV.999's talent and its Eidolon 2).
            // Note: The refusal below still stands -- what it argues against is saying nothing at all,
            // whereas what is let through here is stating the whole set explicitly -- the author said what was to be extended,
            // so that refusal's reason ("it would extend buffs the sentence never mentions") does not hold here.
            if (effect.getKind() != null && "all".equalsIgnoreCase(effect.getKind().trim())) {
                return;
            }
            throw new IllegalArgumentException(
                    "Op " + op + " needs the buff it lengthens: \"buff\" (a state's name such as burn / frozen / "
                            + "\"" + BuffManager.SHIELD_STATE + "\", or any named state), \"attribute\" (e.g. "
                            + "ALL_DAMAGE_TYPE_BOOST for a \"damage boost effect\"), or an explicit "
                            + "\"kind\": \"all\" for \"all buff effects\". Without one it would mean \"everything "
                            + "I have on that unit\", which would lengthen buffs the sentence never mentions "
                            + "(source: " + spec.getSource() + ")");
        }
        if (byAttribute) {
            AttributeType attribute;
            try {
                attribute = AttributeType.fromString(effect.getAttribute());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(
                        "Op " + op + " names unknown attribute '" + effect.getAttribute()
                                + "'; use a name from AttributeType, e.g. ALL_DAMAGE_TYPE_BOOST / ATTACK "
                                + "(source: " + spec.getSource() + ")");
            }
            if (attribute.isPercentVariant()) {
                throw new IllegalArgumentException(
                        "Op " + op + " names '" + effect.getAttribute() + "', one of the four *_PERCENT "
                                + "AttributeBuilder input keys; a modifier is never stored on one of those, so "
                                + "nothing could ever match " + "(source: " + spec.getSource() + ")");
            }
        }
        if (effect.getAmount() != null || effect.getScale() != null || effect.getPercent() != null
                || effect.getSkill() != null || effect.getDamageParam() != null
                || effect.getElement() != null || effect.getControl() != null || effect.getBaseChance() != null) {
            throw new IllegalArgumentException(
                    "Op " + op + " adds turns to a buff that already exists and states nothing else: the buff it "
                            + "lengthens keeps its own numbers (no amount / scale / percent / element / control / "
                            + "base_chance / skill) (source: " + spec.getSource() + ")");
        }
    }
}
