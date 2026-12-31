package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.Skill;
import java.util.List;

/** What a fighting style is for. Saved by name, so never rename one. */
public enum Weapon {
	SWORD("sword", "swords", Skill.SWORDSMAN, "SWORD"),
	DAGGER("dagger", "daggers", Skill.SWORDSMAN, "DAGGER"),
	GREATSWORD("greatsword", "greatswords", Skill.SWORDSMAN, "SWORD"),
	AXE("axe", "axes", Skill.AXEMAN, "AXE"),
	HALBERD("halberd", "halberds", Skill.AXEMAN, "PIKE", "AXE"),
	SPEAR("spear", "spears", Skill.SPEARMAN, "SPEAR", "PIKE"),
	MACE("mace", "maces", Skill.MACEMAN, "MACE"),
	HAMMER("war hammer", "war hammers", Skill.MACEMAN, "HAMMER"),
	FLAIL("flail", "flails", Skill.MACEMAN, "WHIP", "MACE"),
	FISTS("bare hands", "bare hands", Skill.STRIKER, "GRASP_STRIKE", "WRESTLING"),
	BOW("bow", "bows", Skill.ARCHER, "BOW"),
	CROSSBOW("crossbow", "crossbows", Skill.ARCHER, "CROSSBOW", "BOW"),
	/** Its moves are done while the shield is raised, whatever is in the other hand. */
	SHIELD("shield", "shields", Skill.SHIELD_USER, "SHIELD");

	private final String title;
	private final String plural;
	private final Skill skill;
	private final List<String> learned;

	Weapon(String title, String plural, Skill skill, String... learned) {
		this.title = title;
		this.plural = plural;
		this.skill = skill;
		this.learned = List.of(learned);
	}

	/** Such as "war hammer". */
	public String title() {
		return title;
	}

	public String plural() {
		return plural;
	}

	/** Such as "a war hammer", but "bare hands". */
	public String one() {
		return this == FISTS ? title : this == AXE ? "an axe" : "a " + title;
	}

	/** What moves with it practice. */
	public Skill skill() {
		return skill;
	}

	/** The Dwarf Fortress skills of those who could have thought up a style for it, the best fitting first. */
	List<String> learned() {
		return learned;
	}

	public boolean isRanged() {
		return this == BOW || this == CROSSBOW;
	}
}
