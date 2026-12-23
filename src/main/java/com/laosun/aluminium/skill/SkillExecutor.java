package com.laosun.aluminium.skill;

import com.laosun.aluminium.buff.SuperBreakBuff;
import com.laosun.aluminium.damage.BreakDamageCalculator;
import com.laosun.aluminium.damage.Damage;
import com.laosun.aluminium.data.SkillData;
import com.laosun.aluminium.data.SkillEffects;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.*;
import com.laosun.aluminium.model.SkillEffectSpec;
import com.laosun.aluminium.trigger.TriggerMagnitudes;
import com.laosun.aluminium.trigger.TriggerPayload;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static java.lang.IO.println;

/**
 * Turns one skill activation into the right number of {@link Damage} objects.
 *
 * <p>A skill is always "N hits on M targets"; every hit is settled independently through
 * {@link Battle#applyDamage(CanHit, Damage)} (each hit rolls crit and settles on its own).
 *
 * <p><b>Targeting:</b> the caller only picks the <b>main target</b>
 * ({@code targets.getFirst()}); how many targets actually get hit is a property of the
 * effect, not of the caller:
 * <ul>
 *   <li>{@code SINGLE_ATTACK} / {@code MAZE_ATTACK} to the main target only</li>
 *   <li>{@code AOE_ATTACK} to every targetable enemy on the field</li>
 *   <li>{@code BLAST} to the main target plus its battlefield neighbours (left / right)</li>
 *   <li>{@code BOUNCE} to N hits (N = the second skill param), re-targeting a living enemy each hit</li>
 * </ul>
 *
 * <p>Out-of-Bounds targets (1415 skill 3's 界外: our side and the enemy cannot actively select them) are removed from the
 * caller's selection before the cast; self-targets stay legal.
 *
 * <p>Non-damaging effects (heal / shield / buff / control / summon) return immediately and
 * are dispatched in later phases - importantly, their params are <i>not</i> damage
 * multipliers (e.g. cid 1001 slot 2 is a shield whose first param is a shield ratio).
 *
 * <p>After the segments are settled the attack-level event
 * {@link com.laosun.aluminium.event.AttackEvent} is broadcast to every ally, carrying
 * the actually-hit targets and the total settled damage - that is where Robin (知更鸟)'s [concerto (协奏)]
 * (Concerto) / Tribbie (缇宝)'s field spawn additional damage / true damage from someone else's
 * attack.
 *
 * @see SkillEffectType#isDamaging()
 */
public final class SkillExecutor {

    private SkillExecutor() {
    }

    /**
     * Expands one skill activation into hits, settles them and broadcasts the attack event.
     *
     * <p>This is the single hook for skill energy gain: no matter whether the skill deals
     * any damage (buffs/shields/heals also gain energy) and no matter whether the params are empty,
     * the caster is settled once through
     * {@link Battle#grantSkillEnergy(CanHit, Skill, Set)} when the cast finishes.
     *
     * @param battle  the running battle (targets are taken from {@code battle.targetableEnemies()})
     * @param skill   the skill being used (its {@link SkillData} decides the shape)
     * @param user    the caster
     * @param targets the caller's selection; only the first entry (main target) is used
     */
    public static void execute(Battle battle, Skill skill, CanHit user, List<? extends CanHit> targets) {
        // 「我方与敌方无法主动选中界外单位」 (1415's skill 3): an Out-of-Bounds target is skipped by the skill's target
        // selection, exactly as targetableEnemies() skips an untargetable enemy. A unit targeting itself is not an
        // active selection of another unit, so self-targets stay legal.
        if (targets != null) {
            boolean excluded = false;
            for (CanHit target : targets) {
                if (target != null && target != user && target.isUntargetable()) {
                    excluded = true;
                    break;
                }
            }
            if (excluded) {
                List<CanHit> kept = new ArrayList<>();
                for (CanHit target : targets) {
                    if (target != null && (target == user || !target.isUntargetable())) {
                        kept.add(target);
                    }
                }
                targets = kept;
            }
        }
        Set<CanHit> hitTargets = new LinkedHashSet<>();   // targets actually hit (including those that died on the spot)
        // The pre-cast hook, and the only moment at which a rule can still change what this cast
        // does. It fires before the damage is expanded because "this cast's damage is not mine to deal" is a fact
        // about the CAST: a rule that learns it afterwards (on ULT_CAST, say) can no longer stop the swing.
        // Which cast this is, computed ONCE and early: `CAST_SETUP` is the pre-cast hook and the only
        // place a rule can raise something the cast's OWN heal must see, so it has to know the slot -- cones 20001 /
        // 21000 state exactly that. The expression is the same one the after-events use, so the two cannot disagree.
        SkillCategory category = effectiveCategory(skill);
        Battle.PendingCast cast = battle.beginCast(skill, user);
        // 「阿哈时刻」 opens on ANY Elation-skill cast - a system fact (13 rows are ElationDamage), applied before the
        // pre-cast hook so a rule on CAST_SETUP already sees the moment it is opening.
        battle.openAhaMoment(user, category);

        try {
            // The AIMED unit, not null: `targets` is the caller's selection and only its first entry is
            // the main target (see the method's javadoc), so this is exactly the unit the cast is aimed at -- the ally,
            // when the skill is aimed at one. The pre-cast hook is where a rule still has time to change what the cast
            // does, so it must be able to answer "at WHOM". Its reader is light cone 23048 clause 3 ("after the wearer casts
            // a skill on a single ally, the TARGET's skill damage rises"), which needs a category-carrying event that
            // fires BEFORE settlement and names the ally -- SKILL_CAST names it but fires after, and it is refused by
            // `from_category` for that reason (see CAST_CARRYING_EVENTS).
            CanHit aimed = targets == null || targets.isEmpty() ? null : targets.getFirst();
            // The slot rides along: the comment above already states that the pre-cast hook "has to know the slot",
            // but the call did not pass one, so `from_skill_id` read 0 on this event -- measured: a rule gated on
            // `self has_state <state>` + `target == self` + `actor is_summon` FIRED, and the same rule plus `from_skill_id == 0` also
            // fired while `from_skill_id == 16` and `== 1141516` did not. Passing it is what makes a NON-attack cast nameable: a
            // memosprite's skill is a BUFF, so it raises none of SKILL_CAST / ULT_CAST / BASIC_ATTACK (dispatch's switch fires those
            // only for BPSKILL / ULTRA / NORMAL).
            battle.fire(TriggerPayload.Cast.of(TriggerEvent.CAST_SETUP, user, aimed, 0, 0, category,
                    skill == null ? 0 : skill.getSkillSlot(), 0, List.of()));
            if (!cast.damageDelegated()) {
                resolveHits(battle, skill, user, targets, hitTargets);
            }
        } finally {
            battle.endCast(cast);
        }
        // The skill cast event - placed between "damage has been expanded" and "energy has
        // been settled", so a listener gets both "what was cast" and "who was actually hit".
        // Non-damaging skills fire it too (hitTargets empty), which is exactly the trigger source
        // for effects like "restore skill points after casting a skill".
        //
        // Note: A delegated cast fires it with an EMPTY hit set, and that is the point: the swing happens later, as
        // whatever the rules deliver it with (for Evernight (长夜月)'s ultimate, `COMMAND_SUMMON` on this very event). So a
        // delegated cast is "no damage of mine", never "no cast happened".
        try {
            broadcastSkillCast(battle, user, skill, hitTargets, targets);
            // A MEMOSPRITE swinging through this path is still "the memosprite attacked": SUMMON_ATTACK used to be
            // raised only from `EnemySkill.execute`, so a data-driven memosprite (its skills live in
            // `Summon.skillsByDataSlot`, cast through here) never raised it - and every clause of the form "when the
            // wearer's memosprite uses its skill" (cone 23042's vulnerability, 1512's own damage boost) was dead.
            // Measured: no firing site for a DefaultSkill cast by a Summon.
            if (user instanceof com.laosun.aluminium.entity.Summon && !hitTargets.isEmpty()) {
                // Guarded: a rider hung on SUMMON_ATTACK must not announce a second attack (cone 23042 measured it).
                battle.fireSummonAttack(user, hitTargets.iterator().next(), java.util.List.copyOf(hitTargets));
            }
            battle.grantSkillEnergy(user, skill, hitTargets);
        } finally {
            // The cast's own events have been delivered, so its "what did it actually apply" record goes away: a
            // rule firing later must not read this cast's counts as if they were its own (see Battle.endCastOutcome).
            battle.endCastOutcome();
        }
        // 「与上一次施放的欢愉技不同」 (light cone 23064): recorded AFTER the cast's events, so a CAST_SETUP rule still sees
        // the previous value while it runs. The key is the slot, the same number `from_skill_id` reports.
        if (category == SkillCategory.ELATION_DAMAGE && skill != null) {
            user.setLastElationSkillId(skill.getSkillSlot());
        }
    }

