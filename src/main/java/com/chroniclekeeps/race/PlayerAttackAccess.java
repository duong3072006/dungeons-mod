package com.chroniclekeeps.race;

/**
 * Internal duck interface applied to Player via PlayerMixin to carry transient swing metadata cleanly.
 */
public interface PlayerAttackAccess {
	boolean chroniclekeeps$wasLastCrit();
	boolean chroniclekeeps$wasLastHeavy();
}

