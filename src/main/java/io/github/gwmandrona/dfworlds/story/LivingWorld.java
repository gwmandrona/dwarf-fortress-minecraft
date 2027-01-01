package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.ForgottenBeasts;
import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.fighting.Masters;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.guild.GuildOrder;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.legend.Farewell;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.Ambition;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Calling;
import io.github.gwmandrona.dfworlds.living.Campaign;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Estate;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.living.Land;
import io.github.gwmandrona.dfworlds.living.Madness;
import io.github.gwmandrona.dfworlds.living.News;
import io.github.gwmandrona.dfworlds.living.Order;
import io.github.gwmandrona.dfworlds.living.Raid;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.living.StrangeMood;
import io.github.gwmandrona.dfworlds.living.Wilderness;
import io.github.gwmandrona.dfworlds.market.Plenty;
import io.github.gwmandrona.dfworlds.market.Shortage;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.plot.Plot;
import io.github.gwmandrona.dfworlds.season.Calendar;
import io.github.gwmandrona.dfworlds.season.Moment;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * One level whose history goes on while it is played. A season is worked out on another thread, then swapped in, so the
 * game never waits for it. Use it only from the server's own thread.
 */
final class LivingWorld {
	/** Everything within this many blocks of a player's town counts as the player being there. */
	private static final int PRESENCE = 64;
	private static final int HEADLINES = 2;
	/** Blocks from a player and their bed to a new village at least, from its middle to its first houses, and up its steepest hill. */
	private static final int DOORSTEP = 128, VILLAGE = 24, STEEPEST = 8;
	private static final String[] SEASONS = {"Spring", "Summer", "Autumn", "Winter"};

	/** What the background work gives back. {@code timePassed} is false for the end of a raid. */
	private record Turn(List<HistoricalEvent> events, StoryLevel story, Ambitions ambitions, List<HistoricalEvent> since, int seasons,
		Map<Integer, Madness> mad, List<Plot> plots, List<Campaign> campaigns, Optional<Raid> raid, boolean timePassed,
		Map<Integer, Integer> population, Set<Integer> walled, Wilderness wilderness,
		Map<Integer, Shortage> shortages, Map<Integer, Plenty> plenties, List<Estate> estates, Map<Integer, String> claims, Faiths faiths,
		List<io.github.gwmandrona.dfworlds.guild.Chapter> guilds, Doom doom, Map<Integer, Integer> holders) {}

	private final ServerLevel level;
	private final LivingData data;
	private final StoryLevel exported;
	private final Upkeep upkeep;
	private final Raids raids;
	private final Moods moods;
	private final Vampires vampires;
	private final Werebeasts werebeasts;
	private final Forts forts;
	private final Caravans caravans;
	private final Armies armies;
	private final Plots intrigues;
	private final Monuments monuments;
	private final Growing growing;
	private final Wilds wilds;
	private final Scarcity scarcity;
	private final Festivities festivities;
	private final Reigns reigns;
	private final Creeds creeds;
	private final Bygones bygones;
	private final NightHunts nights;
	private final Threat threat;
	/** Null if history cannot go on. While {@link #next} is running, only that touches it. */
	private Chronicler chronicler;
	private CompletableFuture<Turn> next;
	private int countedDeeds;
	/** Waits for history to say who is in the underworld. */
	private Consumer<HistoricalEvent> breached;

	private StoryLevel story;
	private Ambitions ambitions;
	private List<HistoricalEvent> since;
	private int seasons;
	private Map<Integer, Madness> mad = Map.of();
	private List<Plot> plots = List.of();
	private Map<Integer, Integer> population = Map.of();
	private Set<Integer> walled = Set.of();
	private List<Campaign> campaigns = List.of();
	private Map<Integer, Shortage> shortages = Map.of();
	private Map<Integer, Plenty> plenties = Map.of();
	private Doom doom;
	private Map<Integer, Integer> holders = Map.of();
	private List<io.github.gwmandrona.dfworlds.guild.Chapter> guilds = List.of();