    /**
     * The category a cast announces in its events: the parsed skill data's category, unless the curated row states
     * 「不视为使用战技」 ({@code skill_effects.json}'s {@code not_a_skill}) - then no cast event fires and the payloads
     * carry {@code UNSPECIFIED}. The row's skill-point cost is not decided here.
     *
     * @param skill the skill being cast
     * @return the category the events of this cast carry
     */
    private static SkillCategory effectiveCategory(Skill skill) {
        if (skill == null || skill.getData() == null) {
            return SkillCategory.UNSPECIFIED;
        }
        if (com.laosun.aluminium.data.SkillEffects.notASkill(skill)) {
            return SkillCategory.UNSPECIFIED;
        }
        return skill.getData().getCategory();
    }

    /**
     * Fires {@link com.laosun.aluminium.event.SkillCastEvent} -
     * same convention as {@link #broadcastAfterAttack}: every one of our members receives it,
     * and interested parties receive it directly. Deliberately does not require {@code hitTargets} to
     * be non-empty (non-damaging skills fire it too).
     */
    private static void broadcastSkillCast(Battle battle, CanHit user, Skill skill,
                                           Set<CanHit> hitTargets, List<? extends CanHit> targets) {
        List<CanHit> hits = List.copyOf(hitTargets);
        List<CanHit> chosen = targets == null ? List.of() : List.copyOf(targets);
        for (CanHit ally : battle.allies()) {
            ally.onSkillCast(battle, user, skill, hits, chosen);
        }
        // The same moment, delivered to the data-driven trigger tables.
        //
        // Three events are derived from a cast, because the game's text distinguishes them:
        //   ULT_CAST      "after the wearer uses their Ultimate"   -- owner filters with `actor == self`
        //   SKILL_CAST    "when <someone> uses their Skill"        -- owner filters with `actor == self`
        //   BASIC_ATTACK  "after the wearer uses their Basic ATK"  -- owner filters with `actor == self`
        //   ALLY_ATTACK   "after an ally attacks"                  -- owner filters with `actor != self`,
        //                                                             and can count `hit_count`
        // "Which kind of cast is this" is read from the parsed skill data (`SkillCategory` from
        // `skills.json`'s attack_type), never from a skill's name or slot: the data is the only place
        // that knows, and a new skill must not need an engine change.
        //
        // The split has to be made here rather than in the data, because the condition DSL has no
        // variable for the kind of cast (it knows actor / target / hit_count only). Note: It is also the
        // bug that this switch exists to close: if SKILL_CAST meant "any cast that
        // is not an ultimate", "when the wearer uses their Skill" rules -- relic set 109's ATK buff,
        // Robin (知更鸟)'s Sequential Passage (模进乐段) -- would also fire on basic attacks. An over-trigger is a wrong number with no
        // error attached, which is exactly what this project treats as the worst failure mode.
        //
        // Everything else (technique, map basic attack, assist, elation damage, talents with an empty
        // attack_type) fires none of the three: those are not an in-battle cast. A rule that needs one
        // of them must ask for its own event, and until it exists that is a loud load-time failure
        // rather than a rule that quietly never runs.
        //
        // ALLY_ATTACK is not part of the split: any attack that lands is still an attack, ultimate
        // included.
        //
        // The buff-level broadcast above is deliberately *not* narrowed the same way: it hands the
        // listener the Skill object, so a buff reads the category itself when it cares (SkillCastEvent).
        //
        // `actor` = the caster. `target` = the unit the caller AIMED AT -- its main target, i.e. `targets`'s
        // first entry, which for a support cast is the ally chosen. Note: It is NOT "everything the effect
        // reached": an AOE reaches several units and only the first of them is named here, so a rule that
        // cares about coverage still counts `hit_count`, and the per-target events (HP_LOST etc.) carry their
        // own subject. The distinction is what "make a designated single ally ..." needs: before this the
        // field was null for every cast, and "the ally I chose" was unexpressible.
        CanHit aimed = chosen.isEmpty() ? null : chosen.getFirst();

        // How many of the targets this attack CONNECTED WITH carry its own element's weakness (cone 21040).
        // Counted here because this is the only place holding the whole set; the per-target events cannot
        // reconstruct it, since a multi-target attack fires them one target at a time.
        int weakHitCount = 0;
        if (skill != null && skill.getData() != null && skill.getData().getElement() != null) {
            Object element = skill.getData().getElement();
            for (CanHit hit : hits) {
                if (hit instanceof com.laosun.aluminium.entity.Enemy enemy
                        && enemy.isWeakTo((com.laosun.aluminium.enums.DamageElement) element)) {
                    weakHitCount++;
                }
            }
        }
        // A skill with no data (an EnemySkill, a hand-made placeholder constructed by a test) has no
        // attack_type to testify and is treated as UNSPECIFIED: it fires none of the three events.
        // Guessing from the slot instead would make the answer depend on how the skill was built.
        SkillCategory category = effectiveCategory(skill);
        switch (category) {
            case ULTRA -> battle.fire(TriggerPayload.Cast.of(TriggerEvent.ULT_CAST, user, aimed, hits.size(),
                    battle.getLastUltEnergySpent(), category, skill.getSkillSlot(), weakHitCount, hits));
            case BPSKILL -> battle.fire(TriggerPayload.Cast.of(TriggerEvent.SKILL_CAST, user, aimed, hits.size(),
                    0, category, skill.getSkillSlot(), weakHitCount, hits));
            case NORMAL -> battle.fire(TriggerPayload.Cast.of(TriggerEvent.BASIC_ATTACK, user, aimed, hits.size(),
                    0, category, skill.getSkillSlot(), weakHitCount, hits));
            default -> {
                // not an in-battle cast: see above
            }
        }
        if (!hits.isEmpty()) {
            // Note: Deliberately NOT handed the aim, unlike the three cast events above: ALLY_ATTACK fires for one of
            // OUR attacks, so the unit it was aimed at is always on the other side -- no rule of ours could ask
            // about it (`target == self` would be permanently false, and there is no selector for "an enemy").
            // Passing it would be information with no reader, which is the shape this project keeps refusing.
            // Note: category rides along: "cast a basic attack/Skill/Ultimate 2 times" must tell the three slots apart, and this
            // is the one event that fires once per CAST (DEALING_DAMAGE would count hits).
            battle.fire(TriggerPayload.Cast.of(TriggerEvent.ALLY_ATTACK, user, aimed, hits.size(),
                    0, category, skill.getSkillSlot(), weakHitCount, hits));
        }
    }

    /**
     * Switch for the undispatched diagnostic log of non-damaging skills.
     *
     * <p>{@link #resolveHits} silently returns when "the skill is not a damaging one" - that is,
     * after a heal/shield/buff/control/summon skill is cast nothing at all happens (only the
     * energy gain is still given). That is very hard to notice in a real team: in the log the skill
     * "went off", there was just no effect. So a toggleable diagnostic is provided here.
     *
     * <p>Why it is off by default: {@code Main}'s demo casts heals and shields every turn, and
     * having it on by default would flood the output. A bare {@code IO.println} would pollute the demo output, so it is an
     * explicit switch instead.
     */
    private static boolean logNotDispatched = false;

    /**
     * Turns the "non-damaging skill was not dispatched" diagnostic log on/off. Turn it on for tests
     * and troubleshooting; keep it off for real runs.
     */
    public static void setLogNotDispatched(boolean enabled) {
        logNotDispatched = enabled;
    }

    /**
     * Records that "this skill was not fired". It also labels which phase implements it - so that
     * seeing "the cast succeeded but had no effect" does not leave you without a lead.
     */
    private static void logNotDispatched(Skill skill, CanHit user, SkillEffectType effect,
                                         List<? extends CanHit> targets) {
        if (!logNotDispatched) {
            return;
        }
        String phase = switch (effect.getCategory()) {
            case HEAL -> "P6-2 implemented (goes through Battle.heal, not this executor)";
            case BUFF -> "P10-3 Buff system";
            case CONTROL -> "P10-6 Debuff / control";
            case SUMMON -> "P9-4 summons";
            case PASSIVE -> "pure passive, should never be cast as an action";
            case DAMAGE -> "damaging type (should not reach here)";
        };
        var data = skill.getData();
        println("[SkillExecutor] NOT DISPATCHED: " + data.getSkillType() + " / " + effect
                + " (" + user.getName() + ", "
                + (targets == null ? "null" : targets.size() + " target(s)")
                + ") -> owned by " + phase);
    }

