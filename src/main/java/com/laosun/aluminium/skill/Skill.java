package com.laosun.aluminium.skill;

import com.laosun.aluminium.data.SkillData;
import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.CanHit;

import java.util.List;

public abstract class Skill {
    public abstract int getLevel();

    public abstract SkillData getData();

    public abstract void execute(Battle battle, CanHit user, List<? extends CanHit> target);

    /**
     * Another data slot of the same character, read at this skill's current level through the same skill table.
     *
     * <p>Used for rows the data files outside the ordinary {@link com.laosun.aluminium.enums.SkillType} slots
     * (today the two ultimate attack modes of 8001/8002 at slots 8 and 9). The returned skill is a separate object;
     * it does not become part of the character's primary slot map.
     *
     * @param slot the data slot (the integer key in {@code skills.json})
     * @return the skill at that slot, at this skill's level
     * @throws UnsupportedOperationException when this skill implementation has no data table to resolve from
     */
    public Skill atSlot(int slot) {
        return atSlot(slot, getLevel());
    }

    /**
     * The same, at an explicit level. Used when the requested row must follow this skill's <b>effective</b> level
     * (the data row plus this battle's Eidolon raises), not merely the level stored on this object.
     *
     * @param slot  the data slot
     * @param level the effective level
     * @return the skill at that slot and level
     * @throws UnsupportedOperationException when this skill implementation has no data table to resolve from
     */
    public Skill atSlot(int slot, int level) {
        throw new UnsupportedOperationException(
                getClass().getName() + " cannot resolve data slot " + slot);
    }

    /**
     * The character this skill belongs to, or {@code 0} when the skill has no real identity.
     *
     * <p>Together with {@link #getSkillSlot()} this is the key into the data tables that are indexed
     * by character rather than embedded in {@code skills.json} - today {@code skill_effects.json}
     * (how to read a non-damaging skill's parameters).
     *
     * <p>The default is deliberately {@code 0} rather than abstract: hand-built test skills and the
     * {@code Character.fromAttributes} placeholder simply have no character, and forcing every one of
     * them to answer would be noise. Callers must treat {@code 0} as "no table entry", never as a
     * character id - the same convention as {@code Character.getCid()}.
     */
    public int getCid() {
        return 0;
    }

    /**
     * The skill's slot ({@code 1} = normal attack, {@code 2} = skill, {@code 3} = ultimate,
     * {@code 4} = talent, {@code 6} = overworld attack, {@code } = technique), or {@code 0} when
     * unknown.
     *
     * <p>It is the key {@code skills.json} itself is indexed by, so no arithmetic on ids is needed.
     *
     * @see #getCid()
     */
    public int getSkillSlot() {
        return 0;
    }
}