	LivingWorld(ServerLevel level, StoryLevel exported) {
		this.exported = exported;
		this.level = level;
		data = LivingData.of(level);
		upkeep = new Upkeep(this, data);
		raids = new Raids(this, level, data);
		moods = new Moods(this, level, data);
		vampires = new Vampires(this, level, CurseData.of(level));
		werebeasts = new Werebeasts(this, level, data, CurseData.of(level));
		forts = new Forts(this, level, FortData.of(level));
		caravans = new Caravans(this, level, CaravanData.of(level));
		armies = new Armies(this, level, ArmyData.of(level));
		intrigues = new Plots(this, level, PlotData.of(level));
		monuments = new Monuments(this, level);
		growing = new Growing(this, level, GrowthData.of(level));
		wilds = new Wilds(this, level);
		scarcity = new Scarcity(this, level, ScarcityData.of(level));
		festivities = new Festivities(this, level, FestivalData.of(level), new Calendar(exported.world()));
		reigns = new Reigns(this, level, ReignData.of(level));
		creeds = new Creeds(this, level);
		bygones = new Bygones(this, level);
		nights = new NightHunts(this, level);
		threat = new Threat(this, level, DoomData.of(level));
		story = exported;
		guilds = exported.history().guilds().all().stream().map(g -> new io.github.gwmandrona.dfworlds.guild.Chapter(g, g.houses(), g.members().isEmpty() ? -1 : g.members().getFirst(), "", false, 0, false, List.of())).toList();
		ambitions = new Ambitions(exported.history());
		since = List.of();
		if (!exported.history().ownersKnown()) {
			DfWorldsMod.LOGGER.warn("This export does not say who holds each town, so its history stands still. Export it with DFHack to change that.");
			return;
		}
		chronicler = new Chronicler(exported.world(), data.log(), level.getSeed());
		exported.keepVillages(StoryModule.firstVillages(chronicler.present().lastSite()), StoryModule.straightVillages(chronicler.present().lastSite()));
		population = chronicler.present().population();
		creeds.changed(chronicler.present().faiths());
		guilds = chronicler.guilds();
		holders = chronicler.holders();
		if (!data.log().isEmpty()) show(turn(chronicler, exported, List.of(), data.quests(), false));
	}

	ServerLevel level() { return level; }
	/** How it was before anything happened in this game. */
	StoryLevel exported() { return exported; }

	StoryLevel story() { return story; }
	Upkeep upkeep() { return upkeep; }
	Raids raids() { return raids; }
	Moods moods() { return moods; }
	Vampires vampires() { return vampires; }
	Werebeasts werebeasts() { return werebeasts; }
	Forts forts() { return forts; }
	Caravans caravans() { return caravans; }
	Growing growing() { return growing; }
	Wilds wilds() { return wilds; }
	Scarcity scarcity() { return scarcity; }
	Festivities festivities() { return festivities; }
	Reigns reigns() { return reigns; }
	Creeds creeds() { return creeds; }
	Bygones bygones() { return bygones; }
	NightHunts nights() { return nights; }
	Threat threat() { return threat; }
	/** The civilization that holds each place where somebody lives. */
	Map<Integer, Integer> holders() { return holders; }
	/** The great threat of this world, also once it is over. Null before there is one. */
	Doom doom() { return doom; }
	/** How every guild stands now, also those that are gone. */
	List<io.github.gwmandrona.dfworlds.guild.Chapter> guilds() { return guilds; }

	/** The guild of this craft that has a house in a town. */
	Optional<io.github.gwmandrona.dfworlds.guild.Chapter> guildAt(int site, Craft craft) {
		return guilds.stream().filter(g -> g.guild().craft() == craft && g.houses().contains(site)).findFirst();
	}

	/** A player does something for a guild, or against it. Waits until that is written down, and gives what came of it. */
	List<HistoricalEvent> guild(String hero, GuildOrder order) { return writeNow((writer, shield, deeds) -> writer.guild(hero, order, shield, deeds)); }

	private boolean hasMarkets() { return level.getGameRules().get(HistoryRules.SHORTAGES); }
	/** What towns run short of now, by site. */
	Map<Integer, Shortage> shortages() { return hasMarkets() ? shortages : Map.of(); }
	Optional<Shortage> shortageAt(int site) { return Optional.ofNullable(shortages().get(site)); }
	/** What a town has too much of. */
	Optional<Plenty> plentyAt(int site) { return hasMarkets() ? Optional.ofNullable(plenties.get(site)) : Optional.empty(); }
	/** How many people live in each settlement. */
	Map<Integer, Integer> population() { return population; }
	/** Towns whose people built a wall since the export. */
	Set<Integer> walled() { return walled; }
	/** A house or a wall was added, or people left one. */
	void townsChanged() { story = story.with(growing.growth(story)); }
	Armies armies() { return armies; }
	Monuments monuments() { return monuments; }
	/** Armies that are on their way anywhere in the world. */
	List<Campaign> campaigns() { return campaigns; }
	/** What players can do about {@link #plots}. */
	Plots intrigues() { return intrigues; }
	/** Schemes that nobody has found out yet. Players should only ever learn of them by asking around. */
	List<Plot> plots() { return plots; }
	/** False if this export does not say enough for history to go on. */
	boolean canGoOn() { return chronicler != null; }
	/** True while nothing is being written into history. */
	boolean isIdle() { return next == null; }
	/** The site this figure's body was put in, or -1. */
	int embodiedAt(int figure) { return data.bodyOf(figure); }
	void embodied(int figure, int site) { data.embody(figure, site); }
	void disembodied(int figure) { data.disembody(figure); }
	/** What players did, or saw happen, that history has not taken in yet. */
	List<Deed> unwritten() {
		List<Deed> all = StoryData.of(level).deeds();
		return List.copyOf(all.subList(Math.min(data.deeds(), all.size()), all.size()));
	}
	/** Everything worth telling that happened since the export, oldest first. */
	List<HistoricalEvent> since() { return since; }
	int seasons() { return seasons; }
	Ambition ambitionOf(HistoricalFigure figure) { return ambitions.of(figure); }

