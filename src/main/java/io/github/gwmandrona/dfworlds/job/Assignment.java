package io.github.gwmandrona.dfworlds.job;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * A task as somebody in a town gives it, and how far a player has come with it.
 *
 * @param id    the same for the same offer, so that nobody does it twice
 * @param pay   copper
 * @param who   the figure it is about, or -1
 * @param where the site it leads to, or -1
 * @param name  someone history does not know, or who sends it, or an empty string
 * @param spots places in the world that matter, in order
 * @param notes what the {@link Work} remembers
 * @param due   the time of day, counted from the world's beginning, when it is late, or 0
 */
record Assignment(String id, Kind kind, String what, int count, int pay, boolean special, String title, String text, int who, int where, String name,
		List<BlockPos> spots, int done, List<String> notes, long due) {
	static final Codec<Assignment> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("id").forGetter(Assignment::id),
		Codec.STRING.xmap(Kind::valueOf, Kind::name).fieldOf("kind").forGetter(Assignment::kind),
		Codec.STRING.fieldOf("what").forGetter(Assignment::what),
		Codec.INT.fieldOf("count").forGetter(Assignment::count),
		Codec.INT.fieldOf("pay").forGetter(Assignment::pay),
		Codec.BOOL.optionalFieldOf("special", false).forGetter(Assignment::special),
		Codec.STRING.fieldOf("title").forGetter(Assignment::title),
		Codec.STRING.fieldOf("text").forGetter(Assignment::text),
		Codec.INT.optionalFieldOf("who", -1).forGetter(Assignment::who),
		Codec.INT.optionalFieldOf("where", -1).forGetter(Assignment::where),
		Codec.STRING.optionalFieldOf("name", "").forGetter(Assignment::name),
		BlockPos.CODEC.listOf().optionalFieldOf("spots", List.of()).forGetter(Assignment::spots),
		Codec.INT.optionalFieldOf("done", 0).forGetter(Assignment::done),
		Codec.STRING.listOf().optionalFieldOf("notes", List.of()).forGetter(Assignment::notes),
		Codec.LONG.optionalFieldOf("due", 0L).forGetter(Assignment::due)
	).apply(i, Assignment::new));

	static Assignment of(String id, Draft draft, int pay) {
		return new Assignment(id, draft.kind(), draft.what(), draft.count(), pay, draft.special(), draft.title(), draft.text(), -1, -1, "", List.of(), 0, List.of(), 0);
	}

	Assignment about(int figure, int site, String someone, String title, String text) {
		return new Assignment(id, kind, what, count, pay, special, title, text, figure, site, someone, spots, done, notes, due);
	}

	Assignment paying(int copper) {
		return new Assignment(id, kind, what, count, copper, special, title, text, who, where, name, spots, done, notes, due);
	}

	Assignment of(int count) {
		return new Assignment(id, kind, what, count, pay, special, title, text, who, where, name, spots, done, notes, due);
	}

	Assignment at(List<BlockPos> places) {
		return new Assignment(id, kind, what, count, pay, special, title, text, who, where, name, List.copyOf(places), done, notes, due);
	}

	Assignment done(int now) {
		return new Assignment(id, kind, what, count, pay, special, title, text, who, where, name, spots, now, notes, due);
	}

	Assignment noted(List<String> now) {
		return new Assignment(id, kind, what, count, pay, special, title, text, who, where, name, spots, done, List.copyOf(now), due);
	}

	Assignment by(long time) {
		return new Assignment(id, kind, what, count, pay, special, title, text, who, where, name, spots, done, notes, time);
	}

	Assignment with(String note) {
		List<String> all = new ArrayList<>(notes);
		all.add(note);
		return noted(all);
	}

	/** The rest of the first note that begins like this, or null. */
	String note(String start) {
		return notes.stream().filter(n -> n.startsWith(start)).findFirst().map(n -> n.substring(start.length())).orElse(null);
	}

	/** How often a kind of note is there. */
	int notes(String start) {
		return (int) notes.stream().filter(n -> n.startsWith(start)).count();
	}

	/** In the journal and on the notice board. */
	String heading() {
		return special ? "Special order: " + title : title;
	}
}
