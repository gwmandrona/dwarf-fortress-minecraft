package io.github.gwmandrona.dfworlds.creature;

/** A skill that improves with use, and what it gives at Legendary. Saved by name, so never rename one. */
public enum Skill {
	SWORDSMAN(Group.COMBAT, "Swordsman", 0.25, "%d%% more damage with swords.", "Hit things with a sword."),
	AXEMAN(Group.COMBAT, "Axeman", 0.25, "%d%% more damage with axes.", "Hit things with an axe."),
	MACEMAN(Group.COMBAT, "Maceman", 0.25, "%d%% more damage with maces.", "Hit things with a mace."),
	SPEARMAN(Group.COMBAT, "Spearman", 0.25, "%d%% more damage with spears and tridents.", "Hit things with a spear or a trident."),
	ARCHER(Group.COMBAT, "Archer", 0.25, "%d%% more damage with arrows.", "Hit things with arrows."),
	FIGHTER(Group.COMBAT, "Fighter", 0.10, "%d%% faster attacks.", "Hit things up close, with any weapon or none."),
	SHIELD_USER(Group.COMBAT, "Shield user", 0.50, "A disabled shield recovers %d%% sooner.", "Block attacks with a shield."),
	ARMOR_USER(Group.COMBAT, "Armor user", 0.20, "%d%% less knockback while you wear armor.", "Take hits while you wear armor."),
	AMBUSHER(Group.COMBAT, "Ambusher", 0.50, "%d%% harder to notice while you sneak.", "Sneak near enemies without being noticed."),
	STRIKER(Group.COMBAT, "Striker", 1, "%d%% more damage with bare hands.", "Hit things with empty hands."),
	DODGER(Group.COMBAT, "Dodger", 0.50, "Whoever you read stays open %d%% longer.", "Read the moves of enemies: step out of their way, or block them in time."),
	HUNTER(Group.COMBAT, "Hunter", 0.35, "%d%% better chance for the finest part of a beast.", "Learn about beasts, and cut them up with a skinning knife."),
	MINER(Group.EVERYDAY, "Miner", 0.25, "%d%% faster digging with a pickaxe.",
		"Dig stone and ore with a pickaxe. Ore and hard rock teach the most. Blocks you placed teach nothing."),
	WOOD_CUTTER(Group.EVERYDAY, "Wood cutter", 0.25, "%d%% faster chopping with an axe.",
		"Chop trees with an axe. Logs you placed teach nothing."),
	GROWER(Group.EVERYDAY, "Grower", 0.25, "%d%% chance of one more crop from each plant.", "Harvest ripe crops."),
	FISHERMAN(Group.EVERYDAY, "Fisherman", 0.25, "Fish come to your line %d%% sooner.", "Catch things with a fishing rod in open water."),
	COOK(Group.EVERYDAY, "Cook", 0.25, "%d%% more saturation from cooked food.",
		"Take cooked food out of a furnace or smoker, or make bread, stews, pies and cakes."),
	METALSMITH(Group.EVERYDAY, "Metalsmith", 0.25, "Anvil work costs %d%% fewer levels.",
		"Make tools, weapons and armor of metal. The better you are, the better they get. Or use an anvil."),
	APPRAISER(Group.EVERYDAY, "Appraiser", 0.15, "Villagers ask %d%% less of you in trades.", "Trade with villagers and wandering traders."),
	PERSUADER(Group.EVERYDAY, "Persuader", 0.50, "Good deeds earn you %d%% more goodwill.",
		"Keep promises, rebuild ruined towns, and ask people for stories and news you have not heard."),
	SWIMMER(Group.EVERYDAY, "Swimmer", 1 / 3.0, "Water slows you %d%% less.", "Swim with your head down, as you do when you sprint in water."),
	ANIMAL_TRAINER(Group.EVERYDAY, "Animal trainer", 0.50, "%d%% added to the chance of a good lesson.", "Teach wild animals with the food they like. Good lessons teach you the most."),
	ALCHEMIST(Group.EVERYDAY, "Alchemist", 0.50, "What you brew lasts %d%% longer.", "Brew things in an alembic. New mixtures teach the most. The right heat gets easier to keep."),
	ENGRAVER(Group.EVERYDAY, "Rune carver", 0.50, "Runes you carve are %d%% stronger.", "Carve and decipher runes. Levels 2 and 6 bring room for more."),
	/** Only of use in worlds with lasting wounds. */
	WOUND_DRESSER(Group.EVERYDAY, "Wound dresser", 1, "Treated wounds heal %d%% faster.", "Treat wounds, your own or a companion's.");

