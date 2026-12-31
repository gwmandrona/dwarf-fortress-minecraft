package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.hunt.Part;
import io.github.gwmandrona.dfworlds.hunt.Species;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Something that a guild asks of a member.
 *
 * @param id     always the same for the same offer
 * @param site   the house that asks
 * @param what   the {@link Virtue} of a brew or nothing for any, the id of an item or the end of one after a *, or a {@link Part}. Otherwise empty.
 * @param count  how many, or how good: the strength of a brew, the {@link Quality} of a piece of work, what loot has to be worth in silver
 * @param target a town, or -1
 * @param pay    in silver
 * @param rank   for a trial, the rank that it leads to. Otherwise null.
 */
public record GuildTask(String id, Kind kind, int guild, int site, String what, int count, int target, int pay, int honor, GuildRank rank) {
	public enum Kind {
		BREW, FORGE, PART,
		/** Something that belonged to somebody in the target town. */
		LOOT,
		/** Things that the house needs. */
		SUPPLY,
		/** A letter to another house of the guild. */
		LETTER,
		/** The book in which a rival keeps its secrets. It lies under lock in one of their chests. */
		LEDGER
	}

	public boolean isTrial() { return rank != null; }

	/** In a few words, for a button. */
	public String heading(String targetName) {
		return switch (kind) {
			case BREW -> what.isEmpty() ? "Brew something" : "Brew " + Virtue.valueOf(what).name(true);
			case FORGE -> "Forge " + Names.withArticle(thing());
			case PART -> "Bring " + (count > 1 ? count + " of " + part().title().toLowerCase() : Names.withArticle(part().title().toLowerCase()));
			case LOOT -> "Lift something" + (target < 0 ? "" : " in " + targetName);
			case SUPPLY -> "Bring " + count + " " + thing();
			case LETTER -> "Take a letter to " + targetName;
			case LEDGER -> "Get the ledger in " + targetName;
		};
	}

	/** All that one has to know. */
	public String words(String targetName, String rivalName) {
		return switch (kind) {
			case BREW -> what.isEmpty() ? "Brew something in an alembic, whatever it is, and bring it." : "Brew " + Virtue.valueOf(what).name(true) + (count > 1 ? " of strength " + "I".repeat(count) : "") + ", in whatever form, and bring it.";
			case FORGE -> "Forge a new " + thing() + " for us with your own hands" + (count > 0 ? ". It has to be " + Quality.values()[count].title().toLowerCase() + " or better" : "") + ".";
			case PART -> "Bring " + count + " " + part().title().toLowerCase() + ". " + from();
			case LOOT -> (target < 0 ? "Bring something from behind a lock" : "Bring something from behind a lock in " + targetName) + (count > 1 ? ". It has to be worth " + count + " silver at least" : "") + ".";
			case SUPPLY -> "The house runs low. Bring " + count + " " + thing() + ".";
			case LETTER -> "Take a sealed letter to our house in " + targetName + ", and give it to whoever keeps it.";
			case LEDGER -> "Open a chest in the house of " + rivalName + " in " + targetName + " with thieves' tools, and bring their ledger.";
		};
	}

	private Part part() { return Part.valueOf(what); }

	private String from() {
		List<Species> kinds = Species.ALL.stream().filter(s -> s.common().containsKey(part()) || s.finest() == part()).toList();
		return kinds.isEmpty() ? "" : "Hunters cut it from " + kinds.stream().limit(3).map(Species::many).collect(Collectors.joining(", ")) + (kinds.size() > 3 ? " and others." : ".");
	}

	private String thing() { return what.substring(what.indexOf(':') + 1).replace("*_", "").replace('_', ' '); }
}