	/** What became of someone who lost their mind to a strange mood and is still alive. */
	Optional<Madness> madnessOf(int figure) { return Optional.ofNullable(mad.get(figure)); }
	/** True for those who made an artifact in a strange mood. Whoever was possessed learned nothing from it. */
	boolean isLegendary(int figure) {
		return since.stream().anyMatch(e -> e.isType("artifact created") && History.id(e, "hist_figure_id") == figure
			&& !History.text(e, "mood").isEmpty() && !History.text(e, "mood").equals("POSSESSED"));
	}
	/** Only while nothing is being worked out, as in {@link Moods#tick}. */
	Optional<StrangeMood> inspire(int figure, Random dice) {
		if (next != null) finish();
		return chronicler == null ? Optional.empty() : chronicler.inspire(figure, dice);
	}

	/** Such as "Autumn 252". */
	String shortDate() { return SEASONS[seasons % 4] + " " + story.year(); }

	String date() {
		return SEASONS[seasons % 4] + " of the year " + story.year();
	}

	void tick(int ticks) {
		werebeasts.tick();
		// Travellers do not stand still while a season is worked out.
		if (!level.players().isEmpty()) StoryData.of(level).away.clear();
		caravans.tick(ticks);
		growing.tick(ticks);
		wilds.tick(ticks);
		armies.tick(ticks);
		if (next != null) {
			if (next.isDone()) finish();
			return;
		}
		if (chronicler != null) caravans.write();
		if (next == null && chronicler != null) armies.write();
		if (next != null) return;
		nights.tick(ticks);
		if (next != null) return;
		threat.tick(ticks);
		if (next != null) return;
		raids.tick(ticks);
		if (next == null && chronicler != null && !level.players().isEmpty()) forts.tick(ticks);
		if (chronicler == null || seasonTicks() == 0 || level.players().isEmpty()) return;
		if (next == null) moods.tick(ticks);
		if (next == null) vampires.tick(ticks);
		if (next == null) intrigues.tick(ticks);
		if (next == null) scarcity.tick();
		if (next == null && data.addTicks(ticks) >= seasonTicks() && !raids.isUnderWay()) begin();
	}

	/** Where history stands in the year. */
	Moment moment() {
		return new Moment(story.year(), Season.of(seasons), seasonTicks() == 0 ? 0 : Math.min(1, data.ticks() / (double) seasonTicks()));
	}

	/** Ticks since this season began. */
	int seasonAge() { return data.ticks(); }

	/** Length of a season, or 0 if history stands still. */
	int seasonTicks() { return level.getGameRules().get(HistoryRules.SEASON_MINUTES) * 1200; }

	/** Time that went by all at once. If that ends the season, it does so at the next tick. */
	void skip(int ticks) {
		if (chronicler != null && seasonTicks() > 0) data.addTicks(ticks);
		caravans.skip(ticks);
		armies.skip(ticks);
	}

	/** For the command, and for tests. Waits until it is done. */
	void passNow(int count) {
		if (next != null) finish();
		for (int i = 0; i < count && chronicler != null; i++) {
			// No time to fight it out.
			raids.settle();
			if (next != null) finish();
			moods.settle();
			if (next != null) finish();
			begin();
			finish();
		}
	}

	/** For the command, and for tests. Sends an army or a beast to this town, and tells if there is one to send. */
	boolean raidNow(int site) {
		if (next != null) finish();
		if (chronicler == null || raids.isUnderWay()) return false;
		Optional<Raid> raid = chronicler.raidOn(site, shield(StoryData.of(level)));
		raid.ifPresent(r -> raids.expect(r, 20));
		return raids.isUnderWay();
	}

	private void begin() {
		Strength danger = level.getGameRules().get(WorldSettings.RAID_STRENGTH);
		Strength schemes = intrigues.activity();
		Land land = level.getGameRules().get(HistoryRules.CHANGE_SEEN_TOWNS) ? freeLand() : Land.NONE;
		List<Campaign.Report> reports = armies.reports();
		Set<Integer> stage = armies.stage();
		Set<Coord> beds = wilds.beds();
		Strength beasts = level.getGameRules().get(WorldSettings.FORGOTTEN_BEASTS) ? level.getGameRules().get(WorldSettings.FORGOTTEN_BEAST_STRENGTH) : null;
		Strength nightly = level.getGameRules().get(WorldSettings.NIGHT_CREATURES) ? level.getGameRules().get(WorldSettings.NIGHT_CREATURE_STRENGTH) : null;
		Strength threats = level.getGameRules().get(WorldSettings.GREAT_THREAT) ? level.getGameRules().get(WorldSettings.GREAT_THREAT_STRENGTH) : null;
		boolean still = !level.getGameRules().get(HistoryRules.WILD_LANDS);
		boolean winters = level.getGameRules().get(HistoryRules.SEASONS);
		start(true, (writer, shield, deeds) -> {
			List<HistoricalEvent> events = new ArrayList<>(writer.report(reports));
			writer.drawTo(stage);
			writer.stir(beasts);
			writer.haunt(nightly);
			writer.threaten(threats);
			writer.settleOn(land);
			writer.winters(winters);
			writer.spare(beds, still);
			events.addAll(writer.pass(shield, deeds, danger, schemes));
			return events;
		});
	}

