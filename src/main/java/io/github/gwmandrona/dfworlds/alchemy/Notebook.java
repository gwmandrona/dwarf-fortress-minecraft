package io.github.gwmandrona.dfworlds.alchemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.server.level.ServerPlayer;

/** Keeps the {@link Notes} of each player. They survive death, but another character has their own. */
public final class Notebook {
	private static final Codec<Notes> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.listOf().optionalFieldOf("known", List.of()).forGetter(n -> n.known().stream().map(Notes.Fact::write).sorted().toList()),
		Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("guesses", Map.of()).forGetter(Notes::guesses),
		Codec.STRING.listOf().optionalFieldOf("trials", List.of()).forGetter(n -> n.trials().stream().map(Trial::write).toList()),
		Codec.LONG.optionalFieldOf("day", 0L).forGetter(Notes::day),
		Codec.INT.optionalFieldOf("tasted", 0).forGetter(Notes::tasted)
	).apply(i, (known, guesses, trials, day, tasted) -> new Notes(known.stream().map(Notes.Fact::read).filter(Objects::nonNull).toList(), guesses, trials.stream().map(Trial::read).flatMap(Optional::stream).toList(), day, tasted)));
	private static final AttachmentType<Notes> NOTES = AttachmentRegistry.create(Alchemy.id("alchemy_notes"), builder -> builder.persistent(CODEC).copyOnDeath());
	/** Orders of apothecaries that a player has filled, as town and period. */
	private static final AttachmentType<List<String>> FILLED = AttachmentRegistry.create(Alchemy.id("alchemy_orders"), builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());
	private static final int KEPT = 40;
	private static final int DISCOVERY = 250, REPEATED = 20, FAILURE = 90, READ = 60;

	private Notebook() {}

	/** A copy, so that changes only count once they are {@link #keep kept}. */
	public static Notes of(ServerPlayer player) { return player.getAttachedOrElse(NOTES, new Notes()).copy(); }

	static void keep(ServerPlayer player, Notes notes) { player.setAttached(NOTES, notes); }

	static void forget(ServerPlayer player) {
		player.removeAttached(NOTES);
		player.removeAttached(FILLED);
	}

	/** Tells a player something. @return everything that they know now and did not know before */
	public static List<Notes.Fact> teach(ServerPlayer player, Collection<Notes.Fact> facts) {
		Notes notes = of(player);
		Set<Notes.Fact> before = notes.known();
		facts.forEach(fact -> notes.learn(Alchemy.rules(player.level()), fact));
		keep(player, notes);
		return added(before, notes);
	}

	/** Writes down what a player saw. @return what they learned from it */
	static List<Notes.Fact> observe(ServerPlayer player, Trial trial) {
		Notes notes = of(player);
		Set<Notes.Fact> before = notes.known();
		boolean isNew = notes.observe(Alchemy.rules(player.level()), trial);
		keep(player, notes);
		if (EverydaySkills.learns(player)) {
			boolean works = trial.outcome().kind() == Outcome.Kind.BREW;
			PlayerSkills.practice(player, Skill.ALCHEMIST, trial.taught() ? isNew ? READ : 0 : isNew ? works ? DISCOVERY : FAILURE : works ? REPEATED * trial.outcome().strength() : 0);
		}
		return added(before, notes);
	}

	private static List<Notes.Fact> added(Set<Notes.Fact> before, Notes notes) {
		Set<Notes.Fact> now = new HashSet<>(notes.known());
		now.removeAll(before);
		return now.stream().sorted(Comparator.comparing((Notes.Fact fact) -> fact.kind()).thenComparing(fact -> fact.of())).toList();
	}

	static boolean hasFilled(ServerPlayer player, String order) { return player.getAttachedOrElse(FILLED, List.of()).contains(order); }

	static void fill(ServerPlayer player, String order) {
		List<String> all = new ArrayList<>(player.getAttachedOrElse(FILLED, List.of()));
		all.add(order);
		player.setAttached(FILLED, List.copyOf(all.subList(Math.max(0, all.size() - KEPT), all.size())));
	}

	/** A fact in words, such as "Poppies hold Gall". */
	public static String tell(Rules rules, Notes.Fact fact) {
		return switch (fact.kind()) {
			case SUBSTANCE -> Alchemy.stackOf(fact.of()).getHoverName().getString() + " holds " + rules.essence(rules.essence(Substance.of(fact.of()))).name() + ".";
			case FAMILY -> Family.valueOf(fact.of()).title() + ": all have a trace of " + rules.essence(rules.nature(Family.valueOf(fact.of()))).name() + ".";
			default -> {
				int essence = Integer.parseInt(fact.of());
				String name = rules.essence(essence).name();
				yield switch (fact.kind()) {
					case VIRTUE -> name + ", when strongest, gives " + rules.virtue(essence).name(true) + " or " + rules.virtue(essence).name(false) + ".";
					case TEMPER -> name + ", when second, makes a brew " + rules.temper(essence).title().toLowerCase(java.util.Locale.ROOT) + ".";
					case OPPOSITE -> name + " and " + rules.essence(rules.opposite(essence)).name() + " destroy each other.";
					default -> name + " wants " + heat(rules.heat(essence)) + " fire.";
				};
			}
		};
	}

	private static String heat(int right) { return right < 35 ? "a low" : right < 50 ? "a gentle" : right < 63 ? "a strong" : "a fierce"; }
}
