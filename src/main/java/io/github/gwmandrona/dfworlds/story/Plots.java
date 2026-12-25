package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.plot.Agent;
import io.github.gwmandrona.dfworlds.plot.Clue;
import io.github.gwmandrona.dfworlds.plot.Crime;
import io.github.gwmandrona.dfworlds.plot.Plan;
import io.github.gwmandrona.dfworlds.plot.Plot;
import io.github.gwmandrona.dfworlds.plot.Trail;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tastes;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.society.Ties;
import io.github.gwmandrona.dfworlds.travel.Foes;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Lets players find the villains of this world's history. Whoever committed a crime knows who paid for it, whoever paid knows
 * the villain, and each lives in another town. What there is to find out in one town is in {@link Trail}.
 */
final class Plots {
	/** Starts the id of every reply about a plot. */
	static final String REPLY = "plot:";
	static final String ASK = REPLY + "ask";
	private static final String ACCUSE = REPLY + "accuse", ACCUSE_SURELY = REPLY + "surely";
	private static final String SPARE = REPLY + "spare", GUARDS = REPLY + "guards";
	private static final String BRIBE = REPLY + "bribe", FIGHT = REPLY + "fight";
	/** On killers whom a villain sent. */
	static final String KILLER_TAG = "dfworlds.killer";
	/** On those who stand by a villain who was found out. */
	private static final String CUTTHROAT_TAG = "dfworlds.cutthroat";
	private static final int SECOND = 20, MINUTE = 60 * SECOND;
	/** Time spent near towns before the first crime, and between two. */
	private static final int FIRST_WAIT = 40 * MINUTE;
	private static final int SHORTEST_WAIT = 80 * MINUTE, LONGEST_WAIT = 150 * MINUTE;
	/** World tiles within which word of a crime travels by itself. */
	private static final int EARSHOT = 7;
	/** Seasons for which people keep talking about a crime, and for which a trail stays warm. */
	private static final int FRESH = 6, COLD = 6;
	private static final int MOST_MISTAKES = 3;
	private static final int FIRST_KILLERS = 10 * MINUTE, NEXT_KILLERS = 35 * MINUTE;
	private static final int KILLERS = 2, GUARDS_OF_VILLAIN = 2;
	private static final double LEFT_BEHIND = 128;
	private static final int INSULTED = -25, SLANDER = -5;
	private static final int BROUGHT_TO_JUSTICE = 6, SMALL_REWARD = 6, GRATEFUL = 30;
	private static final int THANKS = 20, REWARD = 24, EXPERIENCE = 250, THANKS_OF_FAMILY = 35;
	private static final int BRIBED = 32;

	private final LivingWorld living;
	private final ServerLevel level;
	private final PlotData data;
	/** True from asking history for a crime until it answers. */
	private boolean asked;
	/** How long the villain's body has been missing in the last fight. */
	private int missing;

	Plots(LivingWorld living, ServerLevel level, PlotData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	private boolean isAllowed() { return level.getGameRules().get(HistoryRules.VILLAINS); }

	private Strength strength() { return level.getGameRules().get(WorldSettings.VILLAIN_STRENGTH); }

	/** How busy villains are in the seasons to come, or null if they do nothing. */
	Strength activity() { return isAllowed() ? strength() : null; }

	private long today() { return Moon.day(level.getDefaultClockTime()); }

	/** Call only when history can be written. */
	void tick(int ticks) {
		StoryData.of(level).wanted = data.now().map(now -> now.scene().culprit()).orElse(-1);
		level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(KILLER_TAG) && level.getNearestPlayer(m, LEFT_BEHIND) == null)
			.forEach(Mob::discard);
		PlotCase now = data.now().orElse(null);
		if (now == null) {
			await(ticks);
		} else if (now.loose()) {
			fight(now, ticks);
		} else {
			follow(now, ticks);
		}
	}

	// --- Crimes ------------------------------------------------------------------------------------------------------

	private void await(int ticks) {
		if (!isAllowed() || living.raids().isUnderWay()) return;
		Site near = level.players().stream().flatMap(p -> nearestTown(p).stream()).findFirst().orElse(null);
		if (near == null) return;
		int wait = (data.crimeWait() < 0 ? FIRST_WAIT : data.crimeWait()) - (int) (ticks * strength().rate());
		data.setCrimeWait(Math.max(0, wait));
		if (wait > 0) return;
		data.setCrimeWait(level.getRandom().nextIntBetweenInclusive(SHORTEST_WAIT, LONGEST_WAIT));
		strike(near.id());
	}