	/** Where settlers may found a village: on dry and gentle ground, and not on a player's doorstep. */
	private Land freeLand() {
		Land map = Land.of(story.world());
		List<BlockPos> players = new ArrayList<>();
		level.players().forEach(p -> {
			players.add(p.blockPosition());
			ServerPlayer.RespawnConfig bed = p.getRespawnConfig();
			if (bed != null && bed.respawnData().dimension() == level.dimension()) players.add(bed.respawnData().pos());
		});
		StoryLevel now = story;
		return (x, z) -> {
			// Nobody builds on graves.
			if (now.scars().stream().anyMatch(s -> Math.max(Math.abs(s.x() - x), Math.abs(s.z() - z)) < DOORSTEP)) return false;
			if (!map.isGood(x, z) || players.stream().anyMatch(p -> Math.max(Math.abs(p.getX() - x), Math.abs(p.getZ() - z)) < DOORSTEP)) return false;
			int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
			for (int dx = -VILLAGE; dx <= VILLAGE; dx += 6) {
				for (int dz = -VILLAGE; dz <= VILLAGE; dz += 6) {
					int ground = now.ground().at(x + dx, z + dz);
					if (now.dry().at(x + dx, z + dz) > ground) return false;
					lowest = Math.min(lowest, ground);
					highest = Math.max(highest, ground);
				}
			}
			return highest - lowest <= STEEPEST;
		};
	}

	/** Writes the end of a raid into history. {@code foe} fought for the raiders. */
	void conclude(Raid raid, boolean held, String helper, String foe) {
		start(false, (writer, shield, deeds) -> writer.conclude(raid, held, helper, foe, shield, deeds));
	}

	/** Two armies met where nobody saw it. */
	void meet(Campaign.Report report) { start(false, (writer, shield, deeds) -> writer.meet(report, shield, deeds)); }

	/** Two armies met before the eyes of a player. See {@link Chronicler#fought}. */
	void fought(Campaign.Report report, boolean won, String withAttackers, String withDefenders, BlockPos where) {
		start(false, (writer, shield, deeds) -> writer.foughtAt(where.getX(), where.getZ(), report, won, withAttackers, withDefenders, shield, deeds));
	}

	/** An army reached a town that no player is in. */
	void storm(Campaign.Report report) { start(false, (writer, shield, deeds) -> writer.storm(report, shield, deeds)); }

	/** An army goes home. {@code helper} is a player who scattered it, or an empty string. */
	void turnBack(int campaign, String helper) { start(false, (writer, shield, deeds) -> writer.turnBack(campaign, helper, shield, deeds)); }

	/** For the command, and for tests. Has an army set out near these settlements, and waits until that is written down. */
	Optional<Campaign> muster(Set<Integer> near, boolean met) {
		if (next != null) finish();
		Set<Integer> before = campaigns.stream().map(Campaign::id).collect(Collectors.toSet());
		start(false, (writer, shield, deeds) -> writer.muster(near, met, shield, deeds));
		if (next != null) finish();
		return campaigns.stream().filter(c -> !before.contains(c.id())).findFirst();
	}

	/** Writes the end of a strange mood into history. See {@link Chronicler#conclude(StrangeMood, List, String, Madness, Shield, List)}. */
	void conclude(StrangeMood mood, List<String> items, String helper, Madness madness) {
		start(false, (writer, shield, deeds) -> writer.conclude(mood, items, helper, madness, shield, deeds));
	}

	/** Has a vampire move to this town under a false name. */
	void disguise(int town) {
		start(false, (writer, shield, deeds) -> writer.disguise(town, shield, deeds));
	}

	/** Has a villain strike in this town or near it. */
	void strike(int town) {
		start(false, (writer, shield, deeds) -> writer.strike(town, shield, deeds));
	}

