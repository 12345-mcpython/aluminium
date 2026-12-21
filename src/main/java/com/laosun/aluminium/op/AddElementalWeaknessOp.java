package com.laosun.aluminium.op;

import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.DamageElement;
import com.laosun.aluminium.enums.TriggerEvent;
import com.laosun.aluminium.model.EffectSpec;
import com.laosun.aluminium.model.TriggerSpec;
import com.laosun.aluminium.trigger.TriggerEffects;
import com.laosun.aluminium.trigger.TriggerPayload;
import com.laosun.aluminium.trigger.TriggerValidator;
import com.laosun.aluminium.trigger.TriggerVocabulary;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code ADD_ELEMENTAL_WEAKNESS}: give an enemy a weakness it did not have.
 *
 * <p>Two named sources sit beside the real element names: {@code party_first} (the party's first element) and
 * {@code random_absent} (an element the target does not already have). Neither is an error when it yields nothing -
 * the clause simply does nothing. A repeat insertion is <b>not</b> an insertion, so the check happens before the change
 * and the event fires only for a real one.
 *
 * <p>{@code resistance_down} rides the insertion: it lowers the victim's resistance to the element that was ACTUALLY
 * inserted, for the same {@code turns}. That is where the sentence's exception lives (「若添加的是敌方目标原有属性的
 * 弱点，则不会触发」), and it is why the reduction cannot be a second rule: only the insertion knows which element
 * landed and whether it landed at all.
 */
public final class AddElementalWeaknessOp implements OpHandler<AddElementalWeaknessArgs> {

    @Override
    public TriggerOperator op() {
        return TriggerOperator.ADD_ELEMENTAL_WEAKNESS;
    }

    @Override
    public AddElementalWeaknessArgs parse(EffectSpec effect) {
        return new AddElementalWeaknessArgs(effect.getElement() == null ? "" : effect.getElement().trim(),
                effect.getTurns(), effect.getResistanceDown());
    }

    @Override
    public void validate(AddElementalWeaknessArgs args, EffectSpec effect, TriggerSpec rule) {
        if (args.element().isBlank()) {
            throw new IllegalArgumentException("Op " + op().name() + " requires element (source: " + rule.getSource() + ")");
        }
        // Refused HERE, not at run time: an unknown element that only blows up when the rule finally fires is exactly
        // the silent mistake this library keeps closing.
        if (!TriggerVocabulary.isElementSource(args.element())
                && DamageElement.fromString(args.element()) == null) {
            throw new IllegalArgumentException("Op " + op().name() + " names element \"" + args.element()
                    + "\", which is neither a DamageElement, one of " + TriggerVocabulary.SPECIAL_ELEMENTS
                    + ", nor a \"" + TriggerVocabulary.HOLDERS_OF_ELEMENT_PREFIX + "<STATE>\" source"
                    + " (source: " + rule.getSource() + ")");
        }
        if (args.resistanceDown() != null) {
            // The attribute's own direction is "reduction", so a positive value lowers and a negative one would RAISE
            // the resistance - a sentence this corpus never states. Refusing the sign keeps a typo from becoming a
            // buff on the enemy with no symptom.
            if (args.resistanceDown() <= 0) {
                throw new IllegalArgumentException("Op " + op().name() + " states \"resistance_down\": "
                        + args.resistanceDown() + "; the attribute IS the reduction, so the number is positive "
                        + "(0.2 = 20% lower) (source: " + rule.getSource() + ")");
            }
            // The sentence that states a reduction states one duration for both halves; without `turns` the weakness
            // would be permanent and the reduction would silently outlive the sentence.
            if (args.turns() == null) {
                throw new IllegalArgumentException("Op " + op().name() + " states \"resistance_down\" without "
                        + "\"turns\": the reduction's duration is the weakness's own, so the sentence has to state it "
                        + "(source: " + rule.getSource() + ")");
            }
        }
        TriggerValidator.requireNoStackArguments(effect, op().name(), rule);
    }

