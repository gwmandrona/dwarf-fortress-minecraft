package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.kitchen.Cookbook;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.kitchen.Recipe;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.season.Act;
import io.github.gwmandrona.dfworlds.season.Calendar;
import io.github.gwmandrona.dfworlds.season.Festival;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Holidays in towns. Each town has one in every season, at a time that only depends on the calendar. The people gather in
 * the square, eat, dance and compete, and players can join them. Hungry towns and towns at war do not celebrate.
 */
public final class Festivities {
	/** Starts the id of every reply about it. */
	private static final String FESTIVAL = "festival.";
	private static final String ASK = FESTIVAL + "ask", EAT = FESTIVAL + "eat", RACE = FESTIVAL + "race", THROW = FESTIVAL + "throw", PLACE = FESTIVAL + "place";
	/** Time of day at which people go home, long after they usually would. */
	private static final int LATE = 18_000, MORNING = 23_500, DARK = 13_000;
	private static final int DAY = 24_000;
	/** Ticks that a procession takes. */
	private static final int PARADE = 1_200;
	/** Hops that make a dance, and who is close enough to see it. */
	private static final int STEPS = 12;
	private static final double SQUARE = 9, NEAR = 24;
	/** Ticks between two things that somebody says to the whole square. */
	private static final int SPEECHES = 600;
	/** World tiles that word of a festival travels, and ticks before it begins. */
	private static final int HEARSAY = 12, SOON = 12_000;

	/** Somewhere to be at a festival. @param stay in ticks */
	public record Spot(Vec3 at, Vec3 focus, int stay) {
	}

	private static final class Dancer {
		int steps;
		boolean low = true;
	}

	private final LivingWorld living;
	private final ServerLevel level;
	private final FestivalData data;
	private final Calendar calendar;
	private final Contests contests;
	private final Map<UUID, Dancer> dancers = new HashMap<>();

	Festivities(LivingWorld living, ServerLevel level, FestivalData data, Calendar calendar) {
		this.living = living;
		this.level = level;
		this.data = data;
		this.calendar = calendar;
		contests = new Contests(living, level, data);
	}

	Contests contests() { return contests; }

	// --- When ----------------------------------------------------------------------------------------------------------------

	private boolean isAllowed() { return living.canGoOn() && level.getGameRules().get(HistoryRules.FESTIVALS); }

	/** What this town celebrates in this season, whether or not it is time for it. Empty for places that have no holidays. */
	Optional<Festival> planned(int site) {
		StoryLevel.PlacedSite place = living.story().place(site).orElse(null);
		if (!isAllowed() || place == null || place.plan().fate().kind() != SiteFate.Kind.STANDING || Outlaws.isCamp(place.site()) || Outlaws.isRefuge(place.site())
			|| SiteFate.isMysterious(place.site()) || StoryData.of(level).founding(site).isPresent()) return Optional.empty();
		int group = place.site().ownerId() >= 0 ? place.site().ownerId() : place.site().civId(), civ = Standing.peopleOf(level, group);
		String race = living.story().history().entity(civ).or(() -> living.story().history().entity(group)).map(Entity::race).orElse("").toUpperCase(Locale.ROOT);
		if (!List.of("DWARF", "HUMAN", "ELF").contains(race)) return Optional.empty();
		Festival festival = calendar.festival(site, civ, race, living.story().year(), Season.of(living.seasons()));
		// Nobody runs through narrow halls.
		if (!place.plan().underground() || !festival.has(Act.RACE)) return Optional.of(festival);
		List<Act> acts = festival.acts().stream().map(a -> a == Act.RACE ? Act.THROWING : a).distinct().toList();
		return Optional.of(new Festival(site, festival.name(), festival.year(), festival.season(), acts, festival.ancient(), festival.origin()));
	}

	private boolean isTime(int site) {
		return data.isCalled(site, level.getGameTime())
			|| Calendar.isOn(site, living.story().year(), Season.of(living.seasons()), living.seasonAge(), living.seasonTicks());
	}

