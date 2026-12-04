package com.laosun.aluminium.test.support;

import com.laosun.aluminium.engine.Battle;
import com.laosun.aluminium.entity.Character;
import com.laosun.aluminium.entity.Enemy;
import com.laosun.aluminium.enums.AttributeType;
import com.laosun.aluminium.equipment.Weapon;
import com.laosun.aluminium.utils.CharacterFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * The light-cone audit fixture: one wearer carrying one cone (or none), one ally, and a battle that has already started.
 *
 * <p><b>Why this is a shared helper, measured.</b> Every one of the 29 {@code LightConeAuditBatch*} judges declared its own
 * private {@code Fixture}, and every one of them ran the same five steps: build the cone at rank 1 (or none, for the bare
 * control), create the wearer, create the ally, stand a battle against dummy enemies on a pinned roll, start it and drain
 * the requests. What differed between them was only which wearer, which ally, whether the ally joins the party, and how many
 * enemies stand opposite - so those four stay at the call site and the five steps live here once.
 *
 * <p><b>What this class does NOT do.</b> It does not touch the premise a judge states: no energy is primed, no debuff is
 * applied, no turn is driven, no cone clause is read. A judge that needs a full energy bar or a broken enemy says so itself.
 * It also does not start the battle on the judge's behalf - the audit batches start it and drain the requests inside the
 * constructor because every one of them measures after the opening rules have run.
 */
public class LightConeFixture {

    /**
     * The level every audit batch created its characters and its cone at.
     */
    public static final int LEVEL = 80;

    /**
     * The wearer, carrying the cone under audit (or nothing at all when the cone id is {@code null}).
     */
    public final Character wearer;

    /**
     * The ally. Always created; whether it stands in the party is the {@code withAlly} argument.
     */
    public final Character ally;

    /**
     * The battle, already started and drained.
     */
    public final Battle battle;

    /**
     * @param cone     the cone id under audit, or {@code null} for the bare control that carries no cone
     * @param withAlly whether the ally joins the party (it is created either way)
     * @param wearerId the wearer's data id, as the judge's own constant spells it
     * @param allyId   the ally's data id
     * @param enemies  how many dummy enemies stand opposite
     */
    public LightConeFixture(Integer cone, boolean withAlly, int wearerId, int allyId, int enemies) {
        Weapon weapon = cone == null ? null : Weapon.build(cone, LEVEL, false, 1);
        this.wearer = CharacterFactory.create(wearerId, LEVEL, false, weapon);
        this.ally = CharacterFactory.create(allyId, LEVEL);
        List<Character> party = withAlly ? List.of(wearer, ally) : List.of(wearer);
        List<Enemy> foes = new ArrayList<>();
        for (int i = 0; i < enemies; i++) {
            foes.add(BattleFixture.dummy());
        }
        this.battle = new Battle(party, foes, BattleFixture.alwaysRoll(0.9999));
        battle.startBattle();
        battle.processRequests();
    }

    /**
     * The wearer's current value of one attribute.
     */
    public double attribute(AttributeType type) {
        return wearer.getAttribute(type).get();
    }
}