    @Override
    public void apply(OpContext ctx, AddElementalWeaknessArgs args) {
        String named = args.element();
        if (named.startsWith(TriggerVocabulary.HOLDERS_OF_ELEMENT_PREFIX)) {
            insertEach(ctx, args, elementsOfHolders(ctx,
                    named.substring(TriggerVocabulary.HOLDERS_OF_ELEMENT_PREFIX.length()).trim()));
            return;
        }
        DamageElement weakness;
        if ("party_first".equals(named)) {
            weakness = ctx.battle() == null || ctx.battle().characters().isEmpty()
                    ? null : ctx.battle().characters().getFirst().getElement();
        } else if ("random_absent".equals(named)) {
            weakness = null;
            for (CanHit victim : ctx.targets()) {
                if (victim instanceof Enemy enemy) {
                    List<DamageElement> absent = new ArrayList<>();
                    for (DamageElement candidate : DamageElement.values()) {
                        if (!enemy.isWeakTo(candidate)) {
                            absent.add(candidate);
                        }
                    }
                    weakness = absent.isEmpty() ? null : absent.get(ctx.rng().nextInt(absent.size()));
                }
            }
        } else {
            weakness = DamageElement.fromString(named);
        }
        if (weakness == null) {
            if (TriggerVocabulary.SPECIAL_ELEMENTS.contains(named)) {
                return;
            }
            throw new IllegalStateException("Op ADD_ELEMENTAL_WEAKNESS names an element that is not a DamageElement");
        }
        insertEach(ctx, args, List.of(weakness));
    }

    /**
     * The elements held by the living units on the rule owner's side that carry {@code state}, in side order and
     * without repeats.
     *
     * <p>Nobody holding the state is a legal state of the world (「添加所有【共舞者】属性的弱点」 with no partner yet), so
     * the answer is an empty list and the insertion does nothing.
     */
    private static List<DamageElement> elementsOfHolders(OpContext ctx, String state) {
        List<DamageElement> elements = new ArrayList<>();
        if (ctx.battle() == null || ctx.firing().owner() == null) {
            return elements;
        }
        for (CanHit holder : ctx.battle().getSideOf(ctx.firing().owner())) {
            if (holder == null || holder.isDeath() || !holder.getBuffManager().hasState(state)) {
                continue;
            }
            if (holder instanceof com.laosun.aluminium.entity.Character character
                    && character.getElement() != null && !elements.contains(character.getElement())) {
                elements.add(character.getElement());
            }
        }
        return elements;
    }

    /**
     * Insert every element the victim does not already have; a repeat is not an insertion, so it neither re-fires
     * {@code WEAKNESS_ADDED} nor re-applies the reduction that rides the insertion.
     */
    private static void insertEach(OpContext ctx, AddElementalWeaknessArgs args, List<DamageElement> weaknesses) {
        for (CanHit victim : ctx.targets()) {
            if (!(victim instanceof Enemy enemy)) {
                continue;
            }
            for (DamageElement weakness : weaknesses) {
                if (enemy.isWeakTo(weakness)) {
                    continue;
                }
                if (args.turns() != null && args.turns() > 0) {
                    enemy.addWeakness(weakness, args.turns());
                } else {
                    enemy.addWeakness(weakness);
                }
                // Before the announcement: a rule answering WEAKNESS_ADDED sees the insertion as the sentence states it,
                // reduction included. Only on a real insertion - the "already weak" case is the sentence's exception.
                if (args.resistanceDown() != null) {
                    TriggerEffects.lowerInsertedWeaknessResistance(ctx.effect(), weakness, args.resistanceDown(),
                            ctx.battle(), ctx.firing(), enemy);
                }
                ctx.battle().fire(TriggerPayload.Simple.of(TriggerEvent.WEAKNESS_ADDED,
                        ctx.firing().owner(), enemy, 0, 0));
            }
        }
    }
}
