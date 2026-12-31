package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.building.Kind;
import java.util.List;
import java.util.Locale;

/** What the people of a guild do. Never change the order, or the guilds of every world change. */
public enum Craft {
	ALCHEMISTS("alchemists", "alchemist", Kind.ALCHEMISTS_HALL, List.of("gem_cutter", "gem_setter", "glassmaker", "herbalist", "alchemist", "potash_maker", "lye_maker", "dyer")),
	SMITHS("smiths", "smith", Kind.SMITHS_HALL, List.of("weaponsmith", "armorer", "blacksmith", "metalsmith", "metalcrafter", "furnace_operator")),
	HUNTERS("hunters", "hunter", Kind.HUNTERS_LODGE, List.of("bowyer", "hunter", "tanner", "leatherworker", "trapper", "ranger", "animal_trainer", "animal_dissector", "butcher")),
	/** Nobody says aloud where they meet. */
	THIEVES("thieves", "thief", Kind.THIEVES_DEN, List.of("thief", "master_thief", "snatcher", "criminal"));

	private final String title, member;
	private final Kind house;
	private final List<String> professions;

	Craft(String title, String member, Kind house, List<String> professions) {
		this.title = title;
		this.member = member;
		this.house = house;
		this.professions = professions;
	}

	/** Such as "smiths". */
	public String title() { return title; }
	/** Such as "smith". */
	public String member() { return member; }
	public Kind house() { return house; }
	public boolean isSecret() { return this == THIEVES; }
	/** What Dwarf Fortress calls people of this craft. */
	public List<String> professions() { return professions; }

	/** Such as "the smiths' hall". */
	public String houseTitle() {
		return switch (this) {
			case HUNTERS -> "the hunters' lodge";
			case THIEVES -> "the thieves' den";
			default -> "the " + title + "' hall";
		};
	}

	/** Null for crafts whose guilds keep to themselves, such as carpenters. */
	public static Craft ofProfession(String profession) {
		String name = profession == null ? "" : profession.toLowerCase(Locale.ROOT).replace(' ', '_');
		for (Craft craft : values()) if (craft.professions.contains(name)) return craft;
		return null;
	}

	/** Null for a building of another kind. */
	public static Craft of(Kind house) {
		for (Craft craft : values()) if (craft.house == house) return craft;
		return null;
	}
}
