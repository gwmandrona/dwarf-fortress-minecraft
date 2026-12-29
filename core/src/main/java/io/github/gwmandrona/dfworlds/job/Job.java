package io.github.gwmandrona.dfworlds.job;

import java.util.Locale;

/**
 * What a player can be in a town. Saved by name, so never rename one.
 *
 * <p>To add one: put it here, say in {@link Openings} which towns want it, and give it tasks in {@link Offers}. Everything
 * else, from the notice board to the journal, follows from that. Only work of a new {@link Kind} needs code of its own.
 */
public enum Job {
	MINER("They want ore and stone, and someone who finds out what lies under the hills.", "Bring ore and stone, or find new veins."),
	FARMER("There are mouths to feed, two-legged and four-legged.", "Bring crops and food, or drive animals into town."),
	HUNTER("The kitchens want meat, the tanners want hides, and something is always after the herds.", "Bring game, thin out what preys on the herds, or track a great beast."),
	SMITH("The forge cannot keep up. People wait for tools, arms and good bars.", "Make things for the people of the town, or bring metal."),
	GUARD("The streets want a pair of eyes, and the nights want more than eyes.", "Walk the rounds, or stand the night watch."),
	BOUNTY_HUNTER("Some of those who did wrong here got away. The town pays to have them back.", "Find outlaws, dead or alive. Alive pays more."),
	COURIER("Letters and parcels do not walk by themselves.", "Carry letters and parcels, here in town and to other towns."),
	INNKEEPER("The tavern is full, and nobody waits on the guests.", "Wait on guests who only hint at what they want, or fill the cellar.");

	private final String need;
	private final String work;

	Job(String need, String work) {
		this.need = need;
		this.work = work;
	}

	/** Such as "bounty hunter". */
	public String title() {
		return name().toLowerCase(Locale.ROOT).replace('_', ' ');
	}

	/** At the start of a sentence. */
	public String heading() {
		String title = title();
		return Character.toUpperCase(title.charAt(0)) + title.substring(1);
	}

	/** Such as "an innkeeper". */
	public String withArticle() {
		return ("aeiou".indexOf(title().charAt(0)) >= 0 ? "an " : "a ") + title();
	}

	/** Why a town looks for one. */
	public String need() {
		return need;
	}

	/** What one does all day. */
	public String work() {
		return work;
	}

	/** Null if there is no such job, as an id from a client may say. */
	public static Job of(String name) {
		for (Job job : values()) {
			if (job.name().equals(name)) {
				return job;
			}
		}
		return null;
	}
}