	public enum Group {
		COMBAT("Combat"),
		EVERYDAY("Everyday");

		private final String title;

		Group(String title) {
			this.title = title;
		}

		public String title() {
			return title;
		}
	}

	private final Group group;
	private final String title;
	private final double bonusAtLegendary;
	private final String effect;
	private final String practice;

	/**
	 * The skills page has room for nine lines of about 24 letters: the effect twice, then the practice.
	 *
	 * @param effect what it gives, with a place for the bonus in percent
	 */
	Skill(Group group, String title, double bonusAtLegendary, String effect, String practice) {
		this.group = group;
		this.title = title;
		this.bonusAtLegendary = bonusAtLegendary;
		this.effect = effect;
		this.practice = practice;
	}

	/** The skill that covers a Dwarf Fortress skill id such as SWORD, or null if none does. */
	public static Skill fromDwarfFortress(String id) {
		return switch (id) {
			case "SWORD", "DAGGER" -> SWORDSMAN;
			case "AXE" -> AXEMAN;
			case "MACE", "HAMMER" -> MACEMAN;
			case "SPEAR", "PIKE" -> SPEARMAN;
			case "BOW", "CROSSBOW", "BLOWGUN", "RANGED_COMBAT" -> ARCHER;
			case "MELEE_COMBAT" -> FIGHTER;
			case "SHIELD" -> SHIELD_USER;
			case "ARMOR" -> ARMOR_USER;
			case "SNEAK" -> AMBUSHER;
			case "GRASP_STRIKE", "WRESTLING", "STANCE_STRIKE" -> STRIKER;
			case "DODGING" -> DODGER;
			case "TRACKING", "BUTCHER", "TRAPPING" -> HUNTER;
			case "MINING" -> MINER;
			case "WOODCUTTING" -> WOOD_CUTTER;
			case "PLANT" -> GROWER;
			case "FISH" -> FISHERMAN;
			case "COOK" -> COOK;
			case "FORGE_WEAPON", "FORGE_ARMOR", "FORGE_FURNITURE", "METALCRAFT" -> METALSMITH;
			case "APPRAISAL" -> APPRAISER;
			case "PERSUASION", "NEGOTIATION", "CONVERSATION" -> PERSUADER;
			case "SWIMMING" -> SWIMMER;
			case "ANIMALTRAIN", "ANIMALCARE" -> ANIMAL_TRAINER;
			case "ALCHEMY" -> ALCHEMIST;
			case "DETAILSTONE", "ENGRAVE_STONE" -> ENGRAVER;
			case "DRESS_WOUNDS" -> WOUND_DRESSER;
			default -> null;
		};
	}

	public Group group() {
		return group;
	}

	public String title() {
		return title;
	}

	/** What the skill gives at a level, as one sentence. */
	public String effect(int level) {
		return effect.formatted(Math.round(bonus(level) * 100));
	}

	/** How to get better at it, in a sentence or a few. */
	public String practice() {
		return practice;
	}

	/** Grows evenly from 0 when untrained to the full bonus at Legendary, then stops. */
	public double bonus(int level) {
		return bonusAtLegendary * Math.clamp(level, 0, SkillLevels.LEGENDARY) / SkillLevels.LEGENDARY;
	}
}