	private boolean isCalledOff(int site) {
		return living.shortageAt(site).filter(s -> s.ware() == Ware.FOOD).isPresent() || living.raids().isAttacked(site);
	}

	/** What this town celebrates right now. */
	Optional<Festival> at(int site) { return isAllowed() && isTime(site) && !isCalledOff(site) ? planned(site) : Optional.empty(); }

	/** The festival in the town that this player is in. */
	Optional<Festival> near(ServerPlayer player) {
		return player.level() != level ? Optional.empty() : living.story().placeAt(player.getBlockX(), player.getBlockZ()).flatMap(p -> at(p.site().id()));
	}

	/** Ticks until it begins, or -1 if it is over for this season. */
	private int until(int site) {
		int length = living.seasonTicks();
		return length == 0 ? -1 : Math.max(-1, Calendar.start(site, living.story().year(), Season.of(living.seasons()), length) - living.seasonAge());
	}

	/** For the command, and for tests. Gives what the town celebrates, for a day. */
	Optional<Festival> call(int site) {
		if (planned(site).isEmpty() || isCalledOff(site)) return Optional.empty();
		data.call(site, level.getGameTime() + DAY);
		return at(site);
	}

	// --- What it looks like ----------------------------------------------------------------------------------------------------

	/** Decks out the square, or clears it again. */
	void update(StoryLevel story, StoryLevel.PlacedSite place) {
		int site = place.site().id();
		Festival festival = at(site).orElse(null);
		FestivalData.Fair fair = data.fair(site);
		if ((fair == null ? "" : fair.key()).equals(festival == null ? "" : festival.key())) return;
		if (fair != null) Fairground.clear(level, fair);
		data.put(site, festival == null ? null : Fairground.show(level, story, place, festival));
		if (festival == null) return;
		data.forgetBefore(festival.year());
		for (Villager villager : guests(place)) {
			if (Inhabitants.figureId(villager) >= 0) Society.feel(level, Inhabitants.figureId(villager), "festival", Names.sentences("I wait all season for " + festival.within() + "."), 10, 3);
		}
	}

	private List<Villager> guests(StoryLevel.PlacedSite place) {
		BlockPos middle = Spoils.ground(living.story(), place, 0, 0);
		return level.getEntitiesOfClass(Villager.class, new AABB(middle).inflate(SQUARE, 5, SQUARE), v -> v.isAlive() && !v.isSleeping());
	}

	/** Where someone in this town could go now to celebrate. */
	Optional<Spot> spotFor(int site, int figure) {
		StoryLevel.PlacedSite place = living.story().place(site).orElse(null);
		Festival festival = at(site).orElse(null);
		int time = (int) Math.floorMod(level.getDefaultClockTime(), (long) DAY);
		if (place == null || festival == null || time > LATE && time < MORNING) return Optional.empty();
		var random = level.getRandom();
		Vec3 pole = Vec3.atBottomCenterOf(Spoils.ground(living.story(), place, 0, 0)).add(0, 2, 0);
		int edge = place.plan().underground() ? 4 : 6;
		if (festival.has(Act.PROCESSION) && level.getGameTime() % (4 * PARADE) < PARADE) {
			// Everybody follows the one before them around the square.
			double angle = (level.getGameTime() % PARADE + 60) / (double) PARADE * 6 * Math.PI - Math.floorMod(figure, 12) * 0.35;
			return spot(place, (int) Math.round(Math.cos(angle) * (edge - 1)), (int) Math.round(Math.sin(angle) * (edge - 1)), pole, 1);
		}
		double angle = random.nextDouble() * 2 * Math.PI;
		return switch (random.nextInt(5)) {
			// Around the pole, by one of the tables, or in the crowd.
			case 0, 1, 2 -> spot(place, (int) Math.round(Math.cos(angle) * Fairground.RING), (int) Math.round(Math.sin(angle) * Fairground.RING), pole, 500);
			case 3 -> random.nextBoolean() ? spot(place, random.nextInt(5) - 2, edge, pole.add(0, 0, edge + 1), 300) : spot(place, edge, random.nextInt(5) - 2, pole.add(edge + 1, 0, 0), 300);
			default -> spot(place, (int) Math.round(Math.cos(angle) * (edge - 1)), (int) Math.round(Math.sin(angle) * (edge - 1)), pole, 400);
		};
	}

