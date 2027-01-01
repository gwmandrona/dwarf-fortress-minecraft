package io.github.gwmandrona.dfworlds.legend;

import io.github.gwmandrona.dfworlds.model.HistoricalEvent;

/**
 * Something that people remember an adventurer for.
 *
 * @param worth  how much it is talked about, from 1 to 10
 * @param dark   true for what people hold against them
 * @param townId the town that has most reason to remember it, or -1
 */
public record Feat(HistoricalEvent event, Kind kind, int worth, boolean dark, int townId) {
	public enum Kind {
		DRAGON("the Dragonslayer"),
		DEMON("the Demonslayer"),
		BEAST("the Beastslayer"),
		VAMPIRE("the Vampire Hunter"),
		VILLAIN("the Watchful"),
		ENEMY("the Bold"),
		DEFENCE("the Shield"),
		BATTLE("the Warrior"),
		SEAL("the Sealer"),
		CLEANSING("the Cleanser"),
		FOUNDING("the Founder"),
		TREASURE("the Finder"),
		ROAD("the Roadwarden"),
		HELP("the Helpful"),
		THRONE("the Crowned"),
		LAND("the Landed"),
		PEACE("the Peacemaker"),
		FAITH("the Prophet"),
		TYRANNY("the Tyrant"),
		MURDER("the Cruel"),
		ROBBERY("the Robber"),
		BREACH("the Reckless"),
		DOOM("the Doombreaker");

		private final String byname;

		Kind(String byname) { this.byname = byname; }

		public String byname() { return byname; }
	}
}
