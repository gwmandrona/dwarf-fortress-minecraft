package io.github.gwmandrona.dfworlds.fortress;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.story.Goods;
import java.util.Collection;
import java.util.stream.Stream;

/** What a settler can be told to do. */
public enum Job {
	NONE("No work", null, null, "Rests and wanders about."),
	FARMER("Farmer", null, Skill.GROWER, "Harvests ripe crops in your fields and plants them again."),
	MINER("Miner", null, Skill.MINER, "Digs out stone, and now and then coal, iron or gold."),
	WOODCUTTER("Woodcutter", null, Skill.WOOD_CUTTER, "Brings in logs from the woods."),
	COOK("Cook", RoomUse.KITCHEN, Skill.COOK, "Makes meals from wheat, potatoes, raw meat and fish."),
	BREWER("Brewer", RoomUse.BREWERY, Skill.COOK, "Brews ale from wheat, potatoes, berries, apples or sugar cane."),
	SMITH("Smith", RoomUse.SMITHY, Skill.METALSMITH, "Smelts raw metal, makes bronze and steel, and arms your guards."),
	MASON("Mason", RoomUse.MASONRY, Skill.MINER, "Cuts cobblestone into stone bricks."),
	CARPENTER("Carpenter", RoomUse.CARPENTRY, Skill.WOOD_CUTTER, "Saws logs into planks."),
	TRAINER("Animal trainer", null, Skill.ANIMAL_TRAINER, "Gives your animals their lessons, with food from your stores."),
	MECHANIC("Mechanic", null, Skill.METALSMITH, "Loads and frees your traps, and makes mechanisms from cobblestone and iron."),
	GUARD("Guard", null, null, "Fights whoever attacks, with weapons and armor from your stores.");

	private final String title;
	private final RoomUse room;
	private final Skill skill;
	private final String task;

	Job(String title, RoomUse room, Skill skill, String task) {
		this.title = title;
		this.room = room;
		this.skill = skill;
		this.task = task;
	}

	public String title() {
		return title;
	}

	/** The room it takes, or null if it takes none. */
	public RoomUse room() {
		return room;
	}

	/** What someone may have learned before that helps, or null. */
	public Skill skill() {
		return skill;
	}

	public String task() {
		return task;
	}

	/** What someone starts with when what they did before is of no use there: whatever is needed most and nobody does yet. */
	public static Job neededAmong(Collection<Job> others) {
		return Stream.of(FARMER, COOK, GUARD, MINER, WOODCUTTER, BREWER, MASON, CARPENTER, SMITH).filter(job -> !others.contains(job)).findFirst().orElse(FARMER);
	}

	/** The next one in the list, or the one before. */
	public Job turn(int steps) {
		return values()[Math.floorMod(ordinal() + steps, values().length)];
	}

	/** What someone who did this for a living would do in a fortress. NONE if there is no use for it there. */
	public static Job of(String profession) {
		String job = profession == null ? "" : profession.toLowerCase();
		if (job.contains("animal")) return TRAINER;
		if (job.contains("mechanic") || job.contains("pump") || job.contains("siege engineer")) return MECHANIC;
		if (job.contains("brew") || job.contains("tavern")) return BREWER;
		if (job.contains("carpenter")) return CARPENTER;
		if (job.contains("miner")) return MINER;
		return switch (Goods.tradeOf(profession)) {
			case "weaponsmith" -> job.contains("smith") ? SMITH : GUARD;
			case "armorer", "toolsmith" -> SMITH;
			case "fletcher" -> job.contains("wood") ? WOODCUTTER : GUARD;
			case "mason" -> MASON;
			case "butcher" -> COOK;
			case "farmer" -> FARMER;
			default -> NONE;
		};
	}
}