    /**
     * Runs a non-damaging skill's effect instead of doing nothing.
     *
     * <p><b>What this replaced.</b> Without this, {@code resolveHits} simply returns,
     * so a heal / shield / buff / control / summon skill is cast, costs its skill point, grants its
     * energy and changed nothing. The demo's "healing" only worked because {@code Main} had grown a
     * second, hand-rolled dispatch path of its own - the engine quietly depending on its caller.
     *
     * <p><b>Which effects are actually covered.</b> Only {@code Restore} and {@code Defence}, and only
     * for skills that have an entry in {@code data/skill_effects.json}. The table cannot be derived
     * from {@code skills.json} alone, so anything missing keeps the old behaviour <i>and</i> keeps the
     * diagnostic - {@link #logNotDispatched} names the phase that owns it. Treating "no entry" as
     * "nothing to do" silently is exactly the bug this distinction avoids, so the distinction is preserved.
     *
     * @param battle  the running battle
     * @param skill   the skill being cast (its identity keys the table)
     * @param user    the caster (the {@code healer_*} scales are theirs)
     * @param targets who the caller selected
     * @param effect  the parsed effect category, for the diagnostic
     */
    private static void dispatchNonDamaging(Battle battle, Skill skill, CanHit user,
                                            List<? extends CanHit> targets, SkillEffectType effect) {
        SkillEffectSpec spec = deliverableSpec(skill);
        if (spec == null || targets == null || targets.isEmpty()) {
            logNotDispatched(skill, user, effect, targets);
            return;
        }
        if ("Rules".equals(spec.getEffect())) {
            // The cast happens (its events fire, so the rule table does its work) and delivers nothing by itself.
            return;
        }
        SkillCategory category = skill.getData() == null ? null : skill.getData().getCategory();
        for (CanHit target : targets) {
            double amount = effectAmount(skill, spec, user, target);
            if ("Restore".equals(spec.getEffect())) {
                battle.heal(user, target, amount, category);
            } else {
                // `user` is the provider, so a Shield skill is boosted by ITS owner's "raise the shield amount provided" - the same
                // rule the SHIELD op follows (see Battle.grantShield).
                battle.grantShield(user, target, amount);
            }
        }
    }

    /**
     * Whether an entry mixes several things together so that its parameters cannot be summed.
     *
     * <p>Note: <b>This is an interim guard, not a design.</b> Some heal skills carry more than one effect
     * in the same parameter row, and the table - which is derived from the description's {@code #N}
     * placeholders - currently lists them all:
     *
     * <pre>
     * Natasha 1105 skill params [0.0, 0.048, 2, 0, 48] to 0% + 3 flat (the heal)
     *                                                          1% + 4 flat  (a heal-over-time)
     * </pre>
     *
     * <p>Summing those would heal for the direct amount <i>and</i> the per-turn amount at once - a
     * number that looks entirely plausible and is wrong. So anything with more than one percentage
     * term is refused and reported, exactly like an unsupported effect.
     *
     * <p>The real fix belongs in the generator: split the description at the clause that introduces
     * the per-turn part and emit only the <b>immediate</b> terms (with the rest stored separately for
     * the heal-over-time that does not exist yet). Until then, refusing is the honest answer - a
     * refused heal is visible, a wrong heal is not.
     */
    private static boolean isAmbiguous(SkillEffectSpec spec) {
        if (spec.getParams() == null) {
            return true;
        }
        int percents = 0;
        int flats = 0;
        for (SkillEffectSpec.Param param : spec.getParams()) {
            if ("percent".equals(param.getKind())) {
                percents++;
            } else {
                flats++;
            }
        }
        return percents != 1 || flats > 1;
    }


    /**
     * 「<b>该槽位的</b>伤害倍率提高 N%」: the ROW share of the slot is multiplied. Content files it with
     * {@code RAISE_SKILL_MULTIPLIER}; the enemy-count window is evaluated HERE, at pricing time, which is what makes the
     * tiered sentence (1401 Eidolon 6) follow the battlefield.
     *
     * <p>Why this cannot be a zone or a rule: the number belongs to the DATA row the cast reads, so the only place that
     * can apply it is the settlement itself. 1412's Eidolon 4 was first written as {@code BOOST_DAMAGE 2.4} and measured
     * 2.96 instead of 3.4 - the wrong zone (that one adds into the damage-boost chain) - which is the evidence for this
     * hook.
     */
    private static double rowMultiplier(Battle battle, Skill skill, CanHit user) {
        int livingEnemies = 0;
        for (CanHit enemy : battle.enemies()) {
            if (!enemy.isDeath()) {
                livingEnemies++;
            }
        }
        return user.skillMultiplier(skill, livingEnemies);
    }

    /**
     * Prices a share of a damaging row off the base its damage type actually uses.
     *
     * <p>Elation damage is {@code 欢愉基础值(等级) × 倍率：} attack power plays no part in it. The rule path states that
     * with {@code scale: elation_base}; a skill row whose {@code attack_type} is {@code ElationDamage} has no such
     * field to state it, so the row itself must be priced off the same level table. Reading its share off the
     * caster's ATK here would make the two Elation paths disagree (and let an ATK buff move damage the formula
     * bans). Readers: every {@code ElationDamage} skill row.
     */
    private static double rowBase(CanHit attacker, SkillData data, AttributeType baseAttribute, double share) {
        if (damageTypeOf(data) == DamageType.ELATION) {
            return TriggerMagnitudes.elationBaseOf(attacker, "the attacker of an Elation damage skill") * share;
        }
        return attacker.damageBase(baseAttribute) * share;
    }

    /**
     * Sums the terms of an effect: each parameter is either a percentage of {@link #scaleValue} or a
     * flat addition.
     *
     * <p>The row is chosen by the skill's <b>current level</b> - its own level from the character file plus this
     * battle's raises ({@code CanHit.skillLevel}) - never hardcoded to max level, and the same resolver the
     * damaging path and {@code TriggerInterpreter.multiplierOf} use.
     *
     * @throws IllegalStateException when the table names a parameter the skill row does not have,
     *                               which means the generated table and the data have drifted apart
     */
    private static double effectAmount(Skill skill, SkillEffectSpec spec, CanHit user, CanHit target) {
        List<List<Double>> levels = skill.getData().getSkills();
        int row = user.skillLevel(skill) - 1;
        if (row < 0 || row >= levels.size() || spec.getParams() == null) {
            return 0;
        }
        List<Double> params = levels.get(row);
        double scale = scaleValue(spec.getScale(), user, target);
        double total = 0;
        for (SkillEffectSpec.Param param : spec.getParams()) {
            if (param.getIndex() < 0 || param.getIndex() >= params.size()) {
                throw new IllegalStateException(
                        "skill_effects.json for cid " + skill.getCid() + " slot " + skill.getSkillSlot()
                                + " names parameter " + param.getIndex() + ", but the row has only "
                                + params.size() + " (source: " + spec.getSource() + ")");
            }
            double raw = params.get(param.getIndex());
            total += "percent".equals(param.getKind()) ? raw * scale : raw;
        }
        return total;
    }

    /**
     * The value a percentage term scales off.
     *
     * <p>{@code healer_*} is the caster's and {@code target_*} the recipient's. That distinction is the
     * whole reason the table has separate names for it: "of Natasha's Max HP" and "of their respective
     * Max HP" both read as "Max HP", and getting them backwards heals for a plausible-looking but
     * wrong number.
     *
     * @throws IllegalStateException on a scale this engine does not know, rather than quietly
     *                               returning 0 - the vocabulary is fixed by the generator, so an
     *                               unknown value means the engine is behind the data
     */
    private static double scaleValue(String scale, CanHit user, CanHit target) {
        if (scale == null) {
            return 0;
        }
        return switch (scale) {
            case "healer_max_hp" -> user.getMaxHp();
            case "target_max_hp" -> target.getMaxHp();
            case "atk" -> user.getAttribute(AttributeType.ATTACK).get();
            case "def" -> user.getAttribute(AttributeType.DEFENCE).get();
            case "target_missing_hp" -> Math.max(0, target.getMaxHp() - target.getCurrentHp());
            // flat-only effects have nothing to scale off
            case "base" -> 0;
            default -> throw new IllegalStateException(
                    "skill_effects.json uses an unknown scale '" + scale + "'");
        };
    }

