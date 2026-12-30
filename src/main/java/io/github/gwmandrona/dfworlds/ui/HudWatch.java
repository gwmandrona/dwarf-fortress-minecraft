package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.civic.Drinking;
import io.github.gwmandrona.dfworlds.civic.Tipsiness;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Property;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;

/** Keeps each player's screen up to date about their character. */
public final class HudWatch {
	private static final int CHECK_TICKS = 10;
	/** Promises take longer to look up, and change less often. */
	private static final int GOAL_TICKS = 40;
	private static final double FOLLOWING = 48;
	/** This far below the ground nobody would say that they are in the hills above. */
	private static final int DEEP = 12;
	/** At this many food points a vampire grows weak. */
	private static final int STARVING = 6;
	/** From here on, a cursed player is told how long they have. */
	private static final int MOON_NEARS = 3 * Moon.DAY;

	/** A player who respawns is a new object, and is told everything again. */
	private static final Map<ServerPlayer, Watch> WATCHES = new WeakHashMap<>();
	/** Regions by world tile. Worked out again only when history moves on. */
	private static final Map<DfWorld, Map<Coord, Region>> REGIONS = new WeakHashMap<>();

	private static final class Watch {
		private HudView sent;
		private List<HudView.Goal> goals = List.of();
		private int goalsIn;
	}

	private HudWatch() {
	}