	private Optional<Site> nearestTown(ServerPlayer player) {
		return living.story().places().stream().filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(p.site()))
			.min(Comparator.comparingDouble(p -> p.distance(player.getBlockX(), player.getBlockZ()))).map(StoryLevel.PlacedSite::site);
	}

	/** Asks history for a crime here or in a town nearby. */
	void strike(int town) {
		asked = true;
		living.strike(town);
	}

	/** For the command, and for tests. False if there can be no crime now. */
	boolean strikeNear(ServerPlayer player) {
		Site near = nearestTown(player).orElse(null);
		if (near == null || !isAllowed() || data.now().isPresent() || !living.canGoOn() || !living.isIdle()) return false;
		strike(near.id());
		return true;
	}

	/** Called once history has written something that took no time, and after each season. */
	void concluded(List<HistoricalEvent> events) {
		for (HistoricalEvent event : events) {
			if (event.isType(Events.ABDUCTED)) living.disembodied(event.fields().getInt("target_hfid"));
			if (event.isType(Events.FREED)) {
				living.disembodied(event.fields().getInt("hfid"));
				living.upkeep().refresh(History.id(event, History.SITE));
			}
			if (asked && Crime.of(event).isPresent()) level.players().forEach(player -> hear(player, event));
		}
		asked = false;
	}

	/** Word of a crime reaches a player who is near enough. */
	private void hear(ServerPlayer player, HistoricalEvent event) {
		StoryLevel.PlacedSite place = living.story().place(History.id(event, History.SITE)).orElse(null);
		if (place == null) return;
		boolean here = LivingWorld.isIn(player, place);
		if (!here && nearestTown(player).filter(t -> tiles(t, place.site()) <= EARSHOT).isEmpty()) return;
		StoryData told = StoryData.of(level);
		// Those who are there were told when it was written down.
		if (!here) {
			new Teller(living.story().history()).tell(event).ifPresent(line -> player.sendSystemMessage(Component.literal("Word reaches you. " + line + " It is "
				+ direction(player, place) + ".").withStyle(ChatFormatting.GOLD)));
			told.journal(player.getUUID()).knownEvents().add(event.id());
			told.setDirty();
		}
		player.sendSystemMessage(Component.literal("Somebody is behind this. Ask the people " + (here ? "here" : "there") + " what they know.").withStyle(ChatFormatting.GRAY));
	}

	private static int tiles(Site a, Site b) {
		return Math.max(Math.abs(a.coord().x() - b.coord().x()), Math.abs(a.coord().y() - b.coord().y()));
	}

	private static String direction(ServerPlayer player, StoryLevel.PlacedSite place) {
		return Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ());
	}

	private Optional<Plot> plotOf(int villain) {
		return living.plots().stream().filter(p -> p.villain() == villain).findFirst();
	}

	/** The latest crime in this town whose trail can still be followed. */
	private Optional<HistoricalEvent> crimeIn(int site) {
		if (!isAllowed()) return Optional.empty();
		int year = living.story().year() - (FRESH + 3) / 4;
		return living.since().reversed().stream().takeWhile(e -> e.year() >= year).filter(e -> History.id(e, History.SITE) == site && Crime.of(e).isPresent())
			.filter(e -> plotOf(e.fields().getInt(Crime.VILLAIN)).filter(p -> p.hands().stream().anyMatch(h -> h.figure() == e.fields().getInt(Crime.HAND)
				&& homeOf(h.figure()) == site && !isGone(h.figure()))).isPresent() && !isGone(e.fields().getInt(Crime.VILLAIN))).findFirst();
	}

	/** A crime in another town nearby that this player has not heard of. */
	Optional<String> hearsay(ServerPlayer player, int home) {
		if (data.now().isPresent()) return Optional.empty();
		StoryLevel story = living.story();
		StoryData told = StoryData.of(level);
		Set<Integer> known = told.journal(player.getUUID()).knownEvents();
		return story.history().site(home).flatMap(town -> story.places().stream()
			.filter(p -> p.site().id() != home && tiles(p.site(), town) <= EARSHOT).flatMap(p -> crimeIn(p.site().id()).stream())
			.filter(e -> !known.contains(e.id())).findFirst()).map(event -> {
				known.add(event.id());
				told.setDirty();
				StoryLevel.PlacedSite place = story.place(History.id(event, History.SITE)).orElseThrow();
				return new Teller(story.history()).tell(event).orElseThrow() + " It is " + direction(player, place) + ". Somebody there must know more.";
			});
	}

	// --- The trail ---------------------------------------------------------------------------------------------------

	private boolean isGone(int figure) {
		HistoricalFigure who = living.story().world().figure(figure);
		return who == null || !who.isAlive() || StoryData.of(level).isGone(figure);
	}

	private int homeOf(int figure) {
		HistoricalFigure who = living.story().world().figure(figure);
		return who == null ? -1 : living.story().history().homeOf(who).map(Site::id).orElse(-1);
	}

	/** Everyone who can be met in a town and is old enough to be suspected. */
	private List<HistoricalFigure> suspects(int site, int culprit) {
		StoryLevel story = living.story();
		StoryData told = StoryData.of(level);
		told.wanted = culprit;
		int adult = story.year() - Ages.ADULT;
		return Inhabitants.peopleOf(story, told, site).stream().filter(f -> f.id() == culprit || f.isAlive() && f.birthYear() <= adult && !told.isGone(f.id())
			&& !Companions.isCompanion(level, f.id()) && story.history().homeOf(f).filter(h -> h.id() == site).isPresent() && !Beasts.isBeast(f)
			&& !f.race().equalsIgnoreCase("GOBLIN") && living.madnessOf(f.id()).isEmpty()).toList();
	}

	/** What a player can find out about someone by talking to them. */
	private Set<Clue> traitsOf(HistoricalFigure person, int site, int healer, int smith) {
		StoryLevel story = living.story();
		History history = story.history();
		Set<Clue> traits = new HashSet<>();
		String work = Names.race(person.associatedType());
		// Whoever sees to the wounds of a town is only called its healer, and the best of its smiths is only called that.
		if (person.id() == smith && smith != healer) work = "smith";
		if (person.id() == smith && smith != healer || person.id() != healer && !person.associatedType().isBlank() && !work.equals("standard")) traits.add(new Clue(Clue.Kind.WORK, work));
		history.gods().of(person).or(() -> history.site(site).flatMap(history.gods()::patron))
			.ifPresent(god -> traits.add(new Clue(Clue.Kind.GOD, Names.title(god.name()))));
		traits.add(new Clue(Clue.Kind.TASTE, Tastes.of(person).name()));
		for (Tie tie : Ties.named(history, Society.tiesOf(level, person.id()))) {
			if (history.figure(tie.other()).filter(HistoricalFigure::isAlive).isPresent()) traits.add(new Clue(Clue.Kind.TIE, nameOf(tie.other())));
		}
		String name = nameOf(person.id());
		traits.add(new Clue(Clue.Kind.INITIAL, name.substring(0, name.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT)));
		return traits;
	}

	private PlotCase.Scene sceneOf(PlotCase.Stage stage, int culprit) {
		int site = homeOf(culprit);
		List<HistoricalFigure> people = suspects(site, culprit);
		int healer = level.players().stream().anyMatch(Injuries::isOn) ? Healers.among(people, living.story().residents(), living.story().year())
			.map(HistoricalFigure::id).orElse(-1) : -1;
		int smith = Smiths.smithOf(level, living.story(), site).map(HistoricalFigure::id).orElse(-1);
		List<Trail.Suspect> suspects = people.stream().map(f -> new Trail.Suspect(f.id(), nameOf(f.id()), traitsOf(f, site, healer, smith))).toList();
		List<Trail.Witness> trail = Trail.lay(level.getRandom().nextLong(), culprit, suspects);
		// They have a body by the time a player gets there.
		if (living.embodiedAt(culprit) != site) living.upkeep().refresh(site);
		// Someone who lives alone can only be named.
		boolean alone = trail.isEmpty();
		return new PlotCase.Scene(stage, site, culprit, people.stream().map(HistoricalFigure::id).toList(),
			alone ? List.of(new Trail.Witness(-1, new Clue(Clue.Kind.FACE, nameOf(culprit)))) : trail, List.of(), alone ? List.of(0) : List.of());
	}

	/** Opens a case when someone asks about a crime for the first time. */
	private Optional<PlotCase> begin(int site) {
		return crimeIn(site).map(event -> {
			Crime crime = Crime.of(event).orElseThrow();
			int victim = crime == Crime.KIDNAPPING ? event.fields().getInt("target_hfid") : crime == Crime.MURDER ? event.fields().getInt("hfid") : -1;
			String title = crime.title() + (victim < 0 ? "" : " of " + nameOf(victim));
			PlotCase now = PlotCase.open(event.fields().getInt(Crime.VILLAIN), title, sceneOf(PlotCase.Stage.HAND, event.fields().getInt(Crime.HAND)), living.seasons());
			data.set(now);
			return now;
		});
	}

	private void follow(PlotCase now, int ticks) {
		if (!isAllowed()) {
			drop();
			return;
		}
		if (living.seasons() - now.season() > COLD) {
			tell(now, "The trail of " + now.title() + " has gone cold.", ChatFormatting.GRAY);
			drop();
			return;
		}
		if (plotOf(now.villain()).isEmpty()) {
			if (isGone(now.villain())) return;
			tell(now, "Whoever was behind " + now.title() + " has given up on it. The trail ends here.", ChatFormatting.GRAY);
			drop();
			return;
		}
		PlotCase.Scene scene = now.scene();
		// Somebody moved away in spite of everything, so the search starts again where they are now.
		if (!isGone(scene.culprit()) && homeOf(scene.culprit()) >= 0 && homeOf(scene.culprit()) != scene.site()) {
			data.set(now.with(sceneOf(scene.stage(), scene.culprit()), now.season()));
			return;
		}
		for (Trail.Witness witness : scene.trail()) {
			if (witness.id() < 0 || scene.known().contains(witness.clue()) || !isGone(witness.id())) continue;
			// Nothing that is needed gets lost with them.
			PlotCase after = now.with(scene.asking(witness.id()), now.season());
			data.set(after);
			tell(now, nameOf(witness.id()) + " told a neighbor before they died: \"" + witness.clue().words(nameOf(witness.id())) + "\"", ChatFormatting.GOLD);
			return;
		}
		if (scene.stage() == PlotCase.Stage.HAND) return;
		List<ServerPlayer> targets = level.players().stream().filter(p -> now.isFollowedBy(p.getUUID()) && !p.isCreative() && !p.isSpectator()
			&& level.canSeeSky(p.blockPosition()) && !living.raids().isUnderWay()).toList();
		if (targets.isEmpty()) return;
		int wait = now.killerWait() - (int) (ticks * strength().rate());
		if (wait > 0) {
			data.set(now.waiting(wait));
			return;
		}
		data.set(now.waiting(NEXT_KILLERS));
		sendKillers(targets.get(level.getRandom().nextInt(targets.size())));
	}

	/** Those who come for a player who knows too much. True if they found the way. */
	boolean sendKillers(ServerPlayer player) {
		List<Mob> killers = Foes.surround(level, living.story(), living.story().ground(), new Peril(Peril.Kind.BANDITS, -1, -1, 1), false, player, 18, strength().crowd(KILLERS));
		killers.forEach(killer -> {
			killer.addTag(KILLER_TAG);
			killer.setCustomName(Component.literal("Hired Killer"));
		});
		if (killers.isEmpty()) return false;
		player.sendSystemMessage(Component.literal("\"You ask too many questions, stranger.\" Someone has sent killers after you!").withStyle(ChatFormatting.RED));
		level.playSound(null, player.blockPosition(), SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1, 0.7F);
		return true;
	}

	private void drop() {
		data.set(null);
		StoryData.of(level).wanted = -1;
		missing = 0;
	}

	/** The next one to look for, after this one was found out or died. */
	private Optional<PlotCase> advance(PlotCase now, boolean judged) {
		Plot plot = plotOf(now.villain()).orElse(null);
		if (plot == null || isGone(now.villain())) return Optional.empty();
		int payer = now.scene().stage() != PlotCase.Stage.HAND ? -1 : plot.lieutenant().map(Agent::figure).filter(f -> !isGone(f) && homeOf(f) >= 0).orElse(-1);
		PlotCase.Scene scene = payer >= 0 ? sceneOf(PlotCase.Stage.LIEUTENANT, payer) : sceneOf(PlotCase.Stage.VILLAIN, now.villain());
		// Whoever talks can say a little about who comes next.
		PlotCase next = now.next(scene.finding(), payer >= 0 ? "" : plot.motive(living.story().history()), judged ? now.scene().culprit() : -1, living.seasons(), FIRST_KILLERS);
		data.set(next);
		StoryData.of(level).wanted = next.scene().culprit();
		return Optional.of(next);
	}

	private String nextStep(PlotCase next) {
		StoryLevel.PlacedSite place = living.story().place(next.scene().site()).orElseThrow();
		String town = living.story().history().siteName(place.site().id());
		return (next.scene().stage() == PlotCase.Stage.LIEUTENANT ? "The one who paid lives in " + town + "."
			: "The one who gives the orders lives in " + town + ". " + next.motive()) + " " + next.scene().known().stream().map(Clue::note).findFirst().orElse("");
	}

	// --- Talking about it --------------------------------------------------------------------------------------------

	/** The towns and people that a trail leads to, which history leaves alone. */
	void shield(Set<Integer> sites, Set<Integer> figures) {
		data.now().ifPresent(now -> {
			figures.add(now.villain());
			plotOf(now.villain()).ifPresent(plot -> plot.agents().forEach(a -> figures.add(a.figure())));
			figures.addAll(now.scene().people());
			sites.add(now.scene().site());
			Set<Integer> homes = new HashSet<>();
			figures.stream().filter(f -> f == now.villain() || plotOf(now.villain()).filter(p -> p.involves(f)).isPresent()).forEach(f -> homes.add(homeOf(f)));
			homes.remove(-1);
			sites.addAll(homes);
		});
	}

	/** Everyone in the town whom players still have to find or to ask. */
	Set<Integer> needed() {
		Set<Integer> needed = new HashSet<>();
		data.now().map(PlotCase::scene).ifPresent(scene -> {
			needed.add(scene.culprit());
			scene.trail().forEach(w -> needed.add(w.id()));
		});
		return needed;
	}

	/** Those who will not leave their town now, whatever a player offers. */
	boolean isInvolved(int figure) { return living.plots().stream().anyMatch(p -> p.involves(figure)); }

	boolean isTheTalkOf(int home) {
		PlotCase now = data.now().orElse(null);
		return now != null ? now.scene().site() == home && !now.loose() : crimeIn(home).isPresent();
	}

	/** What a player can ask here. */
	String question(int home) {
		PlotCase now = data.now().orElse(null);
		if (now == null) return "What do you know about " + crimeIn(home).flatMap(Crime::of).map(Crime::title).orElse("this") + "?";
		return switch (now.scene().stage()) {
			case HAND -> "What do you know about " + now.title() + "?";
			case LIEUTENANT -> "Who here pays for dirty work?";
			case VILLAIN -> "Who here gives orders in secret?";
		};
	}

	/** What the neighbours say without being asked. */
	Optional<String> gossip(int home) {
		if (data.now().isPresent()) return Optional.empty();
		return crimeIn(home).map(event -> new Teller(living.story().history()).tell(event).orElseThrow() + " Everyone here has an idea who did it, and nobody says it aloud.");
	}

	/** Answers one of the replies about a plot. Empty if the talk is over. */
	Optional<Moods.Answer> answer(ServerPlayer player, HistoricalFigure speaker, String id) {
		int home = living.story().history().homeOf(speaker).map(Site::id).orElse(-1);
		PlotCase now = data.now().orElse(null);
		if (now != null && now.judged() == speaker.id() && (id.equals(SPARE) || id.equals(GUARDS))) return Optional.of(judge(now, player, speaker, id.equals(GUARDS)));
		if (now == null) now = begin(home).orElse(null);
		if (now == null || now.scene().site() != home || now.loose()) return Optional.of(new Moods.Answer("There is nothing more to say about that.", List.of()));
		if (!now.isFollowedBy(player.getUUID())) {
			now = now.followedBy(player.getUUID());
			data.set(now);
		}
		return switch (id) {
			case ACCUSE -> Optional.of(new Moods.Answer("Me? Be careful what you say.", List.of(new TalkView.Reply(ACCUSE_SURELY, "It was you. I know it."))));
			case ACCUSE_SURELY -> Optional.of(accuse(now, player, speaker));
			case BRIBE, FIGHT -> confront(now, player, speaker, id.equals(BRIBE));
			default -> {
				PlotCase after = now.with(now.scene().asking(speaker.id()), living.seasons());
				data.set(after);
				yield Optional.of(new Moods.Answer(testimony(after.scene(), speaker.id()), List.of(new TalkView.Reply(ACCUSE, "I think it was you."))));
			}
		};
	}

	/** The culprit says what everyone says who saw nothing. */
	private String testimony(PlotCase.Scene scene, int speaker) {
		List<Clue> clues = scene.toldBy(speaker);
		if (!clues.isEmpty()) return String.join(" ", clues.stream().map(c -> c.words(nameOf(speaker))).toList());
		return scene.nextWitness(speaker).map(other -> "I know nothing about that. But " + nameOf(other) + " has been quiet of late, as if they had seen something. Ask them.")
			.orElse("I know no more than you do by now. Look at what you have, and ask yourself whom it fits.");
	}

	private Moods.Answer accuse(PlotCase now, ServerPlayer player, HistoricalFigure speaker) {
		if (now.hasAccusedOn(player.getUUID(), today())) return new Moods.Answer("You have wronged one of us today already. Nobody will listen to you before tomorrow.", List.of());
		if (!now.scene().isProven()) return new Moods.Answer("Is that all you have? Come back when you know something.", List.of());
		if (speaker.id() != now.scene().culprit()) return slander(now, player, speaker);
		if (now.scene().stage() == PlotCase.Stage.VILLAIN) {
			String words = plotOf(now.villain()).map(p -> p.confession(living.story().history())).orElse("So you know.");
			List<TalkView.Reply> replies = new ArrayList<>();
			if (!data.hasPaid(now.villain())) replies.add(new TalkView.Reply(BRIBE, "Pay me, and I saw nothing. (" + BRIBED + " emeralds)"));
			replies.add(new TalkView.Reply(FIGHT, "It ends here."));
			return new Moods.Answer(words + (data.hasPaid(now.villain()) ? " And you, of all people, took my money." : " Everyone has a price, stranger. What is yours?"), replies);
		}
		Agent.Hold hold = plotOf(now.villain()).flatMap(p -> p.agents().stream().filter(a -> a.figure() == speaker.id()).findFirst()).map(Agent::hold).orElse(Agent.Hold.FEAR);
		PlotCase next = advance(now, true).orElse(null);
		if (next == null) return new Moods.Answer("It makes no difference any more. It is over.", List.of());
		String why = switch (hold) {
			case BRIBE -> "The money was good, and I did not ask. I wish I had.";
			case FEAR -> "They know where my family sleeps. What would you have done?";
			case GRUDGE -> "They promised to settle an old score for me. I have regretted it every day since.";
			case KIN -> "It is my own blood that asked. How do you say no to that?";
		};
		return new Moods.Answer("Lower your voice, please. Yes. " + why + " " + nextStep(next), List.of(new TalkView.Reply(SPARE, "Go home, and never do it again."),
			new TalkView.Reply(GUARDS, "You can tell that to the guards.")));
	}

	private Moods.Answer slander(PlotCase now, ServerPlayer player, HistoricalFigure speaker) {
		PlotCase after = now.misled(player.getUUID(), today());
		Society.befriend(player, speaker.id(), INSULTED, "You accused me of a crime that was not mine.");
		changeStanding(player, now.scene().site(), SLANDER, false);
		if (after.wrong() < MOST_MISTAKES) {
			data.set(after);
			return new Moods.Answer("How dare you! Ask anyone here who I am. Look at what you know again, for it does not fit me.", List.of());
		}
		tell(now, "By now, everyone knows whom you are looking for. The trail of " + now.title() + " ends here.", ChatFormatting.GRAY);
		drop();
		return new Moods.Answer("How dare you! While you slander honest people, the real one has had all the time in the world.", List.of());
	}

	private Moods.Answer judge(PlotCase now, ServerPlayer player, HistoricalFigure speaker, boolean guards) {
		data.set(now.settled());
		living.turnAgent(now.villain(), speaker.id(), guards, Legends.nameOf(player));
		if (!guards) {
			Society.befriend(player, speaker.id(), GRATEFUL, "You let me go when you could have ruined me.");
			return new Moods.Answer("I will not forget this. Watch your back, for they will send someone once they hear that I talked.", List.of());
		}
		Society.befriend(player, speaker.id(), INSULTED, "You handed me to the guards.");
		changeStanding(player, homeOf(speaker.id()), BROUGHT_TO_JUSTICE, true);
		reward(player, SMALL_REWARD);
		return new Moods.Answer("Then I will tell them the same as you. They will come for you too, you know. They always send someone.", List.of());
	}

	private void changeStanding(ServerPlayer player, int site, int amount, boolean earned) {
		living.story().history().site(site).map(town -> town.ownerId() >= 0 ? town.ownerId() : town.civId()).ifPresent(civ -> {
			if (earned) Standing.earn(player, civ, amount);
			else Standing.change(player, civ, amount);
		});
	}

	private void reward(ServerPlayer player, int emeralds) {
		ItemStack reward = new ItemStack(Items.EMERALD, emeralds);
		if (!player.addItem(reward)) player.spawnAtLocation(level, reward);
	}

	// --- The end -----------------------------------------------------------------------------------------------------

	private Optional<Moods.Answer> confront(PlotCase now, ServerPlayer player, HistoricalFigure speaker, boolean bribe) {
		// The reply comes from the player's game, so it has to be earned here too.
		if (now.scene().stage() != PlotCase.Stage.VILLAIN || speaker.id() != now.villain() || !now.scene().isProven() || now.hasAccusedOn(player.getUUID(), today())) {
			return Optional.of(new Moods.Answer("I do not know what you mean.", List.of()));
		}
		if (bribe) {
			if (data.hasPaid(now.villain())) return Optional.of(new Moods.Answer("I have paid you once. That has to be enough.", List.of()));
			data.pay(now.villain());
			drop();
			reward(player, BRIBED);
			return Optional.of(new Moods.Answer("A sensible choice. We have never met, and what happens next is no business of yours.", List.of()));
		}
		Mob body = bodyOf(speaker.id(), player);
		if (body == null) return Optional.empty();
		Listening.end(player);
		draw(now, body, speaker, player);
		return Optional.empty();
	}

	/** The villain takes up arms, and those who are paid to be near do the same. */
	private void draw(PlotCase now, Mob body, HistoricalFigure villain, ServerPlayer player) {
		BlockPos at = body.blockPosition();
		float turn = body.getYRot();
		level.sendParticles(ParticleTypes.LARGE_SMOKE, body.getX(), body.getY() + 1, body.getZ(), 15, 0.3, 0.6, 0.3, 0.02);
		body.discard();
		Mob fighter = NamedCreatures.spawnBandit(level, at, villain, -1, villain.race());
		if (fighter == null) return;
		data.set(now.loose(true));
		missing = 0;
		fighter.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, turn, 0);
		fighter.setTarget(player);
		for (int i = strength().crowd(GUARDS_OF_VILLAIN); i > 0; i--) {
			BlockPos beside = SafeGround.near(level, living.story().ground(), at.getX() + (i % 2 == 0 ? 3 : -3), at.getZ() + i, 4).orElse(at);
			Mob guard = NamedCreatures.spawnBandit(level, beside, null, -1, villain.race());
			if (guard == null) continue;
			guard.setCustomName(Component.literal("Cutthroat"));
			guard.addTag(KILLER_TAG);
			guard.addTag(CUTTHROAT_TAG);
			guard.setTarget(player);
		}
		level.playSound(null, at, SoundEvents.PILLAGER_CELEBRATE, SoundSource.HOSTILE, 1.5F, 0.8F);
		player.sendSystemMessage(Component.literal(nameOf(villain.id()) + " whistles, and blades come out of the shadows!").withStyle(ChatFormatting.RED));
	}

	private void fight(PlotCase now, int ticks) {
		if (isGone(now.villain())) return;
		Mob body = level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && Inhabitants.figureId(m) == now.villain()).stream().findFirst().orElse(null);
		if (body != null && Surrender.hasSurrendered(body)) {
			ServerPlayer victor = level.players().stream().filter(p -> now.isFollowedBy(p.getUUID()))
				.min(Comparator.comparingDouble(p -> p.distanceToSqr(body))).orElse(null);
			if (victor == null) return;
			victor.sendSystemMessage(Component.literal("The guards take " + nameOf(now.villain()) + " away.").withStyle(ChatFormatting.GOLD));
			body.discard();
			win(now, victor, true);
			return;
		}
		boolean watched = living.story().place(now.scene().site()).filter(place -> level.players().stream().anyMatch(p -> LivingWorld.isIn(p, place))).isPresent();
		missing = body == null && watched ? missing + ticks : 0;
		if (missing < 30 * SECOND) return;
		// The game lost them, so they are back at home, and the trail is where it was.
		data.set(now.loose(false));
		living.disembodied(now.villain());
		living.upkeep().refresh(now.scene().site());
	}

	/** Called for every death, after it was counted among the deeds. */
	void died(LivingEntity entity, ServerPlayer killer) {
		PlotCase now = data.now().orElse(null);
		if (now == null) return;
		if (entity.entityTags().contains(KILLER_TAG) && !entity.entityTags().contains(CUTTHROAT_TAG) && killer != null) {
			search(now, killer);
			return;
		}
		int dead = Inhabitants.figureId(entity);
		if (dead < 0 || dead != now.scene().culprit() && dead != now.villain()) return;
		if (dead == now.villain()) {
			ServerPlayer victor = killer != null ? killer : level.players().stream().filter(p -> now.isFollowedBy(p.getUUID())).findFirst().orElse(null);
			if (victor != null) win(now, victor, false);
			else drop();
			return;
		}
		advance(now, false).ifPresentOrElse(next -> tell(next, nameOf(dead) + " had a letter hidden in their coat. " + nextStep(next), ChatFormatting.GOLD), this::drop);
	}

	/** Killers have their orders in writing. */
	private void search(PlotCase now, ServerPlayer killer) {
		PlotCase.Scene scene = now.scene().finding();
		if (scene.equals(now.scene())) return;
		List<Clue> before = now.scene().known();
		data.set(now.with(scene, living.seasons()));
		scene.known().stream().filter(c -> !before.contains(c)).findFirst().ifPresent(clue ->
			killer.sendSystemMessage(Component.literal("The killer carried a note about whoever sent them. " + clue.note()).withStyle(ChatFormatting.GOLD)));
	}

	/** The plot is over, and those who were held for it go home. */
	private void win(PlotCase now, ServerPlayer victor, boolean alive) {
		StoryLevel story = living.story();
		Plot plot = plotOf(now.villain()).orElse(null);
		String villain = nameOf(now.villain());
		int site = now.scene().stage() == PlotCase.Stage.VILLAIN ? now.scene().site() : homeOf(now.villain());
		drop();
		StoryData told = StoryData.of(level);
		told.add(new Deed(Deed.Kind.EXPOSED, now.villain(), site, story.year(), Legends.nameOf(victor)));
		level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.entityTags().contains(CUTTHROAT_TAG)).forEach(m -> {
			m.setTarget(null);
			level.sendParticles(ParticleTypes.POOF, m.getX(), m.getY() + 1, m.getZ(), 10, 0.3, 0.6, 0.3, 0.02);
			m.discard();
		});
		int captives = 0;
		Set<Integer> grateful = new HashSet<>();
		for (HistoricalFigure figure : story.world().figures()) {
			if (figure.fields().getInt(History.CAPTIVE) != now.villain() || !figure.isAlive()) continue;
			captives++;
			Society.befriend(victor, figure.id(), THANKS_OF_FAMILY, "You brought down the one who kept me in the dark.");
			Society.tiesOf(level, figure.id()).stream().filter(t -> t.kind() != Tie.Kind.GRUDGE && grateful.add(t.other())).forEach(t ->
				Society.befriend(victor, t.other(), THANKS_OF_FAMILY, "You brought " + nameOf(figure.id()) + " back to me."));
		}
		if (plot != null && plot.plan() == Plan.REVENGE) Society.befriend(victor, plot.target(), THANKS_OF_FAMILY, "I would be dead if not for you.");
		changeStanding(victor, site, THANKS, true);
		// The first town that suffered is as thankful as the one that hid the villain.
		if (!now.links().isEmpty() && homeOf(now.links().getFirst()) != site) changeStanding(victor, homeOf(now.links().getFirst()), THANKS / 2, true);
		victor.giveExperiencePoints(EXPERIENCE);
		reward(victor, REWARD);
		tell(now, "The plot is over. " + villain + " had wanted " + (plot == null ? "too much" : plot.plan().goal(story.history(), plot.target())) + "."
			+ (captives == 0 ? "" : captives == 1 ? " The one they held captive is on the way home." : " Those they held captive are on their way home.")
			+ " You are given " + REWARD + " emeralds.", ChatFormatting.GREEN);
		living.exposeVillain(now.villain(), site, alive, Legends.nameOf(victor));
	}

	/** Someone else may follow the trail to its end. */
	void forget(ServerPlayer player) { data.now().filter(c -> c.isFollowedBy(player.getUUID())).ifPresent(c -> data.set(c.leftBy(player.getUUID()))); }

	// --- For the journal ---------------------------------------------------------------------------------------------

	/** What this player knows, or null if they follow no trail. */
	AdventurerView.Inquiry inquiry(ServerPlayer player) {
		PlotCase now = data.now().filter(c -> c.isFollowedBy(player.getUUID())).orElse(null);
		if (now == null) return null;
		PlotCase.Scene scene = now.scene();
		List<String> links = new ArrayList<>();
		for (int i = 0; i < now.links().size(); i++) links.add(nameOf(now.links().get(i)) + (i == 0 ? " did it." : " paid for it."));
		String town = Names.title(living.story().history().siteName(scene.site()));
		String wanted = now.loose() ? nameOf(now.villain()) + " is behind it all, and fights to get away." : switch (scene.stage()) {
			case HAND -> "Someone in this town did it. Who?";
			case LIEUTENANT -> "Someone in this town paid for it. Who?";
			case VILLAIN -> "Someone in this town gave the orders. Who?";
		};
		return new AdventurerView.Inquiry(now.title(), links, wanted, town, living.story().place(scene.site()).map(p -> direction(player, p)).orElse(""),
			scene.known().stream().map(Clue::note).toList(), (int) scene.asked().stream().filter(scene.people()::contains).count(), scene.people().size(), now.motive());
	}

	/** Where this player's trail leads, for the compass. Empty once they are there. */
	Optional<StoryLevel.PlacedSite> goal(ServerPlayer player) {
		return data.now().filter(c -> c.isFollowedBy(player.getUUID())).flatMap(c -> living.story().place(c.scene().site())).filter(p -> !LivingWorld.isIn(player, p));
	}

	/** The one this player is talking to. */
	private Mob bodyOf(int figure, ServerPlayer player) {
		return level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == figure).stream()
			.min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
	}

	private String nameOf(int figure) { return Names.title(living.story().history().figureName(figure)); }

	private void tell(PlotCase now, String line, ChatFormatting color) {
		for (ServerPlayer player : level.players()) {
			UUID id = player.getUUID();
			if (now.isFollowedBy(id)) player.sendSystemMessage(Component.literal(line).withStyle(color));
		}
	}
}
