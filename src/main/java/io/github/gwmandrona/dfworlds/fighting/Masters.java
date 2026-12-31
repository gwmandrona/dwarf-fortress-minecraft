package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;

/** Those who teach a style, what they ask for it, and how word of them gets around. */
public final class Masters {
	/** Starts the id of every reply about it. */
	private static final String STYLE = "style";
	private static final String TALE = STYLE + ":tale", ACCEPT = STYLE + ":accept", LEARN = STYLE + ":learn", DUEL = STYLE + ":duel";
	private static final double ARENA = 32;
	private static final int THERE = 40, LIKED = 6;
	/** One in so many rumors is about a style somewhere else. */
	private static final int FAR_RUMOR = 4;

	private Masters() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (source.getEntity() instanceof ServerPlayer player && victim instanceof Mob mob && CreatureModule.isDfLevel(player.level())) {
				felled(player, mob, source.getDirectEntity() instanceof AbstractArrow);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 40 == 0) {
				server.getPlayerList().getPlayers().forEach(Masters::travel);
			}
		});
	}

	// --- Who teaches ---------------------------------------------------------------------------------------------------------

	/** Whoever teaches a style now and would talk to a stranger, or nobody. */
	static Optional<HistoricalFigure> of(ServerLevel level, School school) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null || school.race().equals("GOBLIN") || story.place(school.home()).filter(place -> !place.plan().fate().kind().ruined()).isEmpty()) {
			return Optional.empty();
		}
		return Schools.master(school, StoryModule.peopleOf(level, story, school.home()).stream().filter(NamedCreatures::isCitizen).toList(), story.year());
	}

	/** The style that somebody teaches, if they teach one. */
	public static Optional<School> taughtBy(ServerLevel level, HistoricalFigure figure, int home) {
		return Fighting.schools(level).at(home).stream().filter(school -> of(level, school).filter(figure::equals).isPresent()).findFirst();
	}

	private static int civilizationOf(StoryLevel story, int site) {
		return story.history().site(site).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1);
	}

	/** What really has to be done: nobody can duel somebody who is not there any more. */
	private static Demand demand(ServerLevel level, School school, int lesson) {
		Demand demand = school.before(lesson);
		return demand == Demand.RIVAL && rivalOf(level, school).isEmpty() ? Demand.DUEL : demand;
	}

	private static Optional<School> rivalOf(ServerLevel level, School school) {
		return Fighting.schools(level).of(school.rival()).filter(rival -> of(level, rival).isPresent());
	}

	private static String nameOf(ServerLevel level, School school) {
		return of(level, school).map(f -> Names.title(f.name())).orElse("its master");
	}

	private static String siteName(ServerLevel level, int site) {
		return StoryModule.storyOf(level).map(story -> Names.title(story.history().siteName(site))).orElse("a far place");
	}

	private static String times(int count) {
		return count == 1 ? "once" : count == 2 ? "twice" : count + " times";
	}

	// --- Talking to them -------------------------------------------------------------------------------------------------------

	/** What a player can say to this person about it. */
	public static Optional<TalkView.Reply> reply(ServerPlayer player, HistoricalFigure speaker, int home) {
		return taughtBy(player.level(), speaker, home).map(school -> new TalkView.Reply(STYLE, Fighting.peek(player).pupil(school.founder()).lessons() == 0 ? "They say you teach a way to fight." : "About " + school.name() + "."));
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	public static Answer answer(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home, String id) {
		if (!id.equals(STYLE) && !id.startsWith(STYLE + ":")) {
			return null;
		}
		ServerLevel level = player.level();
		School school = taughtBy(level, speaker, home).orElse(null);
		if (school == null) {
			return new Answer("I teach nobody.", null);
		}
		hear(player, school, false);
		if (Necromancers.isNecromancer(player)) {
			return new Answer("I smell graves on you. What I know is not for hands that wake the dead.", null);
		}
		if (Standing.rank(player, civilizationOf(story, home)).compareTo(Reputation.Rank.STRANGER) < 0) {
			return new Answer("My people have no reason to trust you, and I will not teach you how to beat them. Make up for what you did.", null);
		}
		return switch (id) {
			case TALE -> new Answer(school.tale() + " It is called " + school.name() + ", and it is for " + school.weapon().plural() + ". It has two moves, " + school.first().title() + " and "
				+ school.second().title() + ", and a stance, " + school.stance().title() + ".", usual(level, player, school));
			case ACCEPT -> {
				if (isOpen(level, player, school)) {
					Fighting.change(player, training -> training.accept(school));
					mark(player, school);
				}
				yield new Answer("Good. " + task(level, player, school), usual(level, player, school));
			}
			case LEARN -> learn(level, player, school, speaker);
			case DUEL -> duel(level, player, school, speaker);
			default -> new Answer(greeting(level, player, school), usual(level, player, school));
		};
	}

	private static boolean isOpen(ServerLevel level, ServerPlayer player, School school) {
		Training training = Fighting.peek(player);
		Training.Pupil pupil = training.pupil(school.founder());
		return pupil.lessons() < School.LESSONS && training.practiceLeft(school) == 0 && !pupil.accepted() && school.before(pupil.lessons()) != null;
	}

	private static String greeting(ServerLevel level, ServerPlayer player, School school) {
		Training training = Fighting.peek(player);
		Training.Pupil pupil = training.pupil(school.founder());
		if (pupil.lessons() >= School.LESSONS) {
			return "There is nothing more that I can show you. Now it is up to you what " + school.name() + " becomes.";
		}
		if (training.isReady(school)) {
			return pupil.lessons() == 0 ? "You have earned it. Shall we begin?" : "I can see that you have practiced. Shall we go on?";
		}
		if (training.practiceLeft(school) > 0) {
			return "Not yet. Use " + school.first().title() + " " + times(training.practiceLeft(school)) + " more, against somebody who means it. Then come back.";
		}
		if (pupil.accepted()) {
			return task(level, player, school);
		}
		String rival = pupil.lessons() == 0 && school.rival() >= 0 && training.pupil(school.rival()).lessons() > 0
			? "So you come from " + Fighting.schools(level).of(school.rival()).map(School::name).orElse("others") + "? We will have to get that out of you. " : "";
		return rival + (pupil.lessons() == 0 ? "I teach " + school.name() + ", for " + school.weapon().plural() + ". But not everybody. " : "One thing is left, and I do not give it away. ") + ask(level, school, pupil.lessons());
	}

	private static String ask(ServerLevel level, School school, int lesson) {
		return switch (demand(level, school, lesson)) {
			case DUEL -> lesson == 0 ? "Beat me in a duel, and I will take you." : "Beat me in a duel. Then we are done.";
			case HUNT -> "Bring down " + Demand.HUNT.count() + " enemies with " + school.weapon().one() + " first. I want to see whether you can fight at all.";
			case JOURNEY -> "Go to " + siteName(level, school.journey()) + " and stand where our founder stood. Then you will understand what I am talking about.";
			case RIVAL -> rivalOf(level, school).map(rival -> nameOf(level, rival) + " in " + siteName(level, rival.home()) + " teaches " + rival.name() + ", and laughs at us. Win a duel against them.").orElse("");
			case CHAMPIONS -> "Bring down " + Demand.CHAMPIONS.count() + " enemies who know moves themselves. You see it when they are about to use one.";
		};
	}

	private static List<TalkView.Reply> usual(ServerLevel level, ServerPlayer player, School school) {
		List<TalkView.Reply> replies = new ArrayList<>();
		Training training = Fighting.peek(player);
		if (training.isReady(school)) {
			replies.add(new TalkView.Reply(LEARN, "I am ready. Teach me."));
		} else if (isOpen(level, player, school)) {
			replies.add(new TalkView.Reply(ACCEPT, "I will do it."));
		}
		replies.add(new TalkView.Reply(DUEL, "I challenge you to a duel."));
		replies.add(new TalkView.Reply(TALE, "What is " + school.name() + "?"));
		return replies;
	}

	private static Answer learn(ServerLevel level, ServerPlayer player, School school, HistoricalFigure speaker) {
		if (!Fighting.peek(player).isReady(school)) {
			return new Answer(greeting(level, player, school), usual(level, player, school));
		}
		int lesson = Fighting.peek(player).pupil(school.founder()).lessons();
		teach(player, school);
		Society.befriend(player, speaker.id(), LIKED, "You learned from me.");
		String words = switch (lesson) {
			case 0 -> "This is " + school.first().title() + ". " + school.first().about() + " Use it " + times(Training.PRACTICE) + " against somebody who means it, and come back.";
			case 1 -> "Now you know how to move. But what do you do in between? This is how we stand, " + school.stance().title() + ". " + school.stance().about();
			default -> "And this is the last thing I can teach you, " + school.second().title() + ". " + school.second().about() + " Whoever fights only with what they learned here collects their strength faster.";
		};
		return new Answer(words, usual(level, player, school));
	}

	private static Answer duel(ServerLevel level, ServerPlayer player, School school, HistoricalFigure speaker) {
		Villager body = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(ARENA), v -> v.isAlive() && NamedCreatures.figureId(v) == speaker.id()).stream().findFirst().orElse(null);
		if (body == null || body.isBaby() || Duels.isDueling(body) || Duels.isDueling(player) || StoryModule.isUnderAttack(level, player.blockPosition())) {
			return new Answer("Not now.", null);
		}
		if (player.getHealth() < player.getMaxHealth() * 0.6F) {
			return new Answer("You can hardly stand. Come back when you are well.", null);
		}
		Duels.begin(body, player, school, won -> fought(player, school, won));
		return new Answer("Then let us see. We stop before anybody dies. Watch what I do before I strike, and get out of the way.", List.of());
	}

	/** A duel with the master of this style is over. */
	static void fought(ServerPlayer player, School school, boolean won) {
		ServerLevel level = player.level();
		if (!won) {
			player.sendSystemMessage(Component.literal(nameOf(level, school) + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal("Good, but not good enough. Rest, and try again.").withStyle(ChatFormatting.WHITE)));
			return;
		}
		Progress.did(player, Milestone.WON_DUEL);
		player.sendSystemMessage(Component.literal(nameOf(level, school) + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal("Enough! I yield. That was well fought.").withStyle(ChatFormatting.WHITE)));
		for (School other : Fighting.schools(level).all()) {
			Training.Pupil pupil = Fighting.peek(player).pupil(other.founder());
			if (!pupil.accepted() || pupil.lessons() >= School.LESSONS) {
				continue;
			}
			Demand asked = other.before(pupil.lessons()), real = demand(level, other, pupil.lessons());
			if (other.founder() == school.founder() && real == Demand.DUEL || asked == Demand.RIVAL && other.rival() == school.founder()) {
				progress(player, other, asked);
			}
		}
	}

	// --- What they ask for -------------------------------------------------------------------------------------------------------

	private static void progress(ServerPlayer player, School school, Demand demand) {
		Training.Pupil before = Fighting.peek(player).pupil(school.founder());
		if (!before.accepted() || before.done() >= demand.count() || school.before(before.lessons()) != demand) {
			return;
		}
		boolean[] last = {false};
		Fighting.change(player, training -> last[0] = training.progress(school, demand));
		if (last[0]) {
			player.sendSystemMessage(Component.literal("You did what " + school.name() + " asks for. " + Names.sentences(nameOf(player.level(), school)) + " waits for you in " + siteName(player.level(), school.home()) + ".").withStyle(ChatFormatting.GREEN));
			player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.4F);
		} else {
			FightingPayloads.call(player, before.done() + 1 + " of " + demand.count(), 0xF0D080);
		}
	}

	private static void felled(ServerPlayer player, Mob mob, boolean shot) {
		if (!(mob instanceof Enemy) && mob.getTarget() != player) {
			return;
		}
		Weapon main = Fighting.weaponOf(player.getMainHandItem());
		boolean shield = Fighting.weaponOf(player.getOffhandItem()) == Weapon.SHIELD || main == Weapon.SHIELD;
		boolean skilled = Foes.isSkilled(mob);
		for (School school : Fighting.schools(player.level()).all()) {
			Training.Pupil pupil = Fighting.peek(player).pupil(school.founder());
			if (!pupil.accepted() || pupil.lessons() >= School.LESSONS) {
				continue;
			}
			Demand demand = school.before(pupil.lessons());
			if (demand == Demand.CHAMPIONS && skilled || demand == Demand.HUNT && (school.weapon() == Weapon.SHIELD ? shield : school.weapon() == main && main.isRanged() == shot)) {
				progress(player, school, demand);
			}
		}
		if (skilled && NamedCreatures.figureId(mob) >= 0 && player.getRandom().nextInt(4) == 0) {
			ItemStack manual = ManualItem.any(player.level(), new Random(player.getRandom().nextLong()));
			if (!manual.isEmpty()) {
				mob.spawnAtLocation(player.level(), manual);
			}
		}
	}

	/** Some go on a journey for a lesson. */
	private static void travel(ServerPlayer player) {
		if (!CreatureModule.isDfLevel(player.level()) || Fighting.peek(player).schools().values().stream().noneMatch(Training.Pupil::accepted)) {
			return;
		}
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			return;
		}
		for (School school : Fighting.schools(player.level()).all()) {
			Training.Pupil pupil = Fighting.peek(player).pupil(school.founder());
			if (pupil.accepted() && pupil.done() == 0 && school.before(pupil.lessons()) == Demand.JOURNEY
					&& story.place(school.journey()).filter(place -> place.distance(player.getBlockX(), player.getBlockZ()) <= THERE).isPresent()) {
				unmark(player, place(school));
				progress(player, school, Demand.JOURNEY);
			}
		}
	}

	// --- Lessons -----------------------------------------------------------------------------------------------------------------

	/** The next lesson, from a master or out of a manual. */
	static void teach(ServerPlayer player, School school) {
		int lesson = Fighting.peek(player).pupil(school.founder()).lessons();
		String[] subject = {""};
		Fighting.change(player, training -> subject[0] = training.teach(school));
		learned(player, subject[0], lesson == 1 ? school.stance().about() : (lesson == 0 ? school.first() : school.second()).about());
		Progress.did(player, Milestone.LEARNED_MOVE);
		if (lesson == School.LESSONS - 1) {
			Progress.did(player, Milestone.LEARNED_STYLE);
			unmark(player, label(school));
		}
	}

	/** Tells a player about something new. */
	static void learned(ServerPlayer player, String title, String about) {
		player.sendSystemMessage(Component.literal("Learned: " + title + ". ").withStyle(ChatFormatting.GOLD).append(Component.literal(about).withStyle(ChatFormatting.WHITE)));
		FightingPayloads.call(player, "Learned " + title, 0xF0D080);
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.2F);
	}

	/** A move has worked. */
	static void practiced(ServerPlayer player, Move move, boolean better) {
		Training training = Fighting.peek(player);
		if (better) {
			player.sendSystemMessage(Component.literal(move.title() + ": " + Training.nameOf(training.rank(move))).withStyle(ChatFormatting.GOLD));
		}
		for (School school : Fighting.schools(player.level()).all()) {
			int lessons = training.pupil(school.founder()).lessons();
			if (school.first() == move && lessons > 0 && lessons < School.LESSONS && training.uses().getOrDefault(move, 0) == Training.PRACTICE * lessons) {
				player.sendSystemMessage(Component.literal("You have practiced enough for the next lesson in " + school.name() + ".").withStyle(ChatFormatting.GREEN));
			}
		}
	}

	// --- Word gets around ----------------------------------------------------------------------------------------------------------

	/** For whoever asks about rumors: a style that is taught here, or now and then one from far away. Null if there is nothing new. */
	public static String hearsay(ServerPlayer player, StoryLevel story, int home) {
		ServerLevel level = player.level();
		Set<Integer> heard = Fighting.peek(player).heard();
		List<School> news = Fighting.schools(level).all().stream().filter(school -> !heard.contains(school.founder()) && story.place(school.home()).isPresent()).toList();
		School here = news.stream().filter(school -> school.home() == home && of(level, school).isPresent()).findFirst().orElse(null);
		if (here != null) {
			hear(player, here, true);
			return nameOf(level, here) + " lives here, and teaches " + here.name() + ", a way to fight with " + here.weapon().plural() + ". Not to everybody, though.";
		}
		if (news.isEmpty() || level.getRandom().nextInt(FAR_RUMOR) != 0) {
			return null;
		}
		School far = news.stream().min(Comparator.comparingDouble(school -> away(player, story, school))).orElseThrow();
		hear(player, far, true);
		StoryLevel.PlacedSite place = story.place(far.home()).orElseThrow();
		String where = siteName(level, far.home()) + ", " + Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ());
		return of(level, far).isPresent() ? "Have you heard of " + far.name() + "? They fight with " + far.weapon().plural() + " like nobody else. " + nameOf(level, far) + " teaches it in " + where + "."
			: "Once there was a style for " + far.weapon().plural() + ", " + far.name() + ". It comes from " + where + ". Nobody teaches it to strangers now, but they say there are manuals.";
	}

	private static double away(ServerPlayer player, StoryLevel story, School school) {
		return story.place(school.home()).map(place -> Math.hypot(place.centerX() - player.getX(), place.centerZ() - player.getZ())).orElse(Double.MAX_VALUE);
	}

	private static void hear(ServerPlayer player, School school, boolean mark) {
		if (Fighting.peek(player).heard().contains(school.founder())) {
			return;
		}
		Fighting.change(player, training -> training.hear(school.founder()));
		Progress.did(player, Milestone.HEARD_OF_STYLE);
		if (mark && of(player.level(), school).isPresent()) {
			pin(player, label(school), school.home(), false);
		}
	}

	private static String label(School school) {
		return school.title();
	}

	private static String place(School school) {
		return "For " + school.name();
	}

	private static void mark(ServerPlayer player, School school) {
		Demand demand = demand(player.level(), school, Fighting.peek(player).pupil(school.founder()).lessons());
		if (demand == Demand.JOURNEY) {
			pin(player, place(school), school.journey(), true);
		} else if (demand == Demand.RIVAL) {
			rivalOf(player.level(), school).ifPresent(rival -> hear(player, rival, true));
		}
	}

	private static void pin(ServerPlayer player, String name, int site, boolean followed) {
		String label = name.length() > MapMarker.LONGEST_NAME ? name.substring(0, MapMarker.LONGEST_NAME) : name;
		MapMarkers markers = MapMarkers.of(player.level());
		if (markers.of(player.getUUID()).stream().noneMatch(marker -> marker.name().equals(label))) {
			StoryModule.storyOf(player.level()).flatMap(story -> story.place(site)).ifPresent(at ->
				markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, label, at.centerX(), at.gateY() + 1, at.centerZ(), MapMarker.Color.LIGHT_BLUE, followed)));
		}
	}

	private static void unmark(ServerPlayer player, String name) {
		String label = name.length() > MapMarker.LONGEST_NAME ? name.substring(0, MapMarker.LONGEST_NAME) : name;
		MapMarkers markers = MapMarkers.of(player.level());
		List.copyOf(markers.of(player.getUUID())).stream().filter(marker -> marker.name().equals(label)).forEach(marker -> markers.remove(player.getUUID(), marker.id()));
	}

	// --- For the pages ---------------------------------------------------------------------------------------------------------------

	/** What comes next, in one or two sentences. */
	private static String task(ServerLevel level, ServerPlayer player, School school) {
		Training training = Fighting.peek(player);
		Training.Pupil pupil = training.pupil(school.founder());
		boolean taught = of(level, school).isPresent();
		String master = nameOf(level, school);
		if (pupil.lessons() >= School.LESSONS) {
			return "You have learned all of it.";
		}
		if (training.practiceLeft(school) > 0) {
			return "Use " + school.first().title() + " " + times(training.practiceLeft(school)) + " more in a fight.";
		}
		if (!taught) {
			return pupil.lessons() == 0 ? "Nobody teaches it to strangers. Look for a manual in ruins, or on leaders who use moves." : "Read on in the manual.";
		}
		if (training.isReady(school)) {
			return "Go to " + master + " for the next lesson.";
		}
		if (!pupil.accepted()) {
			return "Ask " + master + " to teach you.";
		}
		return switch (demand(level, school, pupil.lessons())) {
			case DUEL -> "Win a duel against " + master + ".";
			case HUNT -> "Bring down " + Demand.HUNT.count() + " enemies with " + school.weapon().one() + ". So far: " + pupil.done() + ".";
			case JOURNEY -> "Go to " + siteName(level, school.journey()) + ", where the founder fought.";
			case RIVAL -> rivalOf(level, school).map(rival -> "Win a duel against " + nameOf(level, rival) + " in " + siteName(level, rival.home()) + ".").orElse("");
			case CHAMPIONS -> "Bring down " + Demand.CHAMPIONS.count() + " enemies who use moves. So far: " + pupil.done() + ".";
		};
	}

	/** Every style that the player has heard of. */
	static List<FightingPayloads.Style> styles(ServerPlayer player) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		Training training = Fighting.peek(player);
		if (story == null || training.heard().isEmpty()) {
			return List.of();
		}
		return Fighting.schools(level).all().stream().filter(school -> training.heard().contains(school.founder()))
			.sorted(Comparator.comparingInt((School school) -> -training.pupil(school.founder()).lessons()).thenComparingDouble(school -> away(player, story, school))).map(school -> {
				String where = siteName(level, school.home()) + story.place(school.home()).map(place -> ", " + Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ())).orElse("");
				return new FightingPayloads.Style(school.title(), school.weapon(), school.first(), school.stance(), school.second(), Names.title(story.history().figureName(school.founder())), Names.race(school.race()),
					where, of(level, school).map(f -> Names.title(f.name())).orElse(""), school.tale(), training.pupil(school.founder()).lessons(), task(level, player, school), training.isReady(school));
			}).toList();
	}

	/** For the journal: who teaches in a town that the player has been to. */
	public static List<String> describe(ServerPlayer player, int site) {
		return Fighting.schools(player.level()).at(site).stream().filter(school -> Fighting.peek(player).heard().contains(school.founder()))
			.flatMap(school -> of(player.level(), school).map(f -> Names.title(f.name()) + " teaches " + school.name() + " here, for " + school.weapon().plural() + ".").stream()).toList();
	}

	/** For the journal: what the player has said they would do for a master. */
	public static List<AdventurerView.Promise> promises(ServerPlayer player, StoryLevel story) {
		Training training = Fighting.peek(player);
		return Fighting.schools(player.level()).all().stream().filter(school -> training.pupil(school.founder()).accepted() && training.pupil(school.founder()).lessons() < School.LESSONS && of(player.level(), school).isPresent()).map(school -> {
			boolean ready = training.isReady(school);
			Demand demand = demand(player.level(), school, training.pupil(school.founder()).lessons());
			int to = !ready && demand == Demand.JOURNEY ? school.journey() : !ready && demand == Demand.RIVAL ? rivalOf(player.level(), school).map(School::home).orElse(school.home()) : school.home();
			String direction = story.place(to).map(p -> Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
			return new AdventurerView.Promise("Learn " + school.name(), nameOf(player.level(), school), siteName(player.level(), school.home()), task(player.level(), player, school),
				ready ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, to, direction);
		}).toList();
	}

	/** Nothing should happen by chance to a master, or their town, while a player learns there. */
	public static void shield(ServerLevel level, Set<Integer> sites, Set<Integer> figures) {
		for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
			Training training = Fighting.peek(player);
			training.schools().forEach((founder, pupil) -> {
				if (pupil.lessons() > 0 && pupil.lessons() < School.LESSONS || pupil.accepted()) {
					Fighting.schools(level).of(founder).ifPresent(school -> {
						sites.add(school.home());
						of(level, school).ifPresent(master -> figures.add(master.id()));
					});
				}
			});
		}
	}
}