    /**
     * Expands one skill activation into N hits and settles them (energy is not given here, see
     * {@link #execute}).
     *
     * @param hitTargets output parameter: the set actually hit
     */
    private static void resolveHits(Battle battle, Skill skill, CanHit user, List<? extends CanHit> targets,
                                    Set<CanHit> hitTargets) {
        SkillData data = skill.getData();
        SkillEffectType effect = data.getEffect();
        // The curated table may say this cast is delivered BY RULES (effect: Rules), even when the generated row calls
        // itself damaging: 1409's 忆灵技1 has a [share, clearPercent] row that is no ATK multiplier, and with the
        // memosprite's ATK = 0 the swing settled as a 1-point floor beside the rule's real damage.
        SkillEffectSpec curated = deliverableSpec(skill);
        if (curated != null && "Rules".equals(curated.getEffect())) {
            dispatchNonDamaging(battle, skill, user, targets, effect);
            return;
        }

        // 1) first decide whether it is a damaging skill: for shield/heal/buff skills the first param is not a damage multiplier
        if (!effect.isDamaging() || targets == null || targets.isEmpty()) {
            dispatchNonDamaging(battle, skill, user, targets, effect);
            return;
        }

        // 2) a damaging skill must have an element; a missing one is a data error - fail fast is
        // better than letting this hit silently vanish
        DamageElement element = data.getElement();
        if (element == null) {
            throw new IllegalStateException("Damaging skill without element: "
                    + data.getSkillType() + " (" + effect + ")");
        }

        // 3) then take the multiplier: empty params really do exist (cid 1001 slot 6 has param_list = [[]]).
        // A curated `param_slot` aliases an incomplete extracted row to another slot of the same character at this
        // cast's effective level (1507 slot9 -> slot2: official Skill21/Skill02 use identical damage hashes).
        com.laosun.aluminium.model.SkillEffectSpec rowSpec = com.laosun.aluminium.data.SkillEffects.forSkill(skill);
        SkillData calcData = data;
        if (rowSpec != null && rowSpec.getParamSlot() != null) {
            Skill source = skill.atSlot(rowSpec.getParamSlot(), user.skillLevel(skill));
            if (source == null || source.getData() == null || !source.getData().isLoaded()) {
                throw new IllegalStateException("skill_effects.json for " + data.getSkillType() + " slot "
                        + skill.getSkillSlot() + " aliases param_slot " + rowSpec.getParamSlot()
                        + ", which is not a loaded data slot of this character");
            }
            calcData = source.getData();
        }
        List<List<Double>> levels = calcData.getSkills();
        int index = user.skillLevel(skill) - 1;
        if (index < 0 || index >= levels.size()) {
            return;
        }
        List<Double> params = levels.get(index);
        if (params == null || params.isEmpty()) {
            return;
        }
        // Note: The description names the base: "DEF" -> DEF, "Max HP" -> Max HP, otherwise ATK. 18 documents scale a DAMAGE clause
        // off Max HP and 3 off DEF, and multiplying ATTACK for those dealt the wrong damage.
        AttributeType baseAttribute = calcData.damageBaseAttribute();
        // A row may state a share that GROWS with a resource: 11413/1's 「长夜月当前每有 #3 点【忆质】，则额外造成 #2%」,
        // which the game folds into the same six instances (the capture's one cast reads 0.09 where the row says 0.06).
        // Who DEALS this row's damage. A skill row may state that its damage is executed by the caster's summon (1413's
        // ultimate: 「使忆灵「长夜」对敌方全体造成等同于「长夜」200%生命上限的冰属性伤害」 - the ability's own AttackType is Ultra, so
        // the ROW is the ultimate's while the HIT is the servant's). Attribution matters: 「长夜造成的伤害提高 60%」 and the
        // 24% zone rider key off the attacker, and the recorded fight stamps these instances with the servant as attacker.
        CanHit attacker = user;
        if (rowSpec != null && "summon".equalsIgnoreCase(rowSpec.getExecutor())) {
            CanHit executedBy = battle.summonOf(user);
            // No summon on the field: the cast is DELEGATED (1415's ultimate activates another unit's ultimate) and such a
            // cast deals nothing of its own - a witness pins that. Falling back to the caster keeps that behaviour instead
            // of turning a delegated cast into an engine fault.
            attacker = executedBy == null ? user : executedBy;
        }
        // Note: The CENTRE column is normally the first cell, but a row may put a cost there (1407's Skill: "consumes #1% HP,
        // deals #2% of Max HP"), so the curated table may name it - the same override the neighbours got.
        int mainColumn = rowSpec != null && rowSpec.getMainParam() != null ? rowSpec.getMainParam() : 0;
        double rowShare = (params.get(mainColumn) + resourceShareOf(skill, user, params)) * rowMultiplier(battle, skill, user);
        double base = rowBase(attacker, data, baseAttribute, rowShare);
        // Note: A blast states TWO multipliers: the centre and the neighbours. 1008's ultimate row is
        // `[1.92, 0.96]`..`[3.2, 1.6]` - the second exactly half the first, matching "320%...and 160% to enemies adjacent to it".
        // Applying the centre value to the neighbours too would double the documented damage on every
        // blast skill in the corpus.
        // Note: Which cell prices the neighbours is normally the second one, but a row may interleave a non-damage number
        // (1212 Jingliu's Ultimate is `[3, 1, 1.5, 1]`: #2 is a stack count), so the curated table may name the column.
        // Measured 2026-11-09: without it the neighbours were charged 1.0 instead of 1.5 - a plausible wrong number.
        int adjacentColumn = rowSpec != null && rowSpec.getAdjacentParam() != null ? rowSpec.getAdjacentParam() : 1;
        double neighbourBase = params.size() > adjacentColumn
                ? rowBase(attacker, data, baseAttribute, params.get(adjacentColumn)) * rowMultiplier(battle, skill, user)
                : base;
        // A row may state its base as SEVERAL attribute-scaled terms («等同于刃 #2%攻击力+#4%生命上限»), each with its own column
        // for the centre and for the neighbours. `damageBaseAttribute()` names one attribute, so a two-term row could only be
        // settled by inventing a second instance - which would crit twice. The terms sum into ONE base, before settlement.
        if (rowSpec != null && rowSpec.getBaseTerms() != null && !rowSpec.getBaseTerms().isEmpty()) {
            double centreSum = 0;
            double neighbourSum = 0;
            for (var term : rowSpec.getBaseTerms()) {
                int centreColumn = term.getMain() == null ? 0 : term.getMain();
                int neighbourColumn = term.getAdjacent() == null ? centreColumn : term.getAdjacent();
                // A term is priced either by a PANEL attribute («#1% 攻击力») or by a RESOURCE the rules keep
                // («#5% 本场战斗中累计已损失生命值», 1205's ultimate): the second has no attribute to read.
                double termValue = term.getResource() != null && !term.getResource().isBlank()
                        ? attacker.getResources().value(term.getResource().trim())
                        : attacker.damageBase(AttributeType.fromString(term.getAttribute()));
                if (term.getCap() != null) {
                    // 「最多计算 #7% 击破特攻」: the attribute itself is clamped before it is multiplied.
                    termValue = Math.min(termValue, params.get(term.getCap()));
                }
                if (term.getMultiplyBy() != null && !term.getMultiplyBy().isBlank()) {
                    // 「0.60*欢愉度+50.00%攻击力」: the degree term is read as a RATIO but priced as a share of ATK.
                    termValue *= attacker.damageBase(AttributeType.fromString(term.getMultiplyBy().trim()));
                }
                centreSum += params.get(centreColumn) * termValue;
                neighbourSum += params.get(neighbourColumn) * termValue;
            }
            base = centreSum * rowMultiplier(battle, skill, user);
            neighbourBase = neighbourSum * rowMultiplier(battle, skill, user);
        }
        CanHit mainTarget = targets.getFirst();

        double totalDamage = 0;

        // A row may state its damage as MORE THAN ONE PART, each reaching its own target shape (「对指定敌方单体...
        // 随后对敌方全体...」). The parts settle in the order the description states them, so the single-target half
        // lands first. Without this branch a row whose `skill_effect` is AoEAttack settles one area hit and drops the
        // other half SILENTLY - the failure mode this project treats as the worst one (a plausible wrong number).
        // Reader: 1415 Cyrene (昔涟)'s enhanced basic 141508; see the field's own javadoc.
        List<SkillEffectSpec.DamagePart> parts = damagePartsOf(skill);
        if (!parts.isEmpty()) {
            totalDamage += settleParts(battle, calcData, skill, user, element, params, mainTarget, parts, hitTargets,
                    rowMultiplier(battle, skill, user), damageAsElationOf(skill));
            battle.fireAfterAttack(user, mainTarget, hitTargets, totalDamage, skill.getSkillSlot());
            return;
        }

        // A row whose share is a COUNT (「每持有 1 点【忆质】…」) prices each instance per point, and prices the main
        // target differently. Only the area shape is supported today; anything else is a data error rather than a
        // silent mis-reading.
        SkillEffectSpec.PerResourceShare perResource = perResourceShareOf(skill);
        if (perResource != null && effect != SkillEffectType.AOE_ATTACK) {
            throw new IllegalStateException("skill_effects.json's per_resource_share is only read for AoEAttack rows ("
                    + data.getSkillType() + " is " + effect + ")");
        }

        // An ElationDamage row reads its params as [hits, per-hit share, final split share] (readers 8009/8010
        // slot 20, whose text is "deal #1 instances of damage, each dealing #2% to a random single enemy ... The last deals #3% ..., divided evenly among all enemies").
        // Note: The row's own `skill_effect` is AoEAttack, so without this branch the leading 8 is read as a MULTIPLIER -- 800% damage
        // -- which is the mis-reading the CAST_SKILL comment names as the reason the Elation auto-casts stay registered.
        // The damage type and the Elation boost already follow the data, so only the row reading is new.
        // Note: `getSkillType()` hands back the DATA's own spelling, which for these rows is `ElationDamage`; the enum's name is
        // accepted too, so the branch does not depend on which of the two the loader kept (comparing a String
        // to the enum does not compile).
        String elationKind = data.getSkillType();
        if (elationKind != null && ("ElationDamage".equalsIgnoreCase(elationKind)
                || "ELATION_SKILL".equalsIgnoreCase(elationKind))) {
            int elationHits = (int) Math.round(params.getFirst());
            double perHit = params.size() > 1 ? params.get(1) : params.getFirst();
            double perHitBase = rowBase(attacker, data, baseAttribute, perHit);
            // The rule, applied here too: the row's stance value is the WHOLE skill's toughness reduction, so it is spread
            // evenly over the instances this row settles (the hits plus the one final split instance).
            double elationStance = data.stanceFor(true) / Math.max(1, elationHits + 1);
            for (int i = 0; i < elationHits; i++) {
                // "to a random single enemy": re-drawn every hit, so a target that dies mid-way is simply not drawn again.
                CanHit victim = battle.randomOpponent(user);
                if (victim == null) {
                    break;
                }
                // Note: a random hit is not the cast's DESIGNATED target, so `mainTarget` is false here even when the
                // draw happens to land on the aimed enemy - "指定敌方单体" names the choice, not the coincidence.
                totalDamage += hit(battle, data, attacker, element, perHitBase, victim, hitTargets, elationStance,
                        skill.getSkillSlot(), false);
            }
            if (params.size() > 2) {
                List<CanHit> everyone = battle.targetableEnemies();
                if (!everyone.isEmpty()) {
                    double share = rowBase(attacker, data, baseAttribute, params.get(2) / everyone.size());
                    for (CanHit victim : everyone) {
                        totalDamage += hit(battle, data, attacker, element, share, victim, hitTargets, elationStance,
                                skill.getSkillSlot(), victim == mainTarget);
                    }
                }
            }
            return;
        }

        switch (effect) {
            case SINGLE_ATTACK, MAZE_ATTACK -> {
                // A single-target skill may state its damage in SEGMENTS (「分裂比」): 1002 Dan Heng (丹恒)'s basic
                // attack is 2 instances (0.45 + 0.55) and his Skill is 4 (0.30 + 0.15 + 0.15 + 0.40). The fractions sum
                // to 1, so the total is unchanged; what changes is that each instance settles on its own - its own crit
                // roll, its own DEALING_DAMAGE / CRIT_DEALT / TAKING_HIT - which is what the game counts when a sentence
                // says 「战技造成的伤害触发暴击时」. The stance (toughness) is one number for the cast, so it is spread
                // over the instances the same way the bounce branch spreads it.
                List<Double> segments = segmentsOf(skill);
                double stance = data.getStanceList().single();
                if (segments.size() <= 1) {
                    totalDamage += hit(battle, data, attacker, element, base, mainTarget, hitTargets, stance,
                            skill.getSkillSlot(), true);
                } else {
                    double perInstanceStance = stance / segments.size();
                    for (Double ratio : segments) {
                        totalDamage += hit(battle, data, attacker, element, base * ratio, mainTarget, hitTargets,
                                perInstanceStance, skill.getSkillSlot(), true);
                    }
                }
            }

            case AOE_ATTACK -> {
                double stance = data.stanceFor(true);
                List<Double> aoeSegments = segmentsOf(skill);
                for (CanHit target : battle.targetableEnemies()) {
                    // 「当前每持有 1 点【忆质】对主目标造成 #1%、对其他敌方目标造成 #2%」: the share is a COUNT times a
                    // per-point parameter, and the main target is priced differently from the rest. Both live in the
                    // row, so nothing here is a second copy of the numbers.
                    double instanceBase = perResource == null
                            ? base
                            : perResourceBase(user, baseAttribute, params, perResource, target == mainTarget);
                    if (aoeSegments.size() <= 1) {
                        totalDamage += hit(battle, data, attacker, element, instanceBase, target, hitTargets, stance,
                                skill.getSkillSlot(), target == mainTarget);
                    } else {
                        // 「对敌方全体造成三次伤害，每次为原倍率的 30%/30%/40%」: the segments apply to EVERY
                        // target, and the cast's toughness is split between them by the same shares (the capture
                        // of 151508's 60-point weak hit reads 18 + 18 + 24).
                        for (Double ratio : aoeSegments) {
                            totalDamage += hit(battle, data, attacker, element, instanceBase * ratio, target,
                                    hitTargets, stance * ratio, skill.getSkillSlot(), target == mainTarget);
                        }
                    }
                }
            }

            case BLAST -> {
                List<CanHit> alive = battle.targetableEnemies();
                int center = alive.indexOf(mainTarget);      // position order = battle.enemies() order
                double centreStance = data.stanceFor(true);
                double neighbourStance = data.stanceFor(false);
                List<Double> blastSegments = segmentsOf(skill);
                if (center < 0) {
                    totalDamage += blastHits(battle, data, attacker, element, base, mainTarget, hitTargets,
                            centreStance, skill, true, blastSegments);
                } else {
                    // 「对指定敌方单体…同时对其相邻目标…」: the centre IS the designated target, the neighbours are not -
                    // the one fact that lets a per-instance clause name the centre alone (1205's Eidolon 1).
                    totalDamage += blastHits(battle, data, attacker, element, base, alive.get(center), hitTargets,
                            centreStance, skill, true, blastSegments);
                    if (center > 0) {
                        totalDamage += blastHits(battle, data, attacker, element, neighbourBase, alive.get(center - 1),
                                hitTargets, neighbourStance, skill, false, blastSegments);
                    }
                    if (center < alive.size() - 1) {
                        totalDamage += blastHits(battle, data, attacker, element, neighbourBase, alive.get(center + 1),
                                hitTargets, neighbourStance, skill, false, blastSegments);
                    }
                }
            }

            case BOUNCE -> {
                // Note: Bounce rows disagree on layout (measured): 1009 `[0.25]` (count in prose), 1108 `[4, 0.28]`
                // (count first), 1004 `[0.36, 0.65, 0.1, 2]` (count last). Reading a fixed index makes shipped Welt compute
                // `(int) 0.65` = 0 hits, i.e. no damage at all - so both numbers now come from the description's placeholders.
                Double bounceShare = data.bounceDamageShare(user.skillLevel(skill));
                double bounceBase = bounceShare == null
                        ? base
                        : rowBase(attacker, data, baseAttribute, bounceShare);
                Integer additional = data.bounceAdditionalHits(bounceShare, user.skillLevel(skill));
                int hits = (additional == null ? 0 : additional) + 1;
                // plus whatever a rule has granted this slot, counting only the clauses whose enemy-count window holds now.
                hits += user.skillHitBonus(skill.getSkillSlot(), battle.targetableEnemies().size());
                // The rule for a bounce: `single` is the total toughness reduction of the whole skill,
                // so it MUST be spread evenly over the hits; otherwise more hits means more reduction
                double perHitStance = data.stanceFor(true) / Math.max(1, hits);
                for (int i = 0; i < hits; i++) {
                    // re-fetch the living targets for each hit: if one is killed mid-way, switch
                    // target instead of wasting hits on a corpse
                    List<CanHit> alive = battle.targetableEnemies();
                    if (alive.isEmpty()) {
                        break;                                     // all dead to the remaining hits are forfeited
                    }
                    totalDamage += hit(battle, data, attacker, element, bounceBase,
                            alive.get(battle.getRng().nextInt(alive.size())), hitTargets, perHitStance, skill.getSkillSlot(), false);
                }
            }

            default -> {
            }
        }

        // The attack-level event. Single implementation lives on Battle, because a summon's attack
        // (EnemySkill) is an attack too and must raise the same notification -- see Battle.fireAfterAttack for
        // which attacks qualify and why derived hits deliberately do not.
        // Note: The SLOT rides along, so a rule can gate on 「施放【支柱•死星天裁】的攻击后」 (1408's Eidolon 6). It is the
        // same number every other cast event reports as `from_skill_id`.
        battle.fireAfterAttack(user, mainTarget, hitTargets, totalDamage, skill.getSkillSlot());
    }