	/** Somewhere on the square, unless something is in the way there. */
	Optional<Spot> spot(StoryLevel.PlacedSite place, int dx, int dz, Vec3 focus, int stay) {
		BlockPos at = Spoils.ground(living.story(), place, dx, dz);
		if (!isFree(at) || !isFree(at.above())) return Optional.empty();
		return Optional.of(new Spot(Vec3.atBottomCenterOf(at), focus, stay));
	}

	private boolean isFree(BlockPos pos) { return level.getFluidState(pos).isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty(); }

	/** Call in every tick. */
	void tick() {
		contests.tick();
		if (level.players().isEmpty() || !isAllowed()) return;
		long now = level.getGameTime();
		for (ServerPlayer player : level.players()) {
			if (now % 2 != 0 || player.isSpectator()) continue;
			near(player).ifPresentOrElse(festival -> dance(player, festival), () -> dancers.remove(player.getUUID()));
		}
		if (now % 10 != 0) return;
		for (StoryLevel.PlacedSite place : living.story().places()) {
			if (level.players().stream().noneMatch(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + 48)) continue;
			at(place.site().id()).ifPresent(festival -> celebrate(place, festival, now));
		}
	}

	private void celebrate(StoryLevel.PlacedSite place, Festival festival, long now) {
		BlockPos middle = Spoils.ground(living.story(), place, 0, 0);
		if (!level.isLoaded(middle)) return;
		var random = level.getRandom();
		List<Villager> guests = guests(place);
		for (Villager guest : guests) {
			double away = Math.hypot(guest.getX() - middle.getX() - 0.5, guest.getZ() - middle.getZ() - 0.5);
			if (Math.abs(away - Fairground.RING) > 1.2 || !guest.onGround() || !Routines.isStill(guest)) continue;
			if (random.nextInt(3) == 0) guest.getJumpControl().jump();
			if (random.nextInt(8) == 0) level.sendParticles(ParticleTypes.NOTE, guest.getX(), guest.getEyeY() + 0.7, guest.getZ(), 0, random.nextInt(24) / 24.0, 0, 0, 1);
		}
		if (now % SPEECHES == 0 && !guests.isEmpty()) speak(place, festival, guests.get(random.nextInt(guests.size())));
		int time = (int) Math.floorMod(level.getDefaultClockTime(), (long) DAY);
		if (!place.plan().underground() && time > DARK && time < LATE && random.nextInt(8) == 0) firework(living.story(), place, middle);
	}

	private void firework(StoryLevel story, StoryLevel.PlacedSite place, BlockPos middle) {
		var random = level.getRandom();
		int own = FireworkExplosion.defaultFireworkTint(Spoils.colorOf(story, place.site().ownerId()));
		FireworkExplosion.Shape shape = random.nextInt(4) == 0 ? FireworkExplosion.Shape.STAR : FireworkExplosion.Shape.LARGE_BALL;
		ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
		rocket.set(DataComponents.FIREWORKS, new Fireworks(1 + random.nextInt(2), List.of(new FireworkExplosion(shape, IntList.of(own, random.nextBoolean() ? 0xFFD75A : 0xFFFFFF), IntList.of(own), random.nextBoolean(), random.nextBoolean()))));
		// Above the roofs from the start, so that nobody is hurt.
		level.addFreshEntity(new FireworkRocketEntity(level, middle.getX() + random.nextInt(13) - 6, middle.getY() + 10, middle.getZ() + random.nextInt(13) - 6, rocket));
	}