	/** Someone no longer works for a villain. See {@link Chronicler#turnAgent}. */
	void turnAgent(int villain, int agent, boolean punished, String player) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.turnAgent(villain, agent, punished, player, shield, deeds));
	}

	/** A player ended a plot. See {@link Chronicler#exposeVillain}. */
	void exposeVillain(int villain, int site, boolean alive, String player) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.exposeVillain(villain, site, alive, player, shield, deeds));
	}

	/** A player founds a place, and the first people set out for it. */
	void found(ServerPlayer player, String name, int civ, BlockPos bell, int settlers) {
		if (next != null) finish();
		forts.expect(player.getUUID());
		String founder = Legends.nameOf(player);
		start(false, (writer, shield, deeds) -> {
			List<HistoricalEvent> events = new ArrayList<>(writer.found(name, civ, bell.getX(), bell.getY(), bell.getZ(), founder, shield, deeds));
			int site = events.stream().filter(e -> e.isType(Events.FOUNDED)).mapToInt(e -> History.id(e, History.SITE)).findFirst().orElseThrow();
			events.addAll(writer.settle(site, settlers, shield, List.of()));
			return events;
		});
	}

	/** An adventurer is played no longer. Gives the id of the figure they are from now on, or -1 if history stands still. */
	int farewell(Farewell of) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.farewell(of, shield, deeds));
		if (next != null) finish();
		return Legend.heroNamed(story.history(), of.name()).map(HistoricalFigure::id).orElse(-1);
	}

	/** Writes down what players did a moment ago, for someone who asks what is said about them, or makes a deal. */
	void catchUp() {
		if (next != null) finish();
		if (chronicler == null || StoryData.of(level).deeds().size() <= data.deeds()) return;
		start(false, (writer, shield, deeds) -> writer.note(shield, deeds));
		finish();
	}

	/** People move to a player's own place. */
	void settle(int site, int count) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.settle(site, count, shield, deeds));
	}

	/** Someone moves away from a player's own place. */
	void leave(int figure) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.leave(figure, shield, deeds));
	}

	/** A caravan did not reach its goal. See {@link Chronicler#loseCaravan}. */
	void loseCaravan(int from, int to, String cause, int attacker, int camp, String robber) {
		start(false, (writer, shield, deeds) -> writer.loseCaravan(from, to, cause, attacker, camp, robber, shield, deeds));
	}

	/** A player took an artifact from an enemy. See {@link Chronicler#win}. The artifact is in the world afterwards. */
	Optional<Artifact> win(int artifact, String foe, String player) {
		return writeNow((writer, shield, deeds) -> writer.win(artifact, foe, player, shield, deeds)).stream().filter(e -> e.isType(Events.WON)).findFirst()
			.map(e -> story.world().artifact(e.fields().getInt("artifact_id")));
	}

	/** A player brought a caravan to its goal. */
	void guardCaravan(int from, int to, boolean fought, String guard) {
		start(false, (writer, shield, deeds) -> writer.guardCaravan(from, to, fought, guard, shield, deeds));
	}

	/** A player drove the evil out of a world tile. */
	void cleanse(Coord tile, String player) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.cleanse(tile, player, shield, deeds));
	}

	/** For the command, and for tests. See {@link Chronicler#shift}. Waits until that is written down. */
	void shift(Coord tile, boolean evil) {
		if (next != null) finish();
		start(false, (writer, shield, deeds) -> writer.shift(tile, evil, shield, deeds));
		if (next != null) finish();
	}

	/** A caravan that nobody guarded reached a town. */
	void unload(int goal) {
		if (shortageAt(goal).isPresent()) start(false, (writer, shield, deeds) -> writer.arrive(goal, shield, deeds));
	}

	/** A player brought what a town lacks. See {@link Chronicler#bring}. */
	void bring(int town, int amount, String player) {
		catchUp();
		start(false, (writer, shield, deeds) -> writer.bring(town, amount, player, shield, deeds));
	}

	/** A player brought the timber for a mine. */
	void prop(int town, String player) {
		catchUp();
		start(false, (writer, shield, deeds) -> writer.prop(town, player, shield, deeds));
	}

	/** A player gives an order as a vassal, a lord or a ruler. Waits until that is written down, and gives what came of it. */
	List<HistoricalEvent> rule(String hero, Order order) { return writeNow((writer, shield, deeds) -> writer.rule(hero, order, shield, deeds)); }

	/** Waits until it is written down, and gives everything that came of it. */
	private List<HistoricalEvent> writeNow(Chapter chapter) {
		catchUp();
		if (chronicler == null) return List.of();
		List<HistoricalEvent> written = new ArrayList<>();
		start(false, (writer, shield, deeds) -> {
			written.addAll(chapter.write(writer, shield, deeds));
			return written;
		});
		finish();
		return chronicler == null ? List.of() : List.copyOf(written);
	}

	/** A player does something for a faith, or against it. Waits until that is written down, and gives what came of it. */
	List<HistoricalEvent> preach(String hero, Calling calling) { return writeNow((writer, shield, deeds) -> writer.preach(hero, calling, shield, deeds)); }

	/** For the command, and for tests. Has a prophet arise or a cult begin, in this town if that can be. */
	List<HistoricalEvent> stirFaith(int site, boolean cult) { return writeNow((writer, shield, deeds) -> writer.stirFaith(site, cult, shield, deeds)); }

	/** For the command, and for tests. */
	List<HistoricalEvent> holyWar() { return writeNow((writer, shield, deeds) -> writer.holyWar(shield, deeds)); }

	/** A night troll got away with someone from this town. */
	void carryOff(int troll, int victim, int town) { writeNow((writer, shield, deeds) -> writer.carryOff(troll, victim, town, shield, deeds)); }

	/** A player freed someone from a lair. */
	void rescue(int captive, String player) { writeNow((writer, shield, deeds) -> writer.rescue(captive, player, shield, deeds)); }

	/** For the command, and for tests. A night troll settles near this town. */
	void lureTroll(int town) { writeNow((writer, shield, deeds) -> writer.lureTroll(town, shield, deeds)); }

	/** A player does something against the great threat. Waits until that is written down, and gives what came of it. */
	List<HistoricalEvent> defy(String hero, Defiance act) { return writeNow((writer, shield, deeds) -> writer.defy(hero, act, shield, deeds)); }

	/** For the command, and for tests. See {@link Chronicler#hasten}. */
	List<HistoricalEvent> hasten(Origin origin, int stage, Coord hold) { return writeNow((writer, shield, deeds) -> writer.hasten(origin, stage, hold, shield, deeds)); }

	/** The bandits on a road have lost their leader. {@code player} is who did it, or an empty string. */
	void clearRoad(int chief, String player) { start(false, (writer, shield, deeds) -> writer.clearRoad(chief, player, shield, deeds)); }

	/** For the command, and for tests. Has a town run short of something, and tells if it is short of anything then. */
	boolean runShort(int town, Ware ware) {
		catchUp();
		start(false, (writer, shield, deeds) -> writer.runShort(town, ware, shield, deeds));
		catchUp();
		return shortageAt(town).isPresent();
	}

	/** A player opened the underworld. {@code then} gets the demon below and the nearest site as soon as history knows them. */
	void breach(String player, int x, int z, IntBinaryConsumer then) {
		if (next != null) finish();
		if (chronicler == null) {
			// History stands still, but a demon that the export names can still be there.
			int lord = story.world().figures().stream().filter(f -> f.isAlive() && Demons.isDemon(f.race()) && story.history().homeOf(f).isEmpty())
				.mapToInt(HistoricalFigure::id).min().orElse(-1);
			told(player, lord, -1, then);
			return;
		}
		breached = event -> told(player, History.id(event, "hfid"), History.id(event, History.SITE), then);
		start(false, (writer, shield, deeds) -> writer.breach(x, z, player, shield, deeds));
	}

	private void told(String player, int lord, int site, IntBinaryConsumer then) {
		StoryData.of(level).add(new Deed(Deed.Kind.BREACHED, lord, site, story.year(), player));
		then.accept(lord, site);
	}

	/** Takes two numbers. */
	@FunctionalInterface
	public interface IntBinaryConsumer {
		void accept(int first, int second);
	}

	private interface Chapter {
		List<HistoricalEvent> write(Chronicler writer, Shield shield, List<Deed> deeds);
	}

	private void start(boolean timePasses, Chapter chapter) {
		if (chronicler == null) return;
		StoryData told = StoryData.of(level);
		// Quests change only when a season passes, so this is the moment to write down the ones players know.
		told.remembered().forEach(key -> story.quest(key).ifPresent(data::keep));
		Shield shield = shield(told);
		countedDeeds = told.deeds().size();
		List<Deed> deeds = List.copyOf(told.deeds().subList(Math.min(data.deeds(), countedDeeds), countedDeeds));
		Map<String, Quest> promised = Map.copyOf(data.quests());
		Chronicler writer = chronicler;
		StoryLevel before = story;
		boolean markets = hasMarkets(), unrest = level.getGameRules().get(HistoryRules.UNREST), faiths = level.getGameRules().get(HistoryRules.FAITHS);
		Strength cults = level.getGameRules().get(WorldSettings.CULTS) ? level.getGameRules().get(WorldSettings.CULT_STRENGTH) : null;
		next = CompletableFuture.supplyAsync(() -> {
			writer.trade(markets);
			writer.unrest(unrest);
			writer.believe(faiths, cults);
			return turn(writer, before, chapter.write(writer, shield, deeds), promised, timePasses);
		});
	}

	private static Turn turn(Chronicler writer, StoryLevel before, List<HistoricalEvent> events, Map<String, Quest> promised, boolean timePassed) {
		return new Turn(events, before.after(writer.history(), promised), writer.ambitions(), List.copyOf(writer.present().told()), writer.present().seasons(),
			Map.copyOf(writer.present().mad()), List.copyOf(writer.present().plots()), List.copyOf(writer.present().campaigns()), writer.raid(), timePassed,
			Map.copyOf(writer.present().population()), Set.copyOf(writer.present().walled()),
			writer.present().wilderness(),
			Map.copyOf(writer.present().shortages()), Map.copyOf(writer.present().plenties()), writer.estates(), Map.copyOf(writer.present().claims()), writer.present().faiths(),
			writer.guilds(), writer.present().doom(), writer.holders());
	}

	private void finish() {
		CompletableFuture<Turn> done = next;
		next = null;
		Turn turn;
		try {
			turn = done.join();
		} catch (RuntimeException e) {
			// It may have stopped halfway. The saved log is still whole, so the next start of the world tries again.
			DfWorldsMod.LOGGER.error("History could not go on, and stands still until this world is loaded again", e);
			chronicler = null;
			return;
		}
		if (turn.timePassed()) {
			data.turn(turn.events(), countedDeeds, seasonTicks());
		} else {
			data.record(turn.events(), countedDeeds);
		}
		show(turn);
		scarcity.concluded(turn.events());
		reigns.concluded(turn.events());
		creeds.concluded(turn.events());
		threat.concluded(turn.events());
		if (!turn.timePassed()) {
			level.players().forEach(player -> report(player, turn.events()));
			intrigues.concluded(turn.events());
			moods.concluded(turn.events());
			vampires.arrived(turn.events());
			forts.concluded(turn.events());
			turn.events().stream().filter(e -> e.isType(Events.OPENED) && !e.fields().has("again") && breached != null).findFirst().ifPresent(e -> {
				Consumer<HistoricalEvent> then = breached;
				breached = null;
				then.accept(e);
			});
			// Whoever has something to say is there at once, and whoever was found out is gone.
			turn.events().stream().filter(e -> e.isType(Events.PROPHET) || e.isType(Events.CULT_FOUND) || Events.isCult(e)).forEach(e -> upkeep.refresh(History.id(e, History.SITE)));
			// The victors move in at once.
			turn.events().stream().filter(e -> e.isType(Events.SEIZED)).forEach(e -> upkeep.refresh(History.id(e, History.SITE)));
			return;
		}
		turn.raid().ifPresent(raids::expect);
		level.players().forEach(player -> announce(player, turn.events()));
		intrigues.concluded(turn.events());
	}

	private void show(Turn turn) {
		story = turn.story();
		ambitions = turn.ambitions();
		since = turn.since();
		seasons = turn.seasons();
		mad = turn.mad();
		plots = turn.plots();
		population = turn.population();
		walled = turn.walled();
		wilds.changed(turn.wilderness());
		townsChanged();
		campaigns = turn.campaigns();
		shortages = turn.shortages();
		plenties = turn.plenties();
		reigns.changed(turn.estates(), turn.claims());
		creeds.changed(turn.faiths());
		guilds = turn.guilds();
		doom = turn.doom();
		holders = turn.holders();
		CreatureModule.worldChanged(level, story.world());
		armies.sync(campaigns);
	}

	/** Tells the date, and the biggest news from places the player has been to. */
	private void announce(ServerPlayer player, List<HistoricalEvent> events) {
		player.sendSystemMessage(Component.literal(date() + ".").withStyle(ChatFormatting.GRAY));
		StoryData told = StoryData.of(level);
		StoryData.Journal journal = told.journal(player.getUUID());
		Teller teller = new Teller(story.history());
		// A town in need is no big news in the world, but a player who knows it may want to help.
		Stream.concat(events.stream().filter(e -> !e.fields().has(Events.PLAYER) && News.isBig(story.history(), e)), events.stream().filter(e -> e.isType(Events.SHORTAGE)))
			.filter(e -> isHeard(journal, e) && !journal.knownEvents().contains(e.id()) && teller.tell(e).isPresent()).limit(HEADLINES).forEach(e -> {
				player.sendSystemMessage(Component.literal("Word reaches you. " + teller.tell(e).orElseThrow()).withStyle(ChatFormatting.GOLD));
				journal.knownEvents().add(e.id());
				told.setDirty();
			});
		write(player, events, journal, teller);
		// In worlds from before, some went along who are still children.
		level.getEntities(EntityTypeTest.forClass(Villager.class), v -> Companions.isCompanionOf(v, player)).forEach(v -> {
			HistoricalFigure figure = story.world().figure(Inhabitants.figureId(v));
			if (figure == null || !Needs.isChild(figure, story.year())) return;
			Companions.part(v);
			player.sendSystemMessage(Component.literal(Names.title(figure.name()) + " is too young for the road, and goes home.").withStyle(ChatFormatting.YELLOW));
		});
	}

	/** How many lines there are about people the player knows. */
	private static final int LETTERS = 2;

	/** What became of friends and their families, and of those who hate the player, big news or not. */
	private void write(ServerPlayer player, List<HistoricalEvent> events, StoryData.Journal journal, Teller teller) {
		Set<Integer> known = Society.acquaintances(player).entrySet().stream().filter(e -> e.getValue().rank().compareTo(Regard.Rank.FRIENDLY) >= 0
			|| e.getValue().rank() == Regard.Rank.HATED).map(Map.Entry::getKey).collect(Collectors.toSet());
		if (known.isEmpty()) return;
		events.stream().filter(e -> e.isType(Events.GREW_UP) || e.isType(Events.HANDED_ON) || e.isType(Events.FEUD) || e.isType(Events.HEIR_BORN) || e.isType(Events.LINKED)
				|| e.isType("add hf entity link"))
			.filter(e -> Stream.of("hfid", "hfid_target", "target_hfid", "ruler_hfid", Events.TEACHER, Events.HEIR_OF).anyMatch(key -> concerns(known, e.fields().getInt(key))))
			.filter(e -> !journal.knownEvents().contains(e.id()) && teller.tell(e).isPresent()).limit(LETTERS).forEach(e -> {
				player.sendSystemMessage(Component.literal("You hear about people you know. " + teller.tell(e).orElseThrow()).withStyle(ChatFormatting.YELLOW));
				journal.knownEvents().add(e.id());
				StoryData.of(level).setDirty();
			});
	}

	private boolean concerns(Set<Integer> known, int figure) {
		HistoricalFigure someone = story.world().figure(figure);
		return known.contains(figure) || someone != null && Kin.parents(story.world(), someone).stream().anyMatch(p -> known.contains(p.id()));
	}

	/** People tell about places a player knows. When some leave one of these to found a village, that counts too. */
	private static boolean isHeard(StoryData.Journal journal, HistoricalEvent event) {
		return journal.visitedSites().contains(History.id(event, History.SITE)) || event.isType(Events.FOUNDED) && journal.visitedSites().contains(History.id(event, Events.ORIGIN));
	}

	/** Tells how a raid ended to those who were there. */
	private void report(ServerPlayer player, List<HistoricalEvent> events) {
		StoryData told = StoryData.of(level);
		Teller teller = new Teller(story.history());
		for (HistoricalEvent event : events) {
			StoryLevel.PlacedSite place = story.place(History.id(event, History.SITE)).orElse(null);
			if (event.fields().has(Events.PLAYER) || place == null || !isIn(player, place)
				|| told.journal(player.getUUID()).knownEvents().contains(event.id())) continue;
			// Forts tells about its own people.
			if (event.isType(Events.MOVED) && forts.at(place.site().id()).isPresent()) continue;
			teller.tell(event).ifPresent(line -> {
				player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GOLD));
				told.journal(player.getUUID()).knownEvents().add(event.id());
				told.setDirty();
			});
		}
	}

	static boolean isIn(ServerPlayer player, StoryLevel.PlacedSite place) {
		return place.distance(player.getBlockX(), player.getBlockZ()) <= place.plan().radius() + PRESENCE;
	}

	private Shield shield(StoryData told) {
		Set<Integer> sites = new HashSet<>(), figures = new HashSet<>(), artifacts = new HashSet<>(data.treasures()), watched = new HashSet<>(), marches = new HashSet<>();
		for (StoryLevel.PlacedSite place : story.places()) {
			int site = place.site().id();
			if (level.players().stream().noneMatch(p -> isIn(p, place))) continue;
			watched.add(site);
			story.history().livingAt(site).forEach(f -> figures.add(f.id()));
		}
		artifacts.addAll(data.gifts().keySet());
		caravans.shield(sites, figures);
		armies.shield(figures, marches);
		scarcity.shield(sites, figures);
		intrigues.shield(sites, figures);
		nights.shield(figures);
		Smiths.shield(level, sites, figures);
		Masters.shield(level, sites, figures);
		Jobs.shield(level, sites, figures);
		GuildModule.shield(level, sites, figures);
		// Nobody should find an answer gone that they came back for.
		vampires.scene().ifPresent(site -> {
			sites.add(site);
			story.history().livingAt(site).forEach(f -> figures.add(f.id()));
		});
		data.struggle().ifPresent(now -> {
			sites.add(now.mood().siteId());
			figures.add(now.mood().figureId());
		});
		// They are down there, wherever a player left them.
		story.world().figures().stream().map(HistoricalFigure::id).filter(ForgottenBeasts.met(level)::contains)
			.filter(id -> story.history().homeOf(story.world().figure(id)).isEmpty()).forEach(figures::add);
		// Their fate is the player's to share.
		story.world().figures().stream().map(HistoricalFigure::id).filter(id -> Companions.isCompanion(level, id)).forEach(figures::add);
		for (Deed deed : told.deeds()) {
			if (deed.kind() == Deed.Kind.RECLAIMED || deed.kind() == Deed.Kind.FOUNDED) {
				// Whatever happens to these people, the player should be there to see it.
				sites.add(deed.subjectId());
				story.history().livingAt(deed.subjectId()).forEach(f -> figures.add(f.id()));
			}
			if (deed.kind() == Deed.Kind.RETURNED) artifacts.add(deed.subjectId());
		}
		for (String key : told.promised()) {
			Quest quest = story.quest(key).orElse(null);
			if (quest == null) continue;
			sites.add(quest.giverSiteId());
			sites.add(quest.targetSiteId());
			if (quest.kind() == Quest.Kind.RECOVER_ARTIFACT) {
				artifacts.add(quest.targetId());
				story.history().artifact(quest.targetId()).map(Artifact::holderId).ifPresent(figures::add);
			} else if (quest.kind() != Quest.Kind.CLEAR_DUNGEON) {
				figures.add(quest.targetId());
			}
		}
		CivicModule.eachCreditor(level, story, ruler -> {
			figures.add(ruler.id());
			story.history().homeOf(ruler).ifPresent(site -> sites.add(site.id()));
		});
		// Whoever sets out after a rumor should find what they were told about.
		for (int site : told.rumored()) {
			sites.add(site);
			story.history().livingAt(site).forEach(f -> figures.add(f.id()));
			story.world().artifacts().stream().filter(a -> a.siteId() == site).forEach(a -> artifacts.add(a.id()));
		}
		return new Shield(sites, figures, artifacts, watched, marches);
	}
}