    /**
     * One BLAST target's share of a cast: every ratio is one instance of that target's own base and stance.
     *
     * <p>A capture of 1514's 151402 reads 0.1 x4 + 0.6 on the centre (base 4.0 -> 0.4x4 + 2.4) and on the
     * neighbours (base 2.4 -> 0.24x4 + 1.44), with the 60/30 toughness split in the same proportions. With no
     * segments the list is {@code [1.0]} and this is the one call the old path made.
     */
    private static double blastHits(Battle battle, SkillData data, CanHit attacker, DamageElement element,
                                    double base, CanHit target, Set<CanHit> hitTargets, double stance,
                                    Skill skill, boolean mainTarget, List<Double> segments) {
        double total = 0;
        if (segments.size() <= 1) {
            return hit(battle, data, attacker, element, base, target, hitTargets, stance, skill.getSkillSlot(),
                    mainTarget);
        }
        for (Double ratio : segments) {
            total += hit(battle, data, attacker, element, base * ratio, target, hitTargets, stance * ratio,
                    skill.getSkillSlot(), mainTarget);
        }
        return total;
    }

    /**
     * The part of a row's share that a resource adds, or {@code 0} when the row states none.
     *
     * <p>The shape is data ({@code skill_effects.json}'s {@code resource_share}): 「每有 #3 点【忆质】，则额外造成 #2%」
     * is {@code (resource / #3) x #2}, added <b>into the same instances</b> — it is not extra hits, which is what the
     * capture shows (one cast, six instances, share 0.09 instead of the row's 0.06).
     *
     * <p><b>Whose resource.</b> The sentence says 「长夜月当前每有…」 - the <b>summoner's</b>, and the caster here is the
     * memosprite. Same rule as {@link CanHit#damageBase}: the servant fights with its master's sheet.
     *
     * <p>A resource that is not registered yet counts as 0 rather than throwing: the table may declare the reader before
     * any rule grants the resource.
     */
    private static double resourceShareOf(Skill skill, CanHit user, List<Double> params) {
        SkillEffectSpec spec = SkillEffects.forSkill(skill);
        SkillEffectSpec.ResourceShare shape = spec == null ? null : spec.getResourceShare();
        if (shape == null || shape.getResource() == null) {
            return 0;
        }
        if (shape.getStepParam() < 0 || shape.getStepParam() >= params.size()) {
            throw new IllegalStateException("skill_effects.json's resource_share for " + skill.getCid() + "/"
                    + skill.getSkillSlot() + " points at parameter #" + (shape.getStepParam() + 1)
                    + ", but the row has " + params.size());
        }
        if (shape.getShareParam() < 0 || shape.getShareParam() >= params.size()) {
            throw new IllegalStateException("skill_effects.json's resource_share for " + skill.getCid() + "/"
                    + skill.getSkillSlot() + " points at parameter #" + (shape.getShareParam() + 1)
                    + ", but the row has " + params.size());
        }
        double step = params.get(shape.getStepParam());
        if (step <= 0) {
            throw new IllegalStateException("skill_effects.json's resource_share for " + skill.getCid() + "/"
                    + skill.getSkillSlot() + " divides by parameter #" + (shape.getStepParam() + 1) + " = " + step);
        }
        return resourceHeld(user, shape.getResource()) / step * params.get(shape.getShareParam());
    }