	static void init() {
		HudPayloads.register();
		PlayerSkills.PRACTICED.register((player, skill, before, after) -> {
			if (!ServerPlayNetworking.canSend(player, HudPayloads.Learned.TYPE)) {
				return false;
			}
			ServerPlayNetworking.send(player, new HudPayloads.Learned(skill, after, SkillLevels.levelAt(after) > SkillLevels.levelAt(before)));
			return true;
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % CHECK_TICKS == 0 && ServerPlayNetworking.canSend(player, HudPayloads.Now.TYPE)) {
					Watch watch = WATCHES.computeIfAbsent(player, p -> new Watch());
					HudView now = look(player, watch);
					if (!now.equals(watch.sent)) {
						watch.sent = now;
						ServerPlayNetworking.send(player, new HudPayloads.Now(now));
					}
				}
			}
		});
	}

	/** Tells a player where they have come to. False if their game cannot show it. */
	public static boolean announce(ServerPlayer player, String place, String about) {
		if (!ServerPlayNetworking.canSend(player, HudPayloads.Arrived.TYPE)) {
			return false;
		}
		ServerPlayNetworking.send(player, new HudPayloads.Arrived(place, about));
		return true;
	}

	/** How things stand with this player right now. */
	public static HudView look(ServerPlayer player) {
		return look(player, new Watch());
	}

	private static HudView look(ServerPlayer player, Watch watch) {
		boolean below = Underworld.is(player.level());
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null && !below) {
			return HudView.NOTHING;
		}
		if (story == null) {
			return new HudView(new HudView.Place("The underworld", "", "", HudView.Mood.BAD, ""), conditions(player, null, null), List.of(), List.of(), followers(player));
		}
		watch.goalsIn -= CHECK_TICKS;
		if (watch.goalsIn <= 0) {
			watch.goalsIn = GOAL_TICKS;
			watch.goals = AdventurerViews.openPromises(player, story).stream().map(promise -> Jobs.next(player, promise.title()).map(next -> new HudView.Goal(promise.title(), promise.state() == AdventurerView.State.RETURN, true, next.getX(), next.getZ()))
				.orElseGet(() -> goal(story, promise))).toList();
		}
		StoryLevel.PlacedSite here = story.placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		return new HudView(place(player, story, here), conditions(player, story, here), watch.goals, party(player, story), followers(player));
	}

	private static HudView.Goal goal(StoryLevel story, AdventurerView.Promise promise) {
		StoryLevel.PlacedSite place = story.place(promise.placeId()).orElse(null);
		return new HudView.Goal(promise.title(), promise.state() == AdventurerView.State.RETURN, place != null,
			place == null ? 0 : place.centerX(), place == null ? 0 : place.centerZ());
	}

	// --- Where they are ----------------------------------------------------------------------------------------------

	private static HudView.Place place(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite here) {
		// There is no room for the year too.
		String season = Seasons.isHardWinter(player.level(), player.getBlockX(), player.getBlockZ()) ? "Hard winter" : StoryModule.season(player.level());
		HudView.Place below = StoryModule.dungeonAt(player, story).map(name -> new HudView.Place("Below " + name, StoryModule.isWatched(player, story) ? "Something keeps watch here" : "All is silent",
			"", StoryModule.isWatched(player, story) ? HudView.Mood.BAD : HudView.Mood.PLAIN, season)).orElse(null);
		if (below != null) return below;
		if (here == null) {
			return wilds(player, story, season);
		}
		String name = Names.title(here.site().name());
		String type = capital(here.site().type().toLowerCase(Locale.ROOT));
		boolean founded = StoryData.of(player.level()).founding(here.site().id()).isPresent();
		if (founded) {
			return new HudView.Place(name, "Founded by players", "", HudView.Mood.PLAIN, season);
		}
		SiteFate.Kind fate = here.plan().fate().kind();
		if (fate != SiteFate.Kind.STANDING) {
			return new HudView.Place(name, type + (fate.ruined() ? ", in ruins" : ""), "", HudView.Mood.PLAIN, season);
		}
		int civ = civilizationOf(player, here.site());
		if (civ < 0) {
			return new HudView.Place(name, type, "", HudView.Mood.PLAIN, season);
		}
		Reputation.Rank rank = Standing.rank(player, civ);
		HudView.Mood mood = switch (rank) {
			case ENEMY, DISTRUSTED -> HudView.Mood.BAD;
			case STRANGER -> HudView.Mood.PLAIN;
			case RESPECTED, HONORED -> HudView.Mood.GOOD;
		};
		String ruler = Names.title(story.history().entityName(civ)), own = Property.here(player), holds = own.isEmpty() ? StoryModule.holds(player, here.site().id()) : own;
		if (!holds.isEmpty()) {
			return new HudView.Place(name, type + (ruler.isBlank() ? "" : " of " + ruler), holds, HudView.Mood.GOOD, season);
		}
		return new HudView.Place(name, type + (ruler.isBlank() ? "" : " of " + ruler),
			rank == Reputation.Rank.STRANGER ? "A stranger here" : rank.title() + " here", mood, season);
	}

	private static int civilizationOf(ServerPlayer player, Site site) {
		int group = site.ownerId() >= 0 ? site.ownerId() : site.civId();
		return group < 0 ? -1 : Standing.peopleOf(player.level(), group);
	}

	private static HudView.Place wilds(ServerPlayer player, StoryLevel story, String season) {
		Region region = REGIONS.computeIfAbsent(story.world(), HudWatch::regionsByTile)
			.get(Landscape.tileAt(player.level(), player.getBlockX(), player.getBlockZ()));
		String name = region == null ? "" : Names.title(region.name());
		if (player.getBlockY() < story.ground().at(player.getBlockX(), player.getBlockZ()) - DEEP) {
			return new HudView.Place("Underground", name.isEmpty() ? "" : "Beneath " + name, "", HudView.Mood.PLAIN, season);
		}
		String trouble = StoryModule.troubleAt(player);
		return new HudView.Place(name.isEmpty() ? "The wilds" : name, region == null ? "" : capital(region.type().toLowerCase(Locale.ROOT)),
			trouble, trouble.isEmpty() ? HudView.Mood.PLAIN : HudView.Mood.BAD, season);
	}

	private static Map<Coord, Region> regionsByTile(DfWorld world) {
		Map<Coord, Region> byTile = new HashMap<>();
		world.regions().forEach(region -> region.tiles().forEach(tile -> byTile.put(tile, region)));
		return byTile;
	}

	private static String capital(String words) {
		return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
	}

	// --- What is going on with them ----------------------------------------------------------------------------------

	/** @param story null in the underworld */
	private static List<HudView.Condition> conditions(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite here) {
		List<HudView.Condition> all = new ArrayList<>();
		if (here != null && StoryModule.isAttacked(player.level(), here.site().id())) {
			all.add(new HudView.Condition("Under attack", "Enemies are in " + Names.title(here.site().name()), HudView.Mood.BAD));
		}
		if (here != null) {
			StoryModule.festivalAt(player.level(), here.site().id()).ifPresent(festival ->
				all.add(new HudView.Condition(festival.name(), "Food, dancing and contests in the square", HudView.Mood.GOOD)));
		}
		if (here != null) {
			int civ = civilizationOf(player, here.site());
			String crimes = civ < 0 ? "" : CivicModule.wantedFor(player, civ);
			if (!crimes.isEmpty()) {
				all.add(new HudView.Condition("Wanted here", "For " + crimes, HudView.Mood.BAD));
			}
		}
		all.addAll(CursedLands.conditions(player));
		if (Property.isRested(player)) {
			all.add(new HudView.Condition("Well rested", "You slept at home, and learn faster", HudView.Mood.GOOD));
		}
		if (story != null) {
			all.addAll(StoryModule.cares(player));
			Faith.curses(player, story).forEach((god, days) ->
				all.add(new HudView.Condition("Cursed by " + Names.title(god.name()), days == 1 ? "Until tomorrow" : days + " more days", HudView.Mood.BAD)));
		}
		String curse = Affliction.title(player);
		if (Affliction.isVampire(player)) {
			if (player.getFoodData().getFoodLevel() <= STARVING) {
				all.add(new HudView.Condition("Starved of blood", "Slow and weak until you drink", HudView.Mood.BAD));
			}
		} else if (!curse.isEmpty() && StoryModule.hasWerebeasts(player.level())) {
			long clock = player.level().getDefaultClockTime();
			if (Moon.isFullNow(clock) || Moon.untilFull(clock) <= MOON_NEARS) {
				all.add(new HudView.Condition(capital(curse), HudText.untilFullMoon(clock),
					Moon.isFullNow(clock) || Moon.untilFull(clock) < Moon.DAY ? HudView.Mood.BAD : HudView.Mood.NOTABLE));
			}
		}
		Tipsiness.Stage stage = Drinking.stage(player);
		if (stage != Tipsiness.Stage.SOBER) {
			all.add(new HudView.Condition(stage == Tipsiness.Stage.MERRY ? "Merry" : "Drunk", stage == Tipsiness.Stage.MERRY ? "One more will not hurt" : "That is enough for now", HudView.Mood.NOTABLE));
		}
		return all;
	}

	private static List<HudView.Mate> party(ServerPlayer player, StoryLevel story) {
		return Companions.partyOf(player).stream().map(member -> {
			Villager body = member.body();
			String name = Names.title(story.history().figureName(member.figureId()));
			return body == null ? new HudView.Mate(-1, name, 0, 0, false, false)
				: new HudView.Mate(body.getId(), name, body.getHealth(), body.getMaxHealth(), Companions.isWaiting(body), !Injuries.of(body).untreated().isEmpty());
		}).toList();
	}

	private static String followers(ServerPlayer player) {
		int animals = 0, dead = 0;
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(FOLLOWING), Mob::isAlive)) {
			if (Animals.follows(mob, player)) {
				animals++;
			} else if (Necromancers.isServantOf(mob, player)) {
				dead++;
			}
		}
		String beasts = animals == 0 ? "" : animals == 1 ? "1 animal" : animals + " animals";
		return dead == 0 ? beasts : beasts + (beasts.isEmpty() ? "" : ", ") + dead + " raised dead";
	}
}
