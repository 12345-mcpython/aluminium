package com.laosun.aluminium.battle;

import com.laosun.aluminium.energy.EnergyGain;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.enums.SkillType;
import com.laosun.aluminium.skill.Skill;

import java.util.List;

/**
 * The ultimate's gate, cost, cast and settlement.
 *
 * <p><b>Why this is separate.</b> "Can this unit cast its ultimate" and "what does casting it cost and
 * credit" are one subject, and both are read/written from places that have nothing else to do with the
 * turn loop. Keeping them next to the turn code made the gate look like a turn rule; the ordering
 * (zero the bar, settle the body, then credit the cast's own gain) lives here once.
 */
public final class UltimateService {

    private final Battle battle;
    private double lastEnergySpent;

    /**
     * @param battle the battle whose unit casts
     */
    public UltimateService(Battle battle) {
        this.battle = battle;
    }

    /**
     * Whether this unit can cast its ultimate right now.
     *
     * @param user the unit
     * @return whether the gate is open
     */
    public boolean isReady(CanHit user) {
        if (user == null) {
            return false;
        }
        if (user.getBuffManager().hasState(Battle.ULTIMATE_ACTIVATED_STATE)) {
            return true;
        }
        return user.getEnergyProvider().canCastUltra(user, energyCost(user));
    }

    /**
     * The energy this unit needs to cast its ultimate: the skill data's {@code spNeed} when stated,
     * otherwise its max energy.
     *
     * @param user the unit
     * @return the threshold
     */
    public double energyCost(CanHit user) {
        if (user == null) {
            return Double.MAX_VALUE;
        }
        Skill ultra = user.getSkills().get(SkillType.ULTRA);
        Double spNeed = ultra == null || ultra.getData() == null ? null : ultra.getData().getSpNeed();
        if (spNeed != null && spNeed > 0) {
            return spNeed;
        }
        return user.getMaxEnergy();
    }

    /**
     * Casts the unit's ultimate.
     *
     * @param user    the caster
     * @param targets its targets
     * @return whether it was cast
     */
    public boolean cast(CanHit user, List<? extends CanHit> targets) {
        return cast(user, targets, null);
    }

    /**
     * Casts the unit's ultimate, using {@code requested} as the attack row. A mode-select Ultimate resolves to
     * its first declared mode when the primary selector row (or nothing) was requested; the caller chooses a
     * different mode by passing the Skill returned by {@link CanHit#ultraModes()}.
     *
     * @param user      the caster
     * @param targets   its targets
     * @param requested the requested Ultimate row, or {@code null} for the default
     * @return whether it was cast
     */
    public boolean cast(CanHit user, List<? extends CanHit> targets, Skill requested) {
        if (user == null || user.isDeath() || !isReady(user)) {
            return false;
        }
        CanHit extraTurnActor = battle.queue().getExtraTurnActor();
        if (extraTurnActor != null && extraTurnActor != user) {
            return false;
        }
        Skill base = user.getSkills().get(SkillType.ULTRA);
        if (base == null) {
            return false;
        }
        Skill ultra = resolveCastSkill(user, requested);
        if (ultra == null) {
            return false;
        }
        // 「【无敌玩家】状态下…无法施放终结技」 (1506): the row's own gate is asked HERE, before the bar is settled -
        // `requestSkill` only enqueues, and the refusal happens later in `CastService.useSkill`, by which time `settle`
        // has already zeroed the energy. Measured 2026-11-04: without this check a banned Ultimate spent the bar and did
        // nothing, and the call still answered `true`.
        if (!com.laosun.aluminium.trigger.SkillCastability.allows(base, user, battle)) {
            return false;
        }
        if (ultra != base && !com.laosun.aluminium.trigger.SkillCastability.allows(ultra, user, battle)) {
            return false;
        }
        if (!battle.requestSkill(ultra, user, targets)) {
            return false;
        }
        return settle(user, ultra);
    }

    /**
     * Whether {@code skill} is one of this unit's Ultimate rows. The routing test used by the turn loop and the cast
     * gate: for a character that declares modes, an undeclared Ultra row is still gated and then refused rather than
     * cast for free; every other unit keeps the primary-{@code ULTRA}-identity rule, so existing characters with
     * extra Ultra data rows are untouched.
     *
     * @param user  the prospective caster
     * @param skill the candidate row
     * @return whether the row belongs to this unit's Ultimate path
     */
    public boolean isUltimateSkill(CanHit user, Skill skill) {
        if (user == null || skill == null || skill.getData() == null) {
            return false;
        }
        Skill base = user.getSkills().get(SkillType.ULTRA);
        if (skill == base) {
            return true;
        }
        List<Skill> modes = user.ultraModes();
        for (Skill mode : modes) {
            if (mode.getCid() == skill.getCid() && mode.getSkillSlot() == skill.getSkillSlot()) {
                return true;
            }
        }
        return user instanceof Character && !modes.isEmpty()
                && "Ultra".equalsIgnoreCase(skill.getData().getSkillType());
    }

    /**
     * Resolves which row an Ultimate request executes: the primary row, a declared mode, or the first mode when
     * the caller chose none. A row outside this unit's Ultimate rows is refused rather than executed.
     */
    Skill resolveCastSkill(CanHit user, Skill requested) {
        if (user == null) {
            return null;
        }
        Skill base = user.getSkills().get(SkillType.ULTRA);
        if (base == null) {
            return null;
        }
        List<Skill> modes = user.ultraModes();
        if (modes.isEmpty()) {
            return requested == null || requested == base ? base : null;
        }
        if (requested == null || requested == base) {
            return modes.getFirst();
        }
        for (Skill mode : modes) {
            if (mode.getCid() == requested.getCid() && mode.getSkillSlot() == requested.getSkillSlot()) {
                return mode;
            }
        }
        return null;
    }

    /**
     * @return the energy the ultimate now settling consumed, or {@code 0}
     */
    public double lastEnergySpent() {
        return lastEnergySpent;
    }

    /**
     * Zero the bar, settle the body, then credit the cast's own gain.
     *
     * @param user  the caster
     * @param ultra its ultimate
     * @return always {@code true}
     */
    public boolean settle(CanHit user, Skill ultra) {
        lastEnergySpent = user.getCurrentEnergy();
        user.setCurrentEnergy(0);
        battle.processRequests();
        EnergyGain ultraGain = user.getEnergyProvider().onUltCast(user, ultra);
        if (ultraGain != null) {
            battle.applyEnergyGain(user, ultraGain);
            lastEnergySpent = 0;
        }
        return true;
    }
}