    /**
     * The "per point of a resource" share the row declares, or {@code null}.
     */
    private static SkillEffectSpec.PerResourceShare perResourceShareOf(Skill skill) {
        SkillEffectSpec spec = SkillEffects.forSkill(skill);
        return spec == null ? null : spec.getPerResourceShare();
    }

    /**
     * The damage one instance of a "per point of a resource" row carries: {@code share x held x the owning attribute}.
     *
     * <p>Reader: 11413/7, 「迷梦，流失，如露」 - 「当前每持有 1 点【忆质】对主目标造成 #1% 生命上限的冰伤，对其他敌方目标造成
     * #2%」. The recorded fight's cast reads 3.0 on the main and 1.5 on the other target, i.e. {@code 0.06 x 50} and
     * {@code 0.03 x 50} at the Lv1 row: <b>fifty points</b>, and the 2:1 split is #1:#2.
     *
     * @param mainTarget whether this instance hits the skill's aimed target (the one priced at {@code main_param})
     */
    private static double perResourceBase(CanHit user, AttributeType baseAttribute, List<Double> params,
                                          SkillEffectSpec.PerResourceShare shape, boolean mainTarget) {
        int index = mainTarget ? shape.getMainParam() : shape.getOtherParam();
        if (index < 0 || index >= params.size()) {
            throw new IllegalStateException("skill_effects.json's per_resource_share points at parameter #"
                    + (index + 1) + ", but the row has " + params.size());
        }
        return user.damageBase(baseAttribute) * resourceHeld(user, shape.getResource()) * params.get(index);
    }

    /**
     * How many points of {@code id} the unit's <b>master</b> holds - a memosprite's rows say 「长夜月当前每有…」, so the
     * counter lives on the summoner (same rule as {@link CanHit#damageBase}). Unregistered reads as 0.
     */
    private static int resourceHeld(CanHit user, String id) {
        CanHit holder = user instanceof com.laosun.aluminium.entity.Summon summon && summon.getMaster() != null
                ? summon.getMaster()
                : user;
        return holder.getResources().get(id) == null ? 0 : holder.getResources().get(id).value();
    }

    /**
     * The damage parts the skill's row states, or an empty list when it states the ordinary single shape.
     *
     * <p>Note: The table is {@code data/skill_effects.json} (the same hand-maintained table that carries
     * {@code segments}), keyed by {@code (cid, slot)} - the replacement skill {@code REPLACE_SKILL} installs keeps
     * both keys, so an enhanced attack finds its own entry.
     */
    private static List<SkillEffectSpec.DamagePart> damagePartsOf(Skill skill) {
        SkillEffectSpec spec = SkillEffects.forSkill(skill);
        List<SkillEffectSpec.DamagePart> parts = spec == null ? null : spec.getDamageParts();
        return parts == null ? List.of() : parts;
    }

    /**
     * Whether this curated row keeps its multiplier row but settles the instances as Elation damage.
     */
    private static boolean damageAsElationOf(Skill skill) {
        SkillEffectSpec spec = SkillEffects.forSkill(skill);
        return spec != null && Boolean.TRUE.equals(spec.getDamageAsElation());
    }

    /**
     * Settles a multi-part row: each part takes its <b>own</b> parameter from the same level row and reaches the shape
     * it names, in the order the description states them.
     *
     * <p>Each part's toughness comes from the column its own shape reads (single-target {@code single}, area
     * {@code all}) - the same mapping {@link SkillData#stanceFor(boolean)} applies to every single-shape skill, so the
     * two readings cannot drift.
     *
     * @return the damage the parts settled, for the attack summary
     */
    private static double settleParts(Battle battle, SkillData data, Skill skill, CanHit user, DamageElement element,
                                      List<Double> params, CanHit mainTarget,
                                      List<SkillEffectSpec.DamagePart> parts, Set<CanHit> hitTargets, double rowMultiplier,
                                      boolean asElation) {
        AttributeType baseAttribute = data.damageBaseAttribute();
        double total = 0;
        for (SkillEffectSpec.DamagePart part : parts) {
            int index = part.getIndex();
            if (index < 0 || index >= params.size()) {
                throw new IllegalStateException("skill_effects.json's damage part for " + data.getSkillType()
                        + " points at parameter #" + (index + 1) + ", but the row has " + params.size()
                        + " - a part's share must exist in the row it is read from");
            }
            SkillEffectType shape = SkillEffectType.fromString(part.getShape());
            if (shape == null) {
                throw new IllegalStateException("skill_effects.json's damage part names the unknown shape '"
                        + part.getShape() + "'");
            }
            double partBase = rowBase(user, data, baseAttribute, params.get(index)) * rowMultiplier;
            // A part may be dealt in SEVERAL instances of its own share (1415's enhanced basic splits its area half 30/70):
            // each ratio is one instance reaching the same shape, and the part's toughness is spread over them, so the bar
            // moves by the column's value in total rather than once per instance.
            List<Double> ratios = part.getRatios() == null || part.getRatios().isEmpty()
                    ? List.of(1.0) : part.getRatios();
            // 「每段…20%」: the OTHER way to reach several instances - the cell is the PER-HIT percentage and the part
            // settles it `times` times at FULL value (1111's enhanced basic: three of cell 0, then one of cell 1).
            // `ratios` cannot say this: those pieces add up to one cell, while this repeats the whole cell.
            int times = part.getTimes() == null ? 1 : part.getTimes();
            // 「当场上敌方目标数量等于…时，终结技的弹射次数增加 1/2/4 次」: a part may take the combatant's hit bonus,
            // and the window is judged HERE - at cast time, against the battlefield as it stands. Opt-in per part: the
            // sentence raises the bounce half, not the area half that opens the same cast.
            if (Boolean.TRUE.equals(part.getBonusHits())) {
                times += user.skillHitBonus(skill.getSkillSlot(), battle.targetableEnemies().size());
            }
            if (times < 1) {
                throw new IllegalStateException("skill_effects.json's damage part for " + data.getSkillType()
                        + " states times = " + times + ", which settles nothing - a part with no instance is a typo, "
                        + "not a zero-damage half");
            }
            int instances = ratios.size() * times;
            switch (shape) {
                case SINGLE_ATTACK -> {
                    for (int repetition = 0; repetition < times; repetition++) {
                        for (Double ratio : ratios) {
                            total += hit(battle, data, user, element, partBase * ratio, mainTarget, hitTargets,
                                    data.getStanceList().single() / instances, skill.getSkillSlot(), true,
                                    asElation ? DamageType.ELATION : null);
                        }
                    }
                }
                case AOE_ATTACK -> {
                    double stance = data.stanceFor(true) / instances;   // an area hit's per-victim column
                    List<CanHit> victims = battle.targetableEnemies();
                    double splitDivisor = Boolean.TRUE.equals(part.getSplit())
                            ? Math.max(1, victims.size()) : 1.0;
                    for (int repetition = 0; repetition < times; repetition++) {
                        for (Double ratio : ratios) {
                            for (CanHit target : victims) {
                                total += hit(battle, data, user, element, partBase * ratio / splitDivisor, target, hitTargets, stance,
                                        skill.getSkillSlot(), target == mainTarget,
                                        asElation ? DamageType.ELATION : null);
                            }
                        }
                    }
                }
                // 「随后造成 5 次伤害，每次伤害对敌方随机单体造成…」 (1505's Ultimate): a part that re-draws its victim
                // per instance. The other two shapes reach a FIXED set (the main target, or every enemy), so a sentence
                // whose second half picks a random one had no part shape at all - the row's own `skill_effect` is
                // AoEAttack, so without this the whole second half settled nothing (measured: 3 instances for a
                // three-enemy cast, one per enemy, where the document says one per enemy PLUS five).
                case BOUNCE -> {
                    // Each instance is a single-target hit, so the toughness comes from the `single` column, not the
                    // area one the whole row is read with (`stanceFor(true)`). The drawn victim is NOT the cast's
                    // designated target, so `mainTarget` is false even when the draw lands on it - the same reading the
                    // ElationDamage branch states for its own random hits.
                    // Like the ordinary BOUNCE branch above, the `single` column is the WHOLE skill's toughness
                    // reduction; each instance gets its equal share. Without dividing by instances a 100-hit curated
                    // bounce applied 30 toughness on every hit (3000 instead of30; measured in 1506 enhanced basic).
                    double stance = data.getStanceList().single() / instances;
                    for (int repetition = 0; repetition < times; repetition++) {
                        for (Double ratio : ratios) {
                            CanHit victim = battle.randomOpponent(user);
                            if (victim == null) {
                                break;                          // nobody left to draw: the remaining instances are forfeit
                            }
                            total += hit(battle, data, user, element, partBase * ratio, victim, hitTargets, stance,
                                    skill.getSkillSlot(), false, asElation ? DamageType.ELATION : null);
                        }
                    }
                }
                default -> throw new IllegalStateException("skill_effects.json's damage part shape '" + shape
                        + "' is not one this reading supports (SingleAttack / AoEAttack / Bounce)");
            }
        }
        return total;
    }

