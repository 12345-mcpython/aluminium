package com.laosun.aluminium.event;

import com.laosun.aluminium.engine.Battle;

public interface SkillPointEvent {
    default void onSkillPointGained(Battle battle, int amount) {
    }

    default void onSkillPointSpent(Battle battle, int amount) {
    }
}