	/** Somebody has the ear of the whole square. */
	private void speak(StoryLevel.PlacedSite place, Festival festival, Villager speaker) {
		History history = living.story().history();
		HistoricalFigure figure = living.story().world().figure(Inhabitants.figureId(speaker));
		List<Act> known = festival.acts().stream().filter(a -> a == Act.STORIES || a == Act.POETRY || a == Act.CEREMONY || a == Act.MUSIC).toList();
		if (figure == null || known.isEmpty()) return;
		Act act = known.get(level.getRandom().nextInt(known.size()));
		HistoricalEvent told = null;
		String words;
		if (act == Act.STORIES || act == Act.POETRY) {
			List<HistoricalEvent> memories = new Teller(history).memories(place.site(), 12);
			told = memories.isEmpty() ? null : memories.get(level.getRandom().nextInt(memories.size()));
			if (told == null) return;
			words = (act == Act.POETRY ? " recites: \"" : " tells: \"") + new Teller(history).tell(told).orElseThrow() + "\"";
		} else if (act == Act.CEREMONY) {
			words = history.gods().patron(place.site()).map(god -> " raises a cup to " + Names.title(god.name()) + ".").orElse(" raises a cup to those who are no longer here.");
		} else {
			words = " starts to sing, and others join in.";
		}
		level.sendParticles(ParticleTypes.NOTE, speaker.getX(), speaker.getEyeY() + 0.8, speaker.getZ(), 0, level.getRandom().nextInt(24) / 24.0, 0, 0, 1);
		if (!level.getGameRules().get(Routines.OVERHEAR)) return;
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(speaker) > NEAR || Listening.hasListener(player)) continue;
			player.sendSystemMessage(Component.literal(Names.title(figure.name()) + words).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
			if (told != null && StoryData.of(level).journal(player.getUUID()).knownEvents().add(told.id())) StoryData.of(level).setDirty();
		}
	}

	// --- What players do -------------------------------------------------------------------------------------------------------

	/** Whoever hops or crouches in time beside the pole is dancing. */
	private void dance(ServerPlayer player, Festival festival) {
		if (data.has(player.getUUID(), festival.key(), "dance")) return;
		BlockPos middle = Spoils.ground(living.story(), living.story().place(festival.siteId()).orElseThrow(), 0, 0);
		if (Math.hypot(player.getX() - middle.getX() - 0.5, player.getZ() - middle.getZ() - 0.5) > Fairground.RING + 1.5 || Math.abs(player.getY() - middle.getY()) > 4) return;
		Dancer dancer = dancers.computeIfAbsent(player.getUUID(), k -> new Dancer());
		boolean low = player.onGround() && !player.isShiftKeyDown();
		if (dancer.low && !low) {
			dancer.steps++;
			level.sendParticles(ParticleTypes.NOTE, player.getX(), player.getEyeY() + 0.7, player.getZ(), 0, dancer.steps % 24 / 24.0, 0, 0, 1);
			player.sendOverlayMessage(Component.literal(dancer.steps < STEPS ? "You dance. " + (STEPS - dancer.steps) + " more steps" : ""));
		}
		dancer.low = low;
		if (dancer.steps < STEPS) return;
		dancers.remove(player.getUUID());
		data.first(player.getUUID(), festival.key(), "dance");
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200));
		player.sendSystemMessage(Component.literal("The others clap and pull you along. They like you better for it.").withStyle(ChatFormatting.GOLD));
		StoryLevel.PlacedSite place = living.story().place(festival.siteId()).orElseThrow();
		Standing.earn(player, place.site().ownerId(), 2);
		for (Villager guest : guests(place)) {
			if (Inhabitants.figureId(guest) < 0) continue;
			Society.befriend(player, Inhabitants.figureId(guest), 4, "We danced at " + festival.within() + ".");
			level.sendParticles(ParticleTypes.HEART, guest.getX(), guest.getEyeY() + 0.6, guest.getZ(), 1, 0.2, 0.1, 0.2, 0);
		}
	}

	// --- What people say ---------------------------------------------------------------------------------------------------------

	/** For the moment a player arrives. */
	Optional<String> subtitle(int site) { return at(site).map(f -> Names.sentences("they celebrate " + f.within() + " today. Join them in the square.")); }

	/** For the journal, and for the page about a place. */
	List<String> describe(int site) { return at(site).map(f -> List.of("Celebrates " + f.within() + ".")).orElse(List.of()); }

	/** Why there is nothing to celebrate in a town that would have. Starts with a space, or is empty. */
	String calledOff(int site) {
		return isAllowed() && isCalledOff(site) && (isTime(site) || until(site) >= 0) ? planned(site).map(f -> " There will be no feast for " + f.within() + " like this.").orElse("") : "";
	}

	/** What some people have on their mind. */
	Optional<String> gossip(int site, HistoricalFigure speaker) {
		Festival festival = at(site).orElse(null);
		int mood = Math.floorMod(speaker.id(), 3);
		if (festival != null) {
			return Optional.of(switch (mood) {
				case 0 -> "Have you danced yet? Nobody stands around today.";
				case 1 -> "Have some cake. It is on the tables, and it is for everyone.";
				default -> festival.has(Act.RACE) ? "I would run the race, but my knees say no. You look quick." : "They are throwing at the targets again. My cousin won last year, and never stops telling.";
			});
		}
		int until = until(site);
		if (until < 0 || until > 2 * DAY || mood != 0 || isCalledOff(site)) return Optional.empty();
		return planned(site).map(f -> Names.sentences(f.within() + " is " + when(until) + ". There will be " + f.program() + "."));
	}

	private static String when(int ticks) {
		int minutes = Math.max(1, ticks / 1200);
		return ticks > DAY ? "the day after tomorrow" : minutes > 10 ? "tomorrow" : "about to begin";
	}

	/** A town nearby that celebrates, and that this player has not heard of. */
	Optional<String> hearsay(ServerPlayer player, int home) {
		StoryLevel story = living.story();
		Site town = story.history().site(home).orElse(null);
		if (town == null || !isAllowed()) return Optional.empty();
		return story.places().stream().filter(p -> p.site().id() != home && Ambitions.distance(p.site(), town) <= HEARSAY && !isCalledOff(p.site().id()))
			.filter(p -> isTime(p.site().id()) || until(p.site().id()) >= 0 && until(p.site().id()) < SOON)
			.sorted(Comparator.comparingInt(p -> Ambitions.distance(p.site(), town)))
			.flatMap(p -> planned(p.site().id()).stream()).filter(f -> data.first(player.getUUID(), f.key(), "heard")).findFirst()
			.map(f -> {
				EverydaySkills.heardSomethingNew(player);
				StoryLevel.PlacedSite place = story.place(f.siteId()).orElseThrow();
				return Names.sentences((isTime(f.siteId()) ? "they celebrate " : "they will soon celebrate ") + f.within() + " in " + story.history().siteName(f.siteId()) + ", with " + f.program() + ". It is "
					+ Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ()) + ".");
			});
	}

	/** On a holiday, that is what one asks about first. */
	List<TalkView.Reply> with(int site, List<TalkView.Reply> replies, String stories) {
		Festival festival = at(site).orElse(null);
		return festival == null ? replies : replies.stream().map(r -> r.id().equals(stories) ? new TalkView.Reply(ASK, "What are you celebrating?") : r).toList();
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	Answer answer(ServerPlayer player, HistoricalFigure speaker, int home, String id) {
		if (!id.startsWith(FESTIVAL) || id.equals(PLACE)) return null;
		Festival festival = at(home).orElse(null);
		if (festival == null) return new Answer("The feast is over. Come back next season.", null);
		if (near(player).filter(festival::equals).isEmpty()) return new Answer("Come to the square with me, and I will show you.", null);
		StoryLevel.PlacedSite place = living.story().place(home).orElseThrow();
		return switch (id) {
			case EAT -> eat(player, festival);
			case RACE -> !festival.has(Act.RACE) || contests.isBusy(player) ? new Answer("Not now.", replies(player, festival))
				: enter(player, festival, true, "It starts south of the square and goes around the " + (Contests.corners(place) == 5 ? "outer streets" : "square three times") + ". Our best runner needs "
					+ Contests.rivalTime(place) + " seconds. Follow the green sparks, and off you go!");
			case THROW -> !festival.has(Act.THROWING) || contests.isBusy(player) || contests.isTaken(home) ? new Answer("Someone else is at it. Wait until they are done.", replies(player, festival))
				: enter(player, festival, false, "Here are " + Contests.THROWS + " balls. Stand at least " + Fairground.THROW + " blocks from the targets, and aim for the middle. The one to beat has "
					+ Contests.rivalPoints(festival) + " points.");
			default -> new Answer(about(place, festival), replies(player, festival));
		};
	}

	private Answer enter(ServerPlayer player, Festival festival, boolean race, String words) {
		contests.enter(player, festival, race);
		return new Answer(words, List.of());
	}

	private String about(StoryLevel.PlacedSite place, Festival festival) {
		String god = living.story().history().gods().patron(place.site()).map(g -> Names.title(g.name())).orElse("");
		String past = festival.origin() < 0 ? "" : new Teller(living.story().history()).tell(living.story().history().world().event(festival.origin())).orElse("");
		String why = !past.isEmpty() ? "We hold it because of what happened back then. " + past : festival.ancient() ? "Our people have always kept it" + (god.isEmpty() ? "" : ", in honor of " + god) + "." : switch (festival.season()) {
			case SPRING -> "The snow is gone and the fields are green again" + (god.isEmpty() ? "" : ", and we thank " + god + " for it") + ".";
			case SUMMER -> "The days are long and the work can wait" + (god.isEmpty() ? "" : ". " + god + " can wait, too") + ".";
			case AUTUMN -> "The harvest is in" + (god.isEmpty() ? "" : ", and we thank " + god + " for it") + ".";
			case WINTER -> "The nights are long, so we light every lamp we have.";
		};
		return Names.sentences(festival.within() + "! " + why + " There is " + festival.program() + ", and cake for everyone. If you want to dance, go to the pole and hop.");
	}

	private List<TalkView.Reply> replies(ServerPlayer player, Festival festival) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!data.has(player.getUUID(), festival.key(), "eat")) replies.add(new TalkView.Reply(EAT, "Is there anything to eat?"));
		if (festival.has(Act.RACE)) replies.add(new TalkView.Reply(RACE, data.has(player.getUUID(), festival.key(), "race") ? "I want to run again." : "I want to run the race."));
		if (festival.has(Act.THROWING)) replies.add(new TalkView.Reply(THROW, data.has(player.getUUID(), festival.key(), "throwing") ? "Let me throw again." : "I want to try the throwing contest."));
		replies.add(new TalkView.Reply(PLACE, "Tell me about this place."));
		replies.add(new TalkView.Reply(PersonalTalk.BACK, "Let us talk of something else."));
		return replies;
	}

	private Answer eat(ServerPlayer player, Festival festival) {
		if (!data.first(player.getUUID(), festival.key(), "eat")) return new Answer("You had your share. There is still cake on the tables.", replies(player, festival));
		Purse.give(player, switch (festival.season()) {
			case SPRING -> new ItemStack(Items.HONEY_BOTTLE, 2);
			case SUMMER -> new ItemStack(Items.COOKED_CHICKEN, 3);
			case AUTUMN -> new ItemStack(Items.PUMPKIN_PIE, 4);
			case WINTER -> new ItemStack(Items.RABBIT_STEW);
		});
		StoryLevel.PlacedSite place = living.story().place(festival.siteId()).orElseThrow();
		Recipe dish = Cookery.dishOf(level, place, Goods.peopleOf(living.story().history(), place.site()));
		Purse.give(player, Cookery.plate(level, dish.dish(List.of()), 2));
		Cookbook.learn(player, dish, "They all help in the kitchen, and so do you");
		return new Answer("Here, straight from the kitchen, and our " + dish.title() + " as well. Everybody here knows how to make it, so why should you not?", replies(player, festival));
	}

	static boolean isPlace(String id) { return id.equals(PLACE); }
}