    /**
     * The damage segments a skill states, as fractions of its own multiplier row - {@code [1.0]} when it states none.
     *
     * <p>Note: The list comes from {@code data/skill_effects.json} (see
     * {@link com.laosun.aluminium.model.SkillEffectSpec#getSegments()}), which is the same generated table that says how
     * to read a non-damaging skill. A skill with no entry keeps the single-instance shape - that is the answer for every
     * row whose segment table has not been derived, and it is what the engine did before the field existed.
     */
    private static List<Double> segmentsOf(Skill skill) {
        com.laosun.aluminium.model.SkillEffectSpec spec =
                com.laosun.aluminium.data.SkillEffects.forSkill(skill);
        List<Double> segments = spec == null ? null : spec.getSegments();
        if (segments == null || segments.size() <= 1) {
            return List.of(1.0);
        }
        return segments;
    }

    /**
     * The dispatch-table entry a <b>non-damaging</b> cast can really execute, or {@code null}.
     *
     * <p>Factored out of {@link #dispatchNonDamaging} so that a caller which has to decide <i>before</i> the cast
     * whether it will do anything can ask the same question - {@code CAST_SKILL} refuses loudly when the answer is
     * "nothing", instead of commanding a cast that silently does nothing.
     */
    static SkillEffectSpec deliverableSpec(Skill skill) {
        SkillEffectSpec spec = SkillEffects.forSkill(skill);
        // A third shape: "surprise attack" commands a copy of 1412's SKILL, which is a BUFF -- its work is done by the
        // rule table (`skill_grants_military_merit` on SKILL_CAST), so there is no amount to restore or shield. `Rules` says
        // exactly that, and it has no parameter row to be ambiguous about.
        boolean supported = spec != null
                && ("Restore".equals(spec.getEffect()) || "Defence".equals(spec.getEffect())
                || "Rules".equals(spec.getEffect()))
                && ("Rules".equals(spec.getEffect()) || !isAmbiguous(spec));
        return supported ? spec : null;
    }

    /**
     * Can this skill be delivered at all - as a swing, or as the one non-damaging shape the engine knows
     * ({@code Restore} / {@code Defence} with a clean parameter row)?
     *
     * <p>Its reader is {@code CAST_SKILL}: "make it cast 1 time immediately ..." is a promise that something happens, and a rule
     * pointing at a skill the engine has no definition for would keep that promise by doing nothing. 1414's own
     * skill is a {@code Defence} (a shield) and was refused by the earlier "must be damaging" guardrail; 1303's and
     * 1412's are {@code Support} buffs with no {@code skill_effects.json} entry, and are still refused - loudly.
     */
    public static boolean canDeliver(Skill skill) {
        if (skill == null || skill.getData() == null) {
            return false;
        }
        return skill.getData().getEffect().isDamaging() || deliverableSpec(skill) != null;
    }

    /*
     * Settles one hit, reduces toughness and accumulates it into the attack summary.
     *
     * <p>Toughness reduction follows the "two chains share one nominal value" convention:
     * {@link Battle#reduceToughness} hands back both the amount actually reduced and the excess, and
     * the latter turns into one instance of super break damage when the caster carries
     * {@link SuperBreakBuff}.
     *
     * @param stanceDamage the toughness points this hit should reduce (already computed by the caller
     *                     according to the skill shape and hit count: AOE uses {@code all}, BLAST's
     *                     center uses {@code single} / its neighbours {@code spread}, BOUNCE spreads
     *                     the total evenly over the hits)
     * @param mainTarget whether this instance lands on the designated target of the cast (a Blast's
     *                   centre, a single-target cast's target, the aimed slot of an area cast); the
     *                   instance carries it so a per-instance clause can name the centre alone
     * @return the settled damage of this hit (0 if the target was dead / invulnerable)
     */

    /**
     * Which {@link DamageType} a cast produces, read from the parsed skill data.
     *
     * <p>The only distinction today is Elation: the data spells it {@code ElationDamage} on the attack type, and
     * {@link SkillCategory} has parsed that value since the type table was written -- so a skill the game calls Elation damage
     * settles as {@link DamageType#ELATION}. Everything else stays NORMAL, exactly as before.
     * Note: Its boost is folded into the base (the type is deliberately not boostable).
     */
    public static DamageType damageTypeOf(SkillData data) {
        if (data != null && data.getCategory() == SkillCategory.ELATION_DAMAGE) {
            return DamageType.ELATION;
        }
        return DamageType.NORMAL;
    }

    private static double hit(Battle battle, SkillData data, CanHit user, DamageElement element, double base,
                              CanHit target, Set<CanHit> hitTargets, double stanceDamage, int skillKey,
                              boolean mainTarget) {
        return hit(battle, data, user, element, base, target, hitTargets, stanceDamage, skillKey, mainTarget, null);
    }

    private static double hit(Battle battle, SkillData data, CanHit user, DamageElement element, double base,
                              CanHit target, Set<CanHit> hitTargets, double stanceDamage, int skillKey,
                              boolean mainTarget, DamageType typeOverride) {
        if (target == null || target.isDeath()) {
            return 0;
        }
        hitTargets.add(target);                      // the fact of hitting (including targets that die afterwards) - "each time 1 target is attacked"
        // The cast's own category rides along: it is what `Battle.assemble` reads to apply a scoped
        // DMG boost ("damage dealt by basic attacks/Skills/Ultimates is raised by X%"), which the damage *type* cannot express -- every
        // in-battle cast produces DamageType.NORMAL. `data` is null for a hand-made or placeholder skill, and
        // then the instance has no scoped boost rather than a guessed one.
        // The DAMAGE TYPE follows the data (readers: the nine `ElationDamage` skills -- 1501/1502/1505/1506/
        // 8009/8010/1513, four of them already shipped and otherwise settling their Elation damage as NORMAL).
        // The Elation damage boost is folded into the BASE. `DamageType.ELATION` is deliberately
        // NOT boostable -- the ordinary DMG-boost zone must not touch it -- so its own zone cannot ride `addBoost`, which is
        // gated on `isBoostable()`. Measured: with `ELATION_DAMAGE_BOOST` at 0.8 the instance would still read
        // x1.0. Super break folds `SUPER_BREAK_BOOST` into its base the same way, for the same reason.
        DamageType damageType = typeOverride == null ? damageTypeOf(data) : typeOverride;
        // 「我方角色施放终结技造成伤害时，被视为发动了追加攻击」 (1507's Eidolon 2). The instance keeps its CAST CATEGORY
        // (so the ultimate's own scoped boost still applies) and still counts as an attack; only its damage TYPE is
        // reclassified, because that is where the engine keeps "is this a follow-up": `FOLLOW_UP_DAMAGE_BOOST` is gated
        // on ADDITIONAL/TALENT in `BattleDamage`. Content applies the marker at battle start, since the clause is
        // Eidolon-gated and a skill row cannot say that.
        if (damageType == DamageType.NORMAL && data != null && data.getCategory() == SkillCategory.ULTRA
                && user.getBuffManager().hasState(Battle.ULTIMATE_COUNTS_AS_FOLLOW_UP_STATE)) {
            damageType = DamageType.ADDITIONAL;
        }
        boolean commandedFollowUp = damageType == DamageType.NORMAL && user.inCommandedFollowUp();
        if (commandedFollowUp) {
            damageType = DamageType.ADDITIONAL;
        }
        // 「施放欢愉技造成伤害时，被视为发动了追加攻击」 (1513's solo-Elation trace). The Elation TYPE cannot be
        // rewritten to ADDITIONAL (its base fold and unboostable zones are gated on ELATION), so the instance carries a
        // classification beside the type and announces the same FOLLOW_UP event after it settles.
        boolean elationFollowUp = damageType == DamageType.ELATION
                && user.getBuffManager().hasState(Battle.ELATION_COUNTS_AS_FOLLOW_UP_STATE);
        double settledBase = damageType == DamageType.ELATION
                ? base * (1 + user.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_BOOST).get()) * (1 + user.getAttribute(com.laosun.aluminium.enums.AttributeType.ELATION_DAMAGE_AMP).get()) * battle.elationLaughMultiplier(user)
                : base;
        if (damageType == DamageType.ELATION && data != null
                && data.getCategory() == SkillCategory.ELATION_DAMAGE) {
            // A scope narrower than Elation damage itself: 1502 E4 says an ally's ELATION SKILL (not every Elation
            // instance, and not the other side's) is 150% of its original value. Ordinary boost/base-multi zones skip
            // ELATION by design, so this final factor is read here, where both the type and cast category are known.
            settledBase *= 1 + user.getAttribute(
                    com.laosun.aluminium.enums.AttributeType.ELATION_SKILL_DAMAGE_BOOST).get();
        }
        if (typeOverride == DamageType.ELATION) {
            // A Normal-category row explicitly converted to Elation: only its own stated multiplicative effects use
            // this channel (1506 hidden-score ramp). Keep it separate from native Elation-skill boosts.
            settledBase *= 1 + user.getAttribute(
                    com.laosun.aluminium.enums.AttributeType.ELATION_CONVERTED_DAMAGE_BOOST).get();
        }
        Damage damage = new Damage(user, target, element, damageType, settledBase,
                data == null ? SkillCategory.UNSPECIFIED : data.getCategory());
        if (elationFollowUp) {
            damage.markAsFollowUp();
        }
        // Note: Which skill caused it: DEALING_DAMAGE is where a target-bearing clause can ask, and this is the
        // only place that knows -- the caller holds the Skill, the instance carries the answer.
        damage.setSkillKey(skillKey);
        // The attack's hit set rides the instance, like skillKey and stance:
        // a `DEALING_DAMAGE` rule is handed this damage, so "a random one of the enemies HIT" can read it.
        // Note: MEASURED SEMANTICS: the set is snapshotted here, so a PER-HIT reader sees "so far" while a
        // CAST-LEVEL reader ("after the wearer casts a basic attack or skill", firing after settlement) sees all.
        damage.setHitTargets(hitTargets);
        // Note: The intended toughness reduction rides on the instance: a `DEALING_DAMAGE` rule is handed this
        // damage, and "this damage's toughness reduction value" has to be readable there -- 1321/8006's super-break clauses are exactly that.
        // Note: Set BEFORE the settlement below: `DEALING_DAMAGE` is fired from inside `battle.applyDamage`.
        damage.setStance(stanceDamage);
        // 「本次攻击中，削减的韧性越多，造成的伤害越高」 (1214 Xueyi's Ultimate): DEALING_DAMAGE is fired before the
        // stance is taken off, so record what this hit will really reduce (weakness/efficiency/remaining-bar capped).
        if (stanceDamage > 0 && damage.isCountsAsAttack() && target instanceof Enemy enemy
                && !enemy.isBroken() && enemy.hasToughnessBar()) {
            boolean ignoreWeakness = user.ignoresWeaknessThisCast();
            if (ignoreWeakness || enemy.isWeakTo(element)) {
                double effective = stanceDamage * (1 + user.getBuffManager().toughnessBoost());
                damage.setPlannedStance(Math.min(enemy.getStance(), effective));
            }
        }
        // 「对指定敌方单体」/「对其相邻目标」: the one fact that separates a Blast's centre from its neighbours on the
        // instance a DEALING_DAMAGE rule is handed (1205's Eidolon 1). Set here because the shape logic lives here.
        damage.setMainTarget(mainTarget);
        // Its positive sibling: a BLAST neighbour only (not an area cast's other victims / a bounce victim).
        // Reader: 1008 Arlan's Eidolon 6 「对相邻目标的伤害倍率提高到与主目标相同」.
        damage.setAdjacentTarget(data != null && data.getEffect() == SkillEffectType.BLAST && !mainTarget);
        // Which SEGMENT of this cast it is: 「终结技首段」/「从第 4 段起」 need the ordinal, and the settlement loop is the only
        // place that knows it. `hit_count` cannot stand in - that counts TARGETS, not hits.
        damage.setHitIndex(battle.nextHitIndex());
        double settled = battle.applyDamage(target, damage);
        settled += applyStanceDamage(battle, user, element, damage, target, stanceDamage);
        if (elationFollowUp || commandedFollowUp) {
            battle.fireFollowUp(user, target, settled);
        }
        return settled;
    }

    /**
     * Toughness reduction + super break: only damage that "counts as one attack"
     * reduces toughness.
     *
     * <p>Measured against the data (a full tally of {@code skills.json}): single-target/technique/bounce
     * use {@code single} (30 = 1 unit, 60 = 2, 90 = 3), AOE uses {@code all}, and blast uses
     * {@code single} (center) + {@code spread} (neighbours) - example: Himeko (姬子)'s skill =
     * {@code 60/0/30}. For a bounce, {@code single} is the total for the whole skill and is
     * spread evenly over the hits.
     *
     * @param stanceDamage the points this hit actually reduces (0 = this shape does not reduce toughness)
     * @return the damage additionally settled by this hit (break damage + super break damage;
     * 0 = neither). They are settled inside {@code Battle.reduceToughness} / in
     * {@link #applySuperBreak}, so they must be accumulated via the return value into this
     * attack's total - otherwise {@code AttackEvent.totalDamage} would miss the entire break
     * chain.
     * <p>Both of these are derived hits (already marked {@code notCountsAsAttack()}): they
     * do not grant energy to the defender (one attack action grants energy only once, handled
     * by the main hit), but a kill still grants energy to the attacker
     */
    private static double applyStanceDamage(Battle battle, CanHit user, DamageElement element,
                                            Damage damage, CanHit target, double stanceDamage) {
        if (stanceDamage <= 0 || !damage.isCountsAsAttack() || !(target instanceof Enemy enemy)) {
            return 0;                                // additional damage / true damage does not reduce toughness
        }
        // "raise this attack's toughness reduction value by 100%": the reduction this instance causes is multiplied by the attacker's
        // toughness boosts -- read HERE, the one place that turns a nominal reduction into a settled one, and NOT inside
        // Battle.reduceToughness (which enemy skills and the demo script also call).
        double effectiveStance = stanceDamage * (1 + user.getBuffManager().toughnessBoost());
        // The instance is passed on: a weakness break caused by THIS cast has to be attributable to it
        // ("when casting the Skill ... causes a weakness break"), and damage is the only thing carrying the cast's category.
        // "本次攻击无视弱点属性削减敌方的韧性" (1214 Ultimate): the cast carries the flag, and the gate is lifted for it.
        boolean ignoreWeakness = user.ignoresWeaknessThisCast();
        if (ignoreWeakness) {
            user.consumeIgnoreWeaknessCast();
        }
        Battle.StanceResult stance = battle.reduceToughness(user, enemy, element, effectiveStance,
                damage.getCastCategory(), ignoreWeakness);
        return stance.breakDamage()
                + applySuperBreak(battle, user, enemy, element, stance.superBreakStance(), damage.getCastCategory());
    }

    /**
     * Super break: converts "the part of the toughness-reduction value that cannot go into
     * the toughness bar" into one instance of {@link DamageType#SUPER_BREAK} damage.
     *
     * <p>There are only two trigger conditions: the caster carries {@link SuperBreakBuff} (a pure
     * marker), and {@code superBreakStance > 0} (the enemy was already broken, or this hit breaks it).
     *
     * <p>Note that {@code superBreakStance} is the excess and not the whole toughness-reduction
     * value: in the hit that breaks the toughness, the first half of the reduction was already used
     * for the break ({@link BreakDamageCalculator}), so only the excess half may be used here;
     * otherwise the same nominal toughness-reduction value would be spent twice.
     *
     * @param superBreakStance the part of the toughness-reduction value that exceeds the remaining toughness
     * @return the super break damage settled by this hit (0 = not triggered)
     */
    private static double applySuperBreak(Battle battle, CanHit user, Enemy enemy, DamageElement element,
                                          double superBreakStance, com.laosun.aluminium.enums.SkillCategory cast) {
        if (superBreakStance <= 0 || !user.getBuffManager().hasBuff(SuperBreakBuff.class)) {
            return 0;
        }
        Damage superBreak = BreakDamageCalculator.buildSuperBreak(user, enemy, element, superBreakStance);
        // Same reason as the break damage in `Battle.reduceToughness`: the instance keeps its own category (break damage is
        // not the cast's multiplier, so the scoped boost and ADD_DAMAGE must leave it alone), and the cast that produced it
        // rides along for the kill-side events - `Battle.castOf` is what reads it.
        superBreak.setCausedByCast(cast);
        return battle.applyDamage(enemy, superBreak);
    }
}
