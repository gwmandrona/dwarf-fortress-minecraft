package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.guild.Chapter;
import io.github.gwmandrona.dfworlds.guild.GuildOrder;
import io.github.gwmandrona.dfworlds.legend.Farewell;
import io.github.gwmandrona.dfworlds.legend.Feat;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import java.util.*;
import java.util.stream.Stream;

/**
 * Continues history one season at a time. Rulers, avengers and beasts act on their {@link Ambition}, and everything they
 * do becomes an event. A light version of what Dwarf Fortress does while it makes a world, not a copy of it.
 *
 * <p>Two rules keep a world from emptying: no people loses its last home, and ruins near living towns are resettled.
 */
public final class Chronicler {
	static final int SEASON_LENGTH = 100_800;
	/** How far, in world tiles, armies and beasts go. */
	/** How likely a forgotten beast or titan is to appear in a season, and how many there may be above ground. */
	private static final double RISES = 0.12;
	private static final int MOST_ABROAD = 3;
	private static final int MARCH = 14;
	private static final int PROWL = 9;
	private static final int MOST_WARS = 2;
	/** Chances in each season of a war that either side sends an army, and the same where a player is near enough to meet it. */
	private static final double AGGRESSOR_MARCHES = 0.25, DEFENDER_MARCHES = 0.125, MARCHES_IN_SIGHT = 0.45;
	/** Chance that the defenders send an army to meet the one that comes. */
	private static final double SORTIE = 0.4;
	/** What part of a people goes to war, and what part of it goes out to meet an enemy. */
	private static final double LEVY = 0.35, FIELD_LEVY = 0.2;
	private static final int SMALLEST_ARMY = 12;
	/** So many caravans bring a town all that it lacks. */
	private static final int CARAVANS = 4;
	/** Years without an attack on any town. */
	private static final int LONG_PEACE = 20;
	/** Larger towns keep a longer list of names in the export, but only this many are replaced as they die. */
	private static final int MOST_NAMED = 24;
	/** Chance of a wedding in each town and season. */
	private static final double WEDDINGS = 0.05;
	private static final int MARRY_BEFORE = 60;
	private static final int FEWEST_NAMED = 4;
	/** One for each corner of the square. */
	public static final int MOST_STATUES = 4;
	/** What someone with nothing special about them does, for newcomers. */
	static final List<String> JOBS = List.of("standard", "farmer", "trader", "axeman", "swordsman", "bowman", "blacksmith", "mason", "weaver");
	/** What those do who set out for a player's fortress. */
	private static final List<String> SETTLERS = List.of("farmer", "farmer", "miner", "miner", "mason", "carpenter",
		"woodcutter", "blacksmith", "brewer", "cook", "axeman", "swordsman", "hammerman", "standard");

	private final Present present;
	private final long seed;
	private final int exportYear;
	private final NameMaker names;
	private final Map<Integer, Integer> namedAtExport = new HashMap<>();
	private final List<String> beastRaces;
	private final int beastsAtExport;

	private final Schemers schemers;
	private final Settlers settlers;
	private final Wilds wilds;
	private final Families families;
	private final Markets markets;
	private final Lords lords;
	private final Preachers preachers;
	private final Guildsmen guildsmen;
	private final Trolls trolls;
	private final Dooms dooms;
	private Land land;

	private History history;
	private Ambitions ambitions;

	/** How often forgotten beasts and titans appear, or null for never. */
	private Strength stirring = Strength.USUAL;
	private Raid raid;

	private Shield shield = Shield.NONE;
	private Random random;
	private int clock;
	/** Settlements around the players. */
	private Set<Integer> stage = Set.of();
	private List<HistoricalEvent> events;

	/** @param since what has happened since the export, as {@link #pass} returned it */
	public Chronicler(DfWorld export, List<HistoricalEvent> since, long seed) {
		this.seed = seed;
		exportYear = export.currentYear();
		names = new NameMaker(export);
		Present start = new Present(export, List.of());
		start.inhabited().forEach(site -> namedAtExport.put(site, start.residents(site).size()));
		List<HistoricalFigure> beasts = export.figures().stream().filter(f -> f.isAlive() && isLoneBeast(start, f) && !Nightfolk.isTroll(export, f)).toList();
		beastRaces = beasts.stream().map(HistoricalFigure::race).toList();
		beastsAtExport = beasts.size();
		present = since.isEmpty() ? start : new Present(export, since);
		schemers = new Schemers(this, present);
		settlers = new Settlers(this, present);
		wilds = new Wilds(this, present);
		families = new Families(this, present, export);
		markets = new Markets(this, present);
		lords = new Lords(this, present);
		preachers = new Preachers(this, present);
		guildsmen = new Guildsmen(this, present);
		trolls = new Trolls(this, present, (int) export.figures().stream().filter(f -> f.isAlive() && Nightfolk.isTroll(export, f)).count());
		dooms = new Dooms(this, present);
		land = Land.of(export);
		remember();
	}

	private void remember() {
		history = new History(present.toWorld());
		ambitions = new Ambitions(history);
	}

	/** The world after the last season that passed. */
	public History history() { return history; }
	public Ambitions ambitions() { return ambitions; }
	public Present present() { return present; }
	Shield shield() { return shield; }
	Random random() { return random; }
	Markets markets() { return markets; }
	long seed() { return seed; }
	Settlers settlers() { return settlers; }
	Wilds wilds() { return wilds; }
	Trolls trolls() { return trolls; }

	/**
	 * Lets one season go by.
	 *
	 * @param deeds what players did since the last season
	 * @return everything that happened, to be saved and handed to a new Chronicler after a restart
	 */
	public List<HistoricalEvent> pass(Shield shield, List<Deed> deeds) { return pass(shield, deeds, Strength.USUAL); }

	public List<HistoricalEvent> pass(Shield shield, List<Deed> deeds, Strength danger) { return pass(shield, deeds, danger, Strength.USUAL); }

	/**
	 * @param danger  how often raids come to towns with a player in them. It changes nothing else.
	 * @param schemes how busy villains are, or null if they do nothing at all
	 */
	public List<HistoricalEvent> pass(Shield shield, List<Deed> deeds, Strength danger, Strength schemes) {
		this.shield = shield;
		random = new Random(seed * 31 + present.seasons());
		events = new ArrayList<>();
		clock = 0;
		deeds.forEach(this::record);
		madness();
		wars();
		beasts();
		demons();
		avengers();
		markets.season();
		lords.season();
		towns();
		makers();
		oldAge();
		families.births();
		newcomers();
		families.comingsOfAge();
		successions();
		raid = raids(danger);
		weddings();
		statues();
		schemers.season(schemes);
		// After everything that anyone can die of.
		families.legacies();
		// Dice of nearly the same seed fall nearly the same at first, so the seed is spread out.
		rise(new Random((seed * 41 + present.seasons()) * 0x9E3779B97F4A7C15L));
		wilds.season(new Random(seed * 37 + present.seasons()), stage);
		preachers.season(stage);
		trolls.season(new Random((seed * 43 + present.seasons()) * 0x9E3779B97F4A7C15L), stage);
		guildsmen.season(new Random((seed * 47 + present.seasons()) * 0x9E3779B97F4A7C15L), stage);
		dooms.season(new Random((seed * 59 + present.seasons()) * 0x9E3779B97F4A7C15L), stage);
		// Last, because the year turns with it.
		happen(SEASON);
		remember();
		return List.copyOf(events);
	}

	/** Where new villages may stand from now on. {@link Land#NONE} if there should be none. */
	public void settleOn(Land land) { this.land = land; }

	/** How often forgotten beasts climb out of the caverns and titans come from now on, or null for never. Not saved. */
	public void stir(Strength stirring) { this.stirring = stirring; }

	/** How often night trolls carry people off and necromancers experiment from now on, or null for never. Not saved. */
	public void haunt(Strength strength) { trolls.set(strength); }

	/** The civilization that holds each place where somebody lives. */
	public Map<Integer, Integer> holders() {
		Map<Integer, Integer> all = new HashMap<>();
		for (Site site : present.sites()) if (present.holderOf(site) >= 0) all.put(site.id(), present.holderOf(site));
		return Map.copyOf(all);
	}

	/** How fast the great threat of this world grows from now on, or null if it stands still. Not saved. */
	public void threaten(Strength strength) { dooms.set(strength); }

	/** A player does something against the great threat. No time passes, and nothing happens if it makes no sense any more. */
	public List<HistoricalEvent> defy(String hero, Defiance act, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		dooms.act(hero, act);
		return close();
	}

	/**
	 * For trying it out. Has a threat begin if there is none, and grow.
	 *
	 * @param origin where it should come from, or null for anywhere
	 * @param stage  where it should stand, at least
	 * @param hold   a tile where a foothold should rise, or null
	 */
	public List<HistoricalEvent> hasten(Origin origin, int stage, Coord hold, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		if (present.doom() == null || present.doom().isOver()) dooms.begin(origin, random);
		dooms.hurry(stage);
		if (hold != null) dooms.raiseAt(hold, random);
		return close();
	}

	/** Leaves the land on these tiles as it is, because players live there, or all of it if {@code all}. Not saved. */
	public void spare(Set<Coord> tiles, boolean all) { wilds.spare(tiles, all); }

	/** A player broke the hold of evil on a tile. No time passes. */
	public List<HistoricalEvent> cleanse(Coord tile, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		if (present.tile(tile).isEvil()) wilds.cleanse(tile, player);
		remember();
		return List.copyOf(events);
	}

	/**
	 * Has a tile change now. For trying it out. No time passes.
	 *
	 * @param evil true to have the nearest necromancer or demon make it evil, false to have the nearest beast claim it
	 */
	public List<HistoricalEvent> shift(Coord tile, boolean evil, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		if (evil && !present.tile(tile).isEvil()) {
			wilds.sources().stream().min(Comparator.comparingInt(s -> Wilds.distance(s.at().coord(), tile))).ifPresent(s -> wilds.blight(s.figure(), s.at().id(), tile));
		} else if (!evil && present.claimOf(tile) == null) {
			loneBeasts().stream().min(Comparator.comparingInt(b -> Wilds.distance(present.site(present.homeOf(b.id())).coord(), tile)))
				.ifPresent(b -> wilds.claim(b.id(), present.homeOf(b.id()), tile));
		}
		remember();
		return List.copyOf(events);
	}

	/** Whether towns run short of things from now on. If not, the next season ends what is short now. */
	public void trade(boolean on) { markets.turn(on); }

	/** @param hard false if no winter should be a hard one */
	public void winters(boolean hard) { markets.winters(hard); }

	/** Whether people rise against players who rule them badly. */
	public void unrest(boolean on) { lords.unrest(on); }

	/**
	 * Whether faiths change from now on. If not, everybody keeps the one they have.
	 *
	 * @param cults how busy cults are, or null for never
	 */
	public void believe(boolean faiths, Strength cults) { preachers.set(faiths, cults); }

	/** A player does something for a faith, or against it. No time passes, and nothing happens if it makes no sense any more. */
	public List<HistoricalEvent> preach(String hero, Calling calling, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		preachers.act(hero, calling);
		return close();
	}

	/** Whether guilds change by themselves from now on. Not saved. */
	public void unite(boolean guilds) { guildsmen.set(guilds); }

	/** How every guild stands, and what its council talks about this season. */
	public List<Chapter> guilds() { return guildsmen.survey(); }

	/** A player does something for a guild, or against it. No time passes, and nothing happens if it makes no sense any more. */
	public List<HistoricalEvent> guild(String hero, GuildOrder order, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		guildsmen.act(hero, order);
		return close();
	}

	/** A prophet arises, or a cult begins, in this town or the nearest one where that can be. For trying it out. */
	public List<HistoricalEvent> stirFaith(int site, boolean cult, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		preachers.test(site, cult);
		return close();
	}

	/** A holy war begins somewhere. For trying it out. */
	public List<HistoricalEvent> holyWar(Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		preachers.testWar();
		return close();
	}

	/** A troll got away with someone before the eyes of a player. No time passes. */
	public List<HistoricalEvent> carryOff(int troll, int victim, int town, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		trolls.take(present.figure(troll), present.figure(victim), town);
		return close();
	}

	/** A player frees someone from a lair. No time passes. */
	public List<HistoricalEvent> rescue(int captive, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		trolls.release(captive, player);
		return close();
	}

	/** A night troll settles in the nearest empty place. For trying it out. */
	public List<HistoricalEvent> lureTroll(int town, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		trolls.settleNear(town, random);
		return close();
	}

	/** What each player with a title can see and do. */
	public List<Estate> estates() { return lords.survey(); }

	/** A player gives an order, or asks somebody for something and gets it. No time passes, and nothing happens if it makes no sense any more. */
	public List<HistoricalEvent> rule(String hero, Order order, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		lords.carryOut(hero, order);
		return close();
	}

	/** Has wars be fought rather among these settlements than elsewhere, because players are near them. Not saved. */
	public void drawTo(Set<Integer> sites) { stage = Set.copyOf(sites); }

	/** The attack that the last season brought to a town with a player in it, if any. */
	public Optional<Raid> raid() { return Optional.ofNullable(raid); }

	/** An attack on this town by an enemy at war with it, or else by a beast, however far away. For trying one out. */
	public Optional<Raid> raidOn(int town, Shield shield) {
		this.shield = shield;
		Site site = present.site(town);
		int holder = site == null ? -1 : present.holderOf(site);
		if (holder < 0) return Optional.empty();
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.told().size());
		Map<Integer, List<Site>> realms = realms();
		for (EventCollection war : present.wars()) {
			int enemy = enemyIn(war, holder);
			if (realms.containsKey(enemy)) return Optional.of(army(town, holder, enemy, realms));
		}
		if (present.isPlayersOwn(town)) {
			Raid siege = siege(site, holder, realms);
			if (siege != null) return Optional.of(siege);
		}
		return any(loneBeasts()).map(beast -> new Raid(town, -1, holder, beast.id(), 1));
	}

	/**
	 * Writes down how a raid ended. No time passes.
	 *
	 * @param held   true if the town was not taken
	 * @param helper a player who fought for the town, or an empty string
	 * @param deeds  what players did since the last season or raid, such as killing the leader
	 */
	public List<HistoricalEvent> conclude(Raid raid, boolean held, String helper, Shield shield, List<Deed> deeds) {
		return conclude(raid, held, helper, "", shield, deeds);
	}

	/** @param foe a player who fought for the raiders, or an empty string */
	public List<HistoricalEvent> conclude(Raid raid, boolean held, String helper, String foe, Shield shield, List<Deed> deeds) {
		this.shield = shield;
		// Told events are counted too, so that two raids in one season differ.
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.told().size());
		events = new ArrayList<>();
		// After everything else this season, which was worked out before the raid came.
		clock = SEASON_LENGTH / 2;
		deeds.forEach(this::record);
		int town = raid.siteId(), owner = present.site(town).ownerId();
		int lost = (int) (present.people(town) * (held ? 0.03 : 0.2));
		if (raid.isBeast()) {
			happen(BEAST_ATTACKED, "attacker_hfid", raid.leaderId(), "defender_civ_id", raid.defenderId(), "site_civ_id", owner, "site_id", town,
				"lost", lost, "held", held, "helper", helper);
			if (!held && present.figure(raid.leaderId()).isAlive() && ambitions.of(present.figure(raid.leaderId())).kind() == Ambition.Kind.HOARD) {
				loot(present.site(town)).ifPresent(a -> happen(CLAIMED, "artifact_id", a.id(), "hist_figure_id", raid.leaderId(), "site_id", town));
			}
		} else {
			happen(ATTACKED, "attacker_civ_id", raid.attackerId(), "defender_civ_id", raid.defenderId(), "site_civ_id", owner, "site_id", town,
				"attacker_general_hfid", raid.leaderId(), "defender_general_hfid", -1, "lost", lost, "held", held, "helper", helper,
				WITH_ATTACKERS, foe, CAMPAIGN, raid.campaign());
			// The player saw the town stand, so it is never razed. One they care about does not change hands either.
			boolean mayFall = !shield.sites().contains(town) && hasHomesLeft(realms().getOrDefault(raid.defenderId(), List.of()));
			if (!held && mayFall && chance(0.4)) {
				seize(raid.attackerId(), raid.defenderId(), present.site(town), realms().getOrDefault(raid.attackerId(), List.of()));
			} else if (!held) {
				happen(PLUNDERED, "attacker_civ_id", raid.attackerId(), "defender_civ_id", raid.defenderId(), "site_id", town, "lost", 0);
				sack(present.site(town), raid.attackerId());
			}
		}
		successions();
		remember();
		return List.copyOf(events);
	}

	HistoricalEvent happen(String type, Object... fields) {
		clock = Math.min(SEASON_LENGTH - 1, clock + random.nextInt(400));
		HistoricalEvent event = present.happen(present.year(), present.season() * SEASON_LENGTH + clock, type, fields);
		events.add(event);
		return event;
	}

	boolean chance(double odds) { return random.nextDouble() < odds; }

	<T> Optional<T> any(List<T> from) {
		return from.isEmpty() ? Optional.empty() : Optional.of(from.get(random.nextInt(from.size())));
	}

	// --- What players did --------------------------------------------------------------------------------------------

	void record(Deed deed) {
		switch (deed.kind()) {
			case DRAINED -> {
				HistoricalFigure figure = present.figure(deed.subjectId());
				if (figure != null && figure.isAlive()) {
					happen(DIED, "hfid", figure.id(), "slayer_hfid", -1, "cause", "drained", "site_id", deed.siteId(),
						PLAYER, deed.player());
				}
			}
			case UNMASKED, FLED -> {
				HistoricalFigure mask = present.figure(deed.subjectId());
				if (mask != null && mask.isAlive()) {
					happen(deed.kind() == Deed.Kind.FLED ? FLED : UNMASKED, "hfid", Curses.vampireBehind(mask), MASK, mask.id(), "site_id", deed.siteId(),
						PLAYER, deed.player());
				}
			}
			case SLEW, DIED -> {
				HistoricalFigure figure = present.figure(deed.subjectId());
				if (figure == null || !figure.isAlive()) return;
				happen(DIED, "hfid", figure.id(), "slayer_hfid", -1, "cause", deed.kind() == Deed.Kind.SLEW ? "struck" : "", "site_id", deed.siteId(),
					PLAYER, deed.player());
				trolls.release(deed.player());
			}
			case RETURNED -> happen(STORED, "artifact_id", deed.subjectId(), "hist_figure_id", -1, "site_id", deed.siteId(), PLAYER, deed.player());
			case RECLAIMED -> {
				Site site = present.site(deed.subjectId());
				if (site != null) happen(RECLAIMED, "civ_id", site.civId(), "site_id", site.id(), PLAYER, deed.player());
			}
			case GIFTED -> happen(GIVEN, "artifact_id", deed.subjectId(), "site_id", deed.siteId(), PLAYER, deed.player());
			case BROUGHT_HOME -> happen(BROUGHT_HOME, "hfid", deed.subjectId(), "site_id", deed.siteId(), PLAYER, deed.player());
			case CLEARED -> happen(CLEARED, "site_id", deed.siteId(), PLAYER, deed.player());
			case SEALED -> happen(CLOSED, "hfid", deed.subjectId(), "site_id", deed.siteId(), PLAYER, deed.player());
			case UNSEALED -> happen(OPENED, "hfid", deed.subjectId(), "site_id", deed.siteId(), AGAIN, true, PLAYER, deed.player());
			// Written down when it happened, or known only to the player.
			case EXPOSED, BREACHED, FOUNDED, BECAME_VILLAGE, BECAME_TOWN, LEARNED_SECRETS, SETTLED -> { }
		}
	}

	// --- War and peace -----------------------------------------------------------------------------------------------

	private void wars() {
		for (Campaign campaign : List.copyOf(present.campaigns())) {
			if (!shield.campaigns().contains(campaign.id())) finish(campaign);
		}
		Map<Integer, List<Site>> realms = realms();
		for (EventCollection war : present.wars()) {
			if (!realms.containsKey(war.aggressorId()) || !realms.containsKey(war.defenderId())) continue;
			int seasons = (present.year() - Math.max(war.startYear(), exportYear)) * 4;
			if (chance(Math.min(0.12, seasons * 0.005))) {
				if (!lords.offerPeace(war)) happen(PEACE, "source", war.defenderId(), "destination", war.aggressorId(), "site_id", realms.get(war.defenderId()).getFirst().id());
			} else {
				boolean near = Stream.of(war.aggressorId(), war.defenderId()).allMatch(civ -> realms.get(civ).stream().anyMatch(s -> stage.contains(s.id())));
				if (chance(near ? MARCHES_IN_SIGHT : AGGRESSOR_MARCHES)) march(realms, war.aggressorId(), war.defenderId());
				if (chance(near ? MARCHES_IN_SIGHT / 2 : DEFENDER_MARCHES)) march(realms, war.defenderId(), war.aggressorId());
			}
		}
		boolean restless = isPeaceOld();
		for (int civ : List.copyOf(realms.keySet())) {
			Entity realm = present.entity(civ);
			HistoricalFigure ruler = ambitions.rulerOf(realm).map(r -> present.figure(r.id())).filter(HistoricalFigure::isAlive).orElse(null);
			if (ruler == null) continue;
			hunger(realms, realm);
			rule(realms, realm, ruler, ambitions.of(ruler), restless);
		}
	}

	/** Settlements by the civilization that holds them. */
	Map<Integer, List<Site>> realms() {
		Map<Integer, List<Site>> realms = new TreeMap<>();
		for (Site site : present.sites()) {
			int holder = present.holderOf(site);
			if (holder >= 0) realms.computeIfAbsent(holder, k -> new ArrayList<>()).add(site);
		}
		return realms;
	}

	/** True if no town was attacked for so long that nobody remembers what it is like. */
	private boolean isPeaceOld() {
		int since = present.told().reversed().stream().filter(e -> e.type().equals(ATTACKED) || e.type().equals(BATTLE)).findFirst().map(HistoricalEvent::year).orElse(exportYear);
		return present.year() - since >= LONG_PEACE;
	}

	private void rule(Map<Integer, List<Site>> realms, Entity realm, HistoricalFigure ruler, Ambition ambition, boolean restless) {
		if (ambition.kind() == Ambition.Kind.RECOVER && chance(0.05)) quest(realms.get(realm.id()), ruler, present.artifact(ambition.targetId()));
		int wanted = switch (ambition.kind()) {
			case PUNISH -> ambition.targetId();
			case CONQUER -> present.holderOf(present.site(ambition.targetId()));
			case RECOVER -> {
				Site keep = keepOf(present.artifact(ambition.targetId()));
				yield keep == null ? -1 : present.holderOf(keep);
			}
			case AVENGE -> {
				HistoricalFigure killer = present.figure(ambition.targetId());
				Site home = killer == null ? null : present.site(present.homeOf(killer.id()));
				yield home == null || Beasts.isBeast(killer) ? -1 : present.holderOf(home);
			}
			default -> -1;
		};
		// Rulers with other worries look at their neighbours too once peace has lasted long enough. Else a world can fall asleep.
		int enemy = wanted < 0 && restless ? ambitions.neighbour(realm).map(present::holderOf).orElse(-1) : wanted;
		declare(realms, realm, enemy, restless ? 4 : 1, wanted < 0 ? "" : ambition.kind().name(), wanted < 0 ? -1 : ambition.targetId());
	}

	/** A people that goes without bread looks at the barns of its neighbours. */
	private void hunger(Map<Integer, List<Site>> realms, Entity realm) {
		List<Site> ours = realms.get(realm.id());
		ours.stream().filter(s -> present.shortages().containsKey(s.id()) && present.shortages().get(s.id()).ware() == Ware.FOOD
			&& present.seasons() > present.shortages().get(s.id()).since()).findFirst()
			.ifPresent(hungry -> realms.entrySet().stream().filter(e -> e.getKey() != realm.id()).flatMap(e -> e.getValue().stream())
				.filter(s -> !present.isPlayersOwn(s.id()) && !present.shortages().containsKey(s.id()) && Ambitions.distance(s, hungry) <= MARCH)
				.min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, hungry)).thenComparingInt(Site::id))
				.ifPresent(full -> declare(realms, realm, present.holderOf(full), 2, "HUNGER", hungry.id())));
	}

	/** War, if chance and good sense allow it. {@code reason} and {@code target} are what it is about. */
	private void declare(Map<Integer, List<Site>> realms, Entity realm, int enemy, double eager, String reason, int target) {
		if (enemy < 0 || enemy == realm.id() || !realms.containsKey(enemy)) return;
		List<EventCollection> wars = present.wars();
		if (wars.stream().filter(w -> involves(w, realm.id())).count() >= MOST_WARS || !canFight(realms, realm.id(), enemy)) return;
		if (strength(realms.get(realm.id())) * 3 < strength(realms.get(enemy))) return;
		if (!chance(0.008 * Ambitions.aggression(realm) * eager)) return;
		war(realm.id(), enemy, reason, target);
	}

	/** True if one people could begin a war with another: they are at peace, an army can get there, and neither has too many enemies. */
	boolean canFight(Map<Integer, List<Site>> realms, int attacker, int defender) {
		return !atWar(attacker, defender) && Stream.of(attacker, defender).allMatch(civ -> present.wars().stream().filter(w -> involves(w, civ)).count() <= MOST_WARS)
			&& target(realms.get(attacker), realms.get(defender)).isPresent();
	}

	void war(int attacker, int defender, String reason, int target, Object... more) {
		String name = names.thing(random).map(n -> "the war of " + n).orElse("");
		happen(WAR, and(new Object[] {"name", name, "aggressor_ent_id", attacker, "defender_ent_id", defender, "site_id", realms().get(defender).getFirst().id(),
			"reason", reason, "target", target}, more));
	}

	/** The settlement that keeps an artifact, or null if a person has it. */
	private Site keepOf(Artifact artifact) {
		return artifact == null || artifact.holderId() >= 0 || shield.artifacts().contains(artifact.id()) ? null : present.site(artifact.siteId());
	}

	/** Somebody goes to fetch an artifact from the thief or the ruin that has it, and may not come back. */
	private void quest(List<Site> ours, HistoricalFigure ruler, Artifact artifact) {
		if (artifact == null || shield.artifacts().contains(artifact.id())) return;
		HistoricalFigure thief = present.figure(artifact.holderId());
		Site place = present.site(thief != null ? present.homeOf(thief.id()) : artifact.siteId());
		boolean guarded = thief != null && thief.isAlive();
		// Another people does not hand it over to a single stranger. That takes a war.
		if (place == null || isSafe(place) || !guarded && present.people(place.id()) > 0 || reach(ours, place) > 2 * MARCH) return;
		if (guarded && shield.figures().contains(thief.id())) return;
		HistoricalFigure hero = any(soldiers(ours).stream().filter(f -> f.id() != ruler.id() && !holdsOffice(f)).toList()).orElse(null);
		if (hero == null) return;
		if (!chance(!guarded ? 0.8 : Beasts.isBeast(thief) ? 0.35 : 0.6)) {
			if (guarded || chance(0.5)) kill(hero, thief, place.id(), "struck");
			return;
		}
		int home = present.homeOf(ruler.id()) >= 0 ? present.homeOf(ruler.id()) : ours.getFirst().id();
		List<Integer> hoard = guarded ? thief.heldArtifactIds() : List.of();
		if (guarded) kill(thief, hero, place.id(), "struck");
		happen(RECOVERED, "artifact_id", artifact.id(), "hist_figure_id", hero.id(), "site_id", place.id(), SENT_BY, ruler.id());
		happen(STORED, "artifact_id", artifact.id(), "hist_figure_id", hero.id(), "site_id", home);
		for (int other : hoard) {
			if (other != artifact.id()) happen(STORED, "artifact_id", other, "hist_figure_id", hero.id(), "site_id", home);
		}
	}

	boolean holdsOffice(HistoricalFigure figure) {
		return figure.entityLinks().stream().map(l -> present.entity(l.entityId())).filter(Objects::nonNull)
			.anyMatch(e -> e.assignments().stream().anyMatch(a -> a.figureId() == figure.id()));
	}

	/** The town changes hands. A few soldiers settle there, and one of them rules it. */
	private void seize(int attacker, int defender, Site town, List<Site> ours) {
		List<HistoricalFigure> garrison = new ArrayList<>(soldiers(ours.stream().filter(s -> present.residents(s.id()).size() > FEWEST_NAMED).toList())
			.stream().filter(f -> !holdsOffice(f)).toList());
		happen(SEIZED, "attacker_civ_id", attacker, "defender_civ_id", defender, "new_site_civ_id", attacker, "site_id", town.id());
		Collections.shuffle(garrison, random);
		garrison = garrison.subList(0, Math.min(3, garrison.size()));
		for (HistoricalFigure soldier : garrison) {
			happen(MOVED, "hfid", soldier.id(), "state", "settled", "reason", "conquest", "site_id", town.id());
		}
		if (!garrison.isEmpty()) {
			happen(GOVERNOR, "attacker_civ_id", attacker, "new_site_civ_id", attacker, "new_leader_hfid", garrison.getFirst().id(), "site_id", town.id());
		}
	}

	private static boolean involves(EventCollection war, int civ) { return war.aggressorId() == civ || war.defenderId() == civ; }

	/** Nothing is decided by chance in towns a player cares about, or is in. */
	boolean isSafe(Site site) {
		return site != null && (shield.sites().contains(site.id()) || shield.watched().contains(site.id()));
	}

	private int strength(List<Site> sites) { return sites.stream().mapToInt(s -> present.people(s.id())).sum(); }

	/** The enemy settlement closest to home that may be attacked. */
	private Optional<Site> target(List<Site> ours, List<Site> theirs) {
		return theirs.stream().filter(s -> !isSafe(s)).filter(s -> reach(ours, s) <= MARCH)
			.min(Comparator.comparingInt((Site s) -> reach(ours, s)).thenComparingInt(Site::id));
	}

	/** All of those, the closest first. */
	List<Site> targets(Map<Integer, List<Site>> realms, int attacker, int defender) {
		List<Site> ours = realms.get(attacker);
		return realms.get(defender).stream().filter(s -> !isSafe(s) && reach(ours, s) <= MARCH)
			.sorted(Comparator.comparingInt((Site s) -> reach(ours, s)).thenComparingInt(Site::id)).toList();
	}

	private static int reach(List<Site> from, Site to) {
		return from.stream().mapToInt(s -> Ambitions.distance(s, to)).min().orElse(Integer.MAX_VALUE);
	}

	/** An army sets out. What comes of it shows when it gets there, or when the next season begins. */
	private void march(Map<Integer, List<Site>> realms, int attacker, int defender) {
		List<Site> ours = realms.get(attacker), theirs = realms.get(defender);
		// A player on the throne sends armies out themself.
		if (lords.rules(attacker) || present.campaigns().stream().anyMatch(c -> c.isBetween(attacker, defender))) return;
		// Usually the nearest town, but not always, so a border fortress does not take every blow.
		Site keep = coveted(attacker);
		List<Site> seen = theirs.stream().filter(s -> stage.contains(s.id())).toList();
		Site target = keep != null && theirs.contains(keep) && !isSafe(keep) && reach(ours, keep) <= MARCH ? keep
			: chance(0.3) ? any(theirs).filter(s -> !isSafe(s) && reach(ours, s) <= MARCH).orElse(null)
			: target(ours, seen).or(() -> target(ours, theirs)).orElse(null);
		if (target == null || present.people(target.id()) == 0) return;
		muster(ours, theirs, attacker, defender, target, chance(SORTIE));
	}

	/** A player sends an army against this town. */
	void muster(int attacker, Site target, Object... more) {
		Map<Integer, List<Site>> realms = realms();
		int defender = present.holderOf(target);
		muster(realms.get(attacker), realms.get(defender), attacker, defender, target, chance(SORTIE), more);
	}

	private void muster(List<Site> ours, List<Site> theirs, int attacker, int defender, Site target, boolean met, Object... more) {
		int origin = ours.stream().min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, target)).thenComparingInt(Site::id)).orElseThrow().id();
		int general = any(soldiers(ours)).map(HistoricalFigure::id).orElse(-1), captain = any(soldiers(theirs)).map(HistoricalFigure::id).orElse(-1);
		happen(MARCHED, and(new Object[] {"attacker_civ_id", attacker, "defender_civ_id", defender, "site_id", target.id(), ORIGIN, origin, "attacker_general_hfid", general,
			"defender_general_hfid", met ? captain : -1, "size", levy(ours, LEVY), "field_size", met ? levy(theirs, FIELD_LEVY) : 0}, more));
	}

	private int levy(List<Site> realm, double share) { return Math.max(SMALLEST_ARMY, (int) (strength(realm) * share)); }

	/** The settlement that keeps an artifact which this people's ruler wants back, or null. */
	private Site coveted(int civ) {
		Ambition wish = ambitions.rulerOf(present.entity(civ)).map(ambitions::of).orElse(null);
		return wish == null || wish.kind() != Ambition.Kind.RECOVER ? null : keepOf(present.artifact(wish.targetId()));
	}

	/** Lets chance decide everything that still lies before an army. */
	private void finish(Campaign campaign) {
		if (hasPoint(campaign) && campaign.fieldSize() > 0) meet(campaign);
		Campaign left = present.campaign(campaign.id());
		if (left != null) storm(left);
	}

	/** False, and the army goes home, if its enemy does not hold the town any more or nothing may happen there. */
	private boolean hasPoint(Campaign campaign) {
		Site target = present.site(campaign.targetId());
		if (!isSafe(target) && present.holderOf(target) == campaign.defenderId() && realms().containsKey(campaign.attackerId())) return true;
		turnBack(campaign, "");
		return false;
	}

	private void turnBack(Campaign campaign, String helper) {
		happen(TURNED_BACK, "attacker_civ_id", campaign.attackerId(), "defender_civ_id", campaign.defenderId(), "site_id", campaign.targetId(),
			CAMPAIGN, campaign.id(), WITH_DEFENDERS, helper);
	}

	/** Two armies meet where nobody sees it. */
	private void meet(Campaign campaign) {
		double attack = campaign.size() * campaign.edge() / 100.0 * (0.5 + random.nextDouble()), defence = campaign.fieldSize() * (0.5 + random.nextDouble());
		boolean won = attack > defence;
		int left = (int) (campaign.size() * (won ? 1 - Math.min(0.5, 0.4 * defence / Math.max(1, attack)) : 0.5));
		fought(campaign, won, Math.max(1, left), won ? campaign.fieldSize() / 2 : campaign.fieldSize() * 3 / 4, "", "");
		HistoricalFigure general = present.figure(campaign.generalId()), captain = present.figure(campaign.fieldGeneralId());
		if (general != null && captain != null && general.isAlive() && captain.isAlive() && chance(0.4)) {
			kill(won ? captain : general, won ? general : captain, -1, "struck");
		}
	}

	/** Where a player saw the armies meet that are written about right now, in blocks, or null. */
	private int[] seenAt;

	private void fought(Campaign campaign, boolean won, int left, int fieldLeft, String withAttackers, String withDefenders) {
		// A town does not empty because of one battle. Some come home later.
		int lost = Math.max(0, campaign.size() - left) / 3, theirs = Math.max(0, campaign.fieldSize() - fieldLeft) / 3;
		List<Object> facts = new ArrayList<>(List.of("attacker_civ_id", campaign.attackerId(), "defender_civ_id", campaign.defenderId(), "site_id", campaign.targetId(), ORIGIN, campaign.originId(),
			"attacker_general_hfid", campaign.generalId(), "defender_general_hfid", campaign.fieldGeneralId(), CAMPAIGN, campaign.id(), "won", won, "size", left,
			"attackers_lost", lost, "defenders_lost", theirs, WITH_ATTACKERS, withAttackers, WITH_DEFENDERS, withDefenders));
		if (seenAt != null) facts.addAll(List.of("x", seenAt[0], "z", seenAt[1]));
		happen(BATTLE, facts.toArray());
	}

	/** An army falls upon the town it came for. */
	private void storm(Campaign campaign) {
		if (!hasPoint(campaign)) return;
		int attacker = campaign.attackerId(), defender = campaign.defenderId();
		Map<Integer, List<Site>> realms = realms();
		List<Site> ours = realms.get(attacker), theirs = realms.get(defender);
		Site target = present.site(campaign.targetId()), keep = coveted(attacker);
		// Whoever wants it back may fall in this battle.
		Artifact prize = keep == null ? null : present.artifact(ambitions.rulerOf(present.entity(attacker)).map(ambitions::of).orElseThrow().targetId());
		double attack = campaign.size() * campaign.edge() / 100.0 * (0.5 + random.nextDouble());
		double defence = (present.people(target.id()) + strength(theirs) * 0.1) * (0.5 + random.nextDouble());
		boolean won = attack > defence;
		int lost = (int) (present.people(target.id()) * (won ? 0.3 : 0.1));
		HistoricalFigure leader = present.figure(campaign.generalId());
		int general = leader != null && leader.isAlive() ? leader.id() : any(soldiers(ours)).map(HistoricalFigure::id).orElse(-1);
		happen(ATTACKED, "attacker_civ_id", attacker, "defender_civ_id", defender, "site_civ_id", target.ownerId(), "site_id", target.id(),
			"attacker_general_hfid", general, "defender_general_hfid", -1, "lost", lost, CAMPAIGN, campaign.id());
		List<HistoricalFigure> defenders = soldiers(List.of(target));
		List<HistoricalFigure> attackers = soldiers(ours);
		any(attackers).ifPresent(killer -> any(defenders).filter(v -> v.id() != killer.id()).ifPresent(v -> kill(v, killer, target.id(), "struck")));
		if (!won) any(defenders).filter(HistoricalFigure::isAlive).filter(k -> present.figure(k.id()).isAlive())
			.ifPresent(killer -> any(attackers).ifPresent(v -> kill(v, killer, target.id(), "struck")));
		if (!won) return;
		double fate = random.nextDouble();
		// Nobody loses their last home.
		if (!hasHomesLeft(theirs) || fate < 0.45) {
			happen(PLUNDERED, "attacker_civ_id", attacker, "defender_civ_id", defender, "site_id", target.id(), "lost", lost / 4);
			sack(target, attacker);
			(target.equals(keep) ? Optional.of(prize) : loot(target))
				.ifPresent(a -> happen(STORED, "artifact_id", a.id(), "hist_figure_id", general, "site_id", campaign.originId()));
		} else if (fate < 0.75) {
			seize(attacker, defender, target, ours);
		} else {
			happen(DESTROYED, "attacker_civ_id", attacker, "defender_civ_id", defender, "site_id", target.id(), "refuge_site_id", refuge(theirs, target));
		}
	}

	/** What was in the barns goes home with the army. */
	private void sack(Site town, int attacker) {
		if (!chance(0.5)) return;
		markets.empty(town, Cause.WAR, attacker);
		markets.bringHome(attacker, town);
	}

	/** Notes down how armies fare that players have met, so that chance starts from there. No time passes. */
	public List<HistoricalEvent> report(List<Campaign.Report> reports) {
		events = new ArrayList<>();
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.told().size());
		clock = 0;
		note(reports);
		return List.copyOf(events);
	}

	private void note(List<Campaign.Report> reports) {
		for (Campaign.Report report : reports) {
			Campaign campaign = present.campaign(report.id());
			if (campaign != null && !campaign.report().equals(report)) {
				happen(REPORT, CAMPAIGN, report.id(), "size", report.size(), "field_size", report.fieldSize(), "edge", report.edge());
			}
		}
	}

	/** Two armies have met where no player is, and chance decides. No time passes. */
	public List<HistoricalEvent> meet(Campaign.Report report, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		note(List.of(report));
		Campaign campaign = present.campaign(report.id());
		if (campaign != null && campaign.fieldSize() > 0 && hasPoint(campaign)) meet(campaign);
		return close();
	}

	/** The same as {@link #fought}, before the eyes of a player who was here. */
	public List<HistoricalEvent> foughtAt(int x, int z, Campaign.Report report, boolean won, String withAttackers, String withDefenders, Shield shield, List<Deed> deeds) {
		seenAt = new int[] {x, z};
		try {
			return fought(report, won, withAttackers, withDefenders, shield, deeds);
		} finally {
			seenAt = null;
		}
	}

	/**
	 * Two armies fought before the eyes of a player. No time passes.
	 *
	 * @param report        who is left of both
	 * @param won           true if the attackers can march on
	 * @param withAttackers players who fought beside them, or an empty string, as is withDefenders
	 */
	public List<HistoricalEvent> fought(Campaign.Report report, boolean won, String withAttackers, String withDefenders, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Campaign campaign = present.campaign(report.id());
		if (campaign != null) fought(campaign, won, report.size(), report.fieldSize(), withAttackers, withDefenders);
		return close();
	}

	/** An army has reached a town that no player is in, and chance decides. No time passes. */
	public List<HistoricalEvent> storm(Campaign.Report report, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		note(List.of(report));
		Campaign campaign = present.campaign(report.id());
		if (campaign != null) storm(campaign);
		return close();
	}

	/** An army goes home before it reached the town. No time passes. {@code helper} is a player who scattered it, or an empty string. */
	public List<HistoricalEvent> turnBack(int campaign, String helper, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		if (present.campaign(campaign) != null) turnBack(present.campaign(campaign), helper);
		return close();
	}

	/**
	 * Has an army set out near these settlements, for trying it out. It begins a war if there is none. No time passes, and nothing
	 * happens if there are no two peoples there who hold a town each.
	 *
	 * @param met true if the defenders send an army, too
	 */
	public List<HistoricalEvent> muster(Set<Integer> near, boolean met, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Map<Integer, List<Site>> realms = realms();
		record Pair(Site from, Site to) {}
		List<Pair> pairs = new ArrayList<>();
		for (Site from : present.sites()) {
			if (!near.contains(from.id()) || present.holderOf(from) < 0) continue;
			for (Site to : present.sites()) {
				int ours = present.holderOf(from), theirs = present.holderOf(to);
				if (theirs >= 0 && ours != theirs && !present.isPlayersOwn(to.id()) && Ambitions.distance(from, to) <= MARCH
					&& present.campaigns().stream().noneMatch(c -> c.isBetween(ours, theirs))) pairs.add(new Pair(from, to));
			}
		}
		pairs.stream().min(Comparator.comparing((Pair p) -> !atWar(present.holderOf(p.from), present.holderOf(p.to)))
			.thenComparingInt(p -> Ambitions.distance(p.from, p.to)).thenComparingInt(p -> p.from.id()).thenComparingInt(p -> p.to.id())).ifPresent(p -> {
				int attacker = present.holderOf(p.from), defender = present.holderOf(p.to);
				if (!atWar(attacker, defender)) {
					happen(WAR, "name", names.thing(random).map(n -> "the war of " + n).orElse(""), "aggressor_ent_id", attacker, "defender_ent_id", defender,
						"site_id", p.to.id(), "reason", "", "target", -1);
				}
				muster(realms.get(attacker), realms.get(defender), attacker, defender, p.to, met);
			});
		return close();
	}

	private boolean atWar(int a, int b) { return present.wars().stream().anyMatch(war -> involves(war, a) && involves(war, b)); }

	/** Ends what {@link #open} began. */
	private List<HistoricalEvent> close() {
		successions();
		remember();
		return List.copyOf(events);
	}

	/** At most one a season. Players should fear raids, not tire of them. */
	private Raid raids(Strength danger) {
		Map<Integer, List<Site>> realms = realms();
		for (int town : new TreeSet<>(shield.watched())) {
			Site site = present.site(town);
			int holder = site == null ? -1 : present.holderOf(site);
			if (holder < 0) continue;
			if (present.isPlayersOwn(town)) {
				Raid siege = chance(danger.odds(Growth.danger(present.people(town)))) ? siege(site, holder, realms) : null;
				if (siege != null) return siege;
				continue;
			}
			for (EventCollection war : present.wars()) {
				int enemy = enemyIn(war, holder);
				if (!realms.containsKey(enemy) || reach(realms.get(enemy), site) > MARCH || !chance(danger.odds(0.25))) continue;
				return army(town, holder, enemy, realms);
			}
			for (HistoricalFigure beast : loneBeasts()) {
				boolean near = Ambitions.distance(present.site(present.homeOf(beast.id())), site) <= PROWL;
				if (near && !shield.figures().contains(beast.id()) && chance(danger.odds(0.08))) return new Raid(town, -1, holder, beast.id(), 1);
			}
		}
		return null;
	}

	/** Whoever wants a player's fortress: an enemy at war, goblins, who need no reason, or else a beast. Null if there is nobody. */
	private Raid siege(Site site, int holder, Map<Integer, List<Site>> realms) {
		List<Integer> enemies = present.wars().stream().map(war -> enemyIn(war, holder)).filter(realms::containsKey).toList();
		List<Integer> goblins = realms.keySet().stream().filter(civ -> civ != holder && present.entity(civ).race().equalsIgnoreCase("GOBLIN")).toList();
		Optional<Integer> army = any(enemies.isEmpty() || !goblins.isEmpty() && chance(0.4) ? goblins : enemies);
		List<HistoricalFigure> beasts = loneBeasts().stream().filter(b -> !shield.figures().contains(b.id())
			&& Ambitions.distance(present.site(present.homeOf(b.id())), site) <= MARCH).toList();
		// Beasts are after large places, and too much for a small one.
		if (!beasts.isEmpty() && present.people(site.id()) >= 12 && (army.isEmpty() || chance(0.2))) return new Raid(site.id(), -1, holder, any(beasts).orElseThrow().id(), 1);
		return army.map(civ -> army(site.id(), holder, civ, realms)).orElse(null);
	}

	private Raid army(int town, int holder, int enemy, Map<Integer, List<Site>> realms) {
		int general = any(soldiers(realms.get(enemy))).map(HistoricalFigure::id).orElse(-1);
		return new Raid(town, enemy, holder, general, present.isPlayersOwn(town) ? Growth.besiegers(present.people(town))
			: Math.clamp(6 + present.people(town) / 40, 6, 14));
	}

	/** The other side of a war that this civilization is in, or -1. */
	private static int enemyIn(EventCollection war, int civ) {
		return war.aggressorId() == civ ? war.defenderId() : war.defenderId() == civ ? war.aggressorId() : -1;
	}

	/** True if a people can lose one of these and still have a home. A player's fortress is no home for a whole people. */
	boolean hasHomesLeft(List<Site> realm) {
		return realm.stream().filter(s -> !present.isPlayersOwn(s.id())).count() > 1;
	}

	/** Refugees go to a player's fortress only if there is nothing else, because nobody there has a bed for them. */
	int refuge(List<Site> among, Site from) {
		return among.stream().filter(s -> s.id() != from.id()).min(Comparator.comparing((Site s) -> present.isPlayersOwn(s.id()))
			.thenComparingInt(s -> Ambitions.distance(s, from)).thenComparingInt(Site::id))
			.map(Site::id).orElse(-1);
	}

	/** An artifact kept in this place that may be carried off. */
	private Optional<Artifact> loot(Site site) {
		return any(present.artifacts().stream().filter(a -> a.siteId() == site.id() && a.holderId() < 0 && !shield.artifacts().contains(a.id())).toList());
	}

	/** Grown residents who may die, the ones who fight for a living if there are any. */
	List<HistoricalFigure> soldiers(List<Site> sites) {
		List<HistoricalFigure> grown = sites.stream().flatMap(s -> grown(s.id()).stream()).toList();
		List<HistoricalFigure> trained = grown.stream().filter(f -> f.associatedType() != null && f.associatedType().matches(".*(man|guard|lord|hunter|ranger)")).toList();
		return trained.isEmpty() ? grown : trained;
	}

	List<HistoricalFigure> grown(int site) {
		return present.residents(site).stream().filter(f -> f.birthYear() + Ages.ADULT <= present.year() && !shield.figures().contains(f.id()))
			// Masks have no life of their own.
			.filter(f -> !Curses.isMask(f)).toList();
	}

	/** True for those who take over nothing now. Where a player only happens to be, life goes on in front of their eyes. */
	boolean isHeldBack(HistoricalFigure figure) {
		return shield.figures().contains(figure.id()) && !shield.watched().contains(present.homeOf(figure.id())) || Curses.isMask(figure);
	}

	boolean kill(HistoricalFigure victim, HistoricalFigure slayer, int site, String cause) {
		if (shield.figures().contains(victim.id()) || present.isDoom(victim.id()) || !present.figure(victim.id()).isAlive()) return false;
		happen(DIED, "hfid", victim.id(), "slayer_hfid", slayer == null ? -1 : slayer.id(), "slayer_race", slayer == null ? "" : slayer.race(),
			"cause", cause, "site_id", site);
		return true;
	}

	// --- Beasts and those who hunt them ------------------------------------------------------------------------------

	/** Some beasts rule a people, as demons rule goblins. They have other things to do. */
	private static boolean isLoneBeast(Present present, HistoricalFigure figure) {
		Site home = present.site(present.homeOf(figure.id()));
		return Beasts.isBeast(figure) && home != null && present.people(home.id()) == 0;
	}

	/** Night trolls are not among them. They come for people and not for towns, see {@link Trolls}. */
	List<HistoricalFigure> loneBeasts() {
		return List.copyOf(present.inhabited()).stream().flatMap(s -> present.livingAt(s).stream()).map(present::figure)
			.filter(f -> isLoneBeast(present, f) && !trolls.isTroll(f)).sorted(Comparator.comparingInt(HistoricalFigure::id)).toList();
	}

	private void beasts() {
		List<HistoricalFigure> beasts = loneBeasts();
		List<Site> towns = present.sites().stream().filter(s -> present.holderOf(s) >= 0 && !isSafe(s)).toList();
		// A world full of werebeasts should not lose a town a week.
		double odds = Math.min(0.08, (2 + towns.size() / 20.0) / Math.max(1, beasts.size()));
		for (HistoricalFigure beast : beasts) {
			// Animals hunt around their lair and seldom come to town.
			if (!chance(beast.fields().has(Beasts.WILD) ? odds / 4 : odds)) continue;
			Site lair = present.site(present.homeOf(beast.id()));
			List<Site> near = towns.stream().filter(s -> Ambitions.distance(s, lair) <= PROWL && present.people(s.id()) > 0).toList();
			any(near).ifPresent(town -> prowl(beast, town));
		}
		if (beasts.size() * 2 < beastsAtExport && chance(0.06)) arrive();
	}

	/** What comes out of the underworld falls upon the towns around, until someone seals the way or kills the demon in front. */
	private void demons() {
		for (Breach breach : List.copyOf(present.breaches())) {
			HistoricalFigure lord = present.figure(breach.lordId());
			Site mouth = present.site(breach.siteId());
			if (lord == null || !lord.isAlive() || mouth == null || !chance(0.35)) continue;
			any(present.sites().stream().filter(s -> present.holderOf(s) >= 0 && !isSafe(s) && Ambitions.distance(s, mouth) <= PROWL).toList())
				.ifPresent(town -> prowl(lord, town));
		}
	}

	/**
	 * A player digs down to the underworld. No time passes. The demon below is one that history knows and nobody has found, or
	 * a new one if there is none.
	 *
	 * @param x block position of the shaft, as is z
	 */
	public List<HistoricalEvent> breach(int x, int z, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		HistoricalFigure known = history.world().figures().stream().filter(f -> f.isAlive() && Demons.isDemon(f.race()) && present.homeOf(f.id()) < 0
			&& !present.isLord(f.id()) && !present.isDoom(f.id()) && !holdsOffice(f)).min(Comparator.comparingInt(HistoricalFigure::id)).orElse(null);
		int lord = known != null ? known.id() : present.nextFigure();
		if (known == null) {
			List<String> kinds = history.world().creatures().stream().map(Creature::id).filter(Demons::isDemon).sorted().toList();
			happen(FIGURE, "hfid", lord, "name", names.beast(random).orElse("the deep one"), "race", any(kinds).orElse("DEMON"), "sex", -1, "birth_year", -1,
				"job", "standard", "site_id", -1, "civ_id", -1);
		}
		Coord tile = WorldScale.of(history.world()).tileAt(x, z);
		int near = present.sites().stream().min(Comparator.comparingInt((Site s) -> Math.max(Math.abs(s.coord().x() - tile.x()), Math.abs(s.coord().y() - tile.y())))
			.thenComparingInt(Site::id)).map(Site::id).orElse(-1);
		happen(OPENED, "hfid", lord, "site_id", near, "x", x, "z", z, PLAYER, player);
		remember();
		return List.copyOf(events);
	}

	void prowl(HistoricalFigure beast, Site town) {
		if (preachers.feeds(town, beast.id())) return;
		int holder = present.holderOf(town);
		happen(BEAST_ATTACKED, "attacker_hfid", beast.id(), "defender_civ_id", holder, "site_civ_id", town.ownerId(), "site_id", town.id(),
			"lost", 2 + random.nextInt(6));
		List<HistoricalFigure> defenders = grown(town.id());
		any(defenders).ifPresent(v -> kill(v, beast, town.id(), beast.race().equals("DRAGON") ? "burned in dragon fire" : "struck"));
		// A demon goes back down, where only a player can follow.
		if (chance(0.06) && !present.isLord(beast.id()) && !shield.figures().contains(beast.id())) {
			any(defenders.stream().filter(f -> present.figure(f.id()).isAlive()).toList()).ifPresent(hero -> kill(beast, hero, town.id(), "struck"));
		} else if (ambitions.of(beast).kind() == Ambition.Kind.HOARD && chance(0.5)) {
			loot(town).ifPresent(a -> happen(CLAIMED, "artifact_id", a.id(), "hist_figure_id", beast.id(), "site_id", town.id()));
		} else if (chance(0.15) && Present.capacity(town) <= 80 && hasHomesLeft(realms().get(holder))) {
			happen(BEAST_DESTROYED, "attacker_hfid", beast.id(), "defender_civ_id", holder, "site_id", town.id(), "refuge_site_id", refuge(realms().get(holder), town));
		}
	}

	/** A new beast takes an empty lair, so there is always something to fear. */
	private void arrive() {
		any(emptyLairs()).ifPresent(lair -> any(beastRaces).ifPresent(race -> names.beast(random).ifPresent(name -> {
			int id = present.nextFigure();
			happen(FIGURE, "hfid", id, "name", name, "race", race, "sex", -1, "birth_year", -1, "job", "standard", "site_id", lair.id(), "civ_id", -1);
			happen(MOVED, "hfid", id, "state", "settled", "reason", "lair", "site_id", lair.id());
		})));
	}

	private List<Site> emptyLairs() {
		return present.sites().stream().filter(s -> List.of("lair", "cave", "labyrinth").contains(s.type().toLowerCase(Locale.ROOT))
			&& present.livingAt(s.id()).isEmpty() && s.ownerId() < 0 && !isSafe(s)).toList();
	}

	/** Lairs that nothing lives in, and ruins, because in many worlds every lair is taken. */
	List<Site> emptyPlaces() {
		List<Site> empty = new ArrayList<>(emptyLairs());
		present.sites().stream().filter(s -> isSettlement(s) && present.people(s.id()) == 0 && present.livingAt(s.id()).isEmpty() && !isSafe(s)).forEach(empty::add);
		return empty;
	}

	Optional<String> beastName(Random dice) { return names.beast(dice); }

	/** Once in a while a forgotten beast has had enough of the dark, or a titan comes out of the wild. Never more than a few at a time. */
	private void rise(Random dice) {
		if (stirring == null || dice.nextDouble() >= stirring.odds(RISES)) return;
		List<Site> empty = emptyPlaces();
		long abroad = loneBeasts().stream().filter(f -> Forms.isUnique(f.race())).count();
		if (empty.isEmpty() || abroad >= MOST_ABROAD) return;
		Site lair = empty.get(dice.nextInt(empty.size()));
		// Players may have met some of them below. Those stay where they are.
		List<HistoricalFigure> below = history.world().figures().stream().filter(f -> f.race().toUpperCase(Locale.ROOT).startsWith("FORGOTTEN_BEAST") && f.isAlive()
			&& present.figure(f.id()).isAlive() && present.homeOf(f.id()) < 0 && !present.isDoom(f.id()) && !shield.figures().contains(f.id())).toList();
		int id;
		if (!below.isEmpty() && dice.nextDouble() < 0.7) {
			id = below.get(dice.nextInt(below.size())).id();
		} else {
			String name = names.beast(dice).orElse(null);
			if (name == null) return;
			id = present.nextFigure();
			happen(FIGURE, "hfid", id, "name", name, "race", "TITAN", "sex", -1, "birth_year", -1, "job", "standard", "site_id", lair.id(), "civ_id", -1);
		}
		happen(MOVED, "hfid", id, "state", "settled", "reason", "lair", "site_id", lair.id());
	}

	/** People whose family was killed go after the killer. */
	private void avengers() {
		Set<Integer> killers = new TreeSet<>();
		present.inhabited().forEach(s -> present.livingAt(s).stream().filter(f -> !history.killsBy(f).isEmpty()).forEach(killers::add));
		for (int id : killers) {
			HistoricalFigure killer = present.figure(id);
			if (shield.figures().contains(id) || !killer.isAlive() || !chance(0.025)) continue;
			boolean beast = Beasts.isBeast(killer);
			avenger(id).ifPresent(hero -> {
				int den = present.homeOf(id);
				if (isSafe(present.site(den))) return;
				if (chance(beast ? 0.3 : 0.5)) {
					List<Integer> hoard = killer.heldArtifactIds();
					kill(killer, hero, den, "struck");
					int home = present.homeOf(hero.id());
					for (int artifact : hoard) happen(STORED, "artifact_id", artifact, "hist_figure_id", hero.id(), "site_id", home);
				} else {
					kill(hero, killer, den, "struck");
				}
			});
		}
	}

	private Optional<HistoricalFigure> avenger(int killer) {
		return any(history.killsBy(killer).stream().map(e -> present.figure(History.id(e, "hfid", "victim_hf"))).filter(Objects::nonNull)
			.flatMap(v -> v.figureLinks().stream()).map(l -> present.figure(l.figureId())).filter(Objects::nonNull).distinct()
			.filter(f -> f.isAlive() && !Beasts.isBeast(f) && f.birthYear() + Ages.ADULT <= present.year() && !shield.figures().contains(f.id()))
			.filter(f -> present.people(present.homeOf(f.id())) > 0)
			.filter(f -> ambitions.of(f).kind() == Ambition.Kind.AVENGE && ambitions.of(f).targetId() == killer).toList());
	}

	// --- Towns and the people in them --------------------------------------------------------------------------------

	private void towns() {
		Map<Integer, List<Site>> realms = realms();
		for (Site ruin : history.world().sites()) {
			if (present.people(ruin.id()) > 0 || isSafe(ruin) || !isSettlement(ruin)) continue;
			// Nobody moves in with a beast.
			if (present.livingAt(ruin.id()).stream().map(present::figure).anyMatch(Beasts::isBeast)) continue;
			// Its founders come back sooner than strangers, and sooner still if their ruler wants it.
			for (Map.Entry<Integer, List<Site>> realm : realms.entrySet()) {
				boolean founder = realm.getKey() == ruin.civId();
				if (reach(realm.getValue(), ruin) > (founder ? MARCH : 4) || strength(realm.getValue()) < 60) continue;
				boolean wanted = ambitions.rulerOf(present.entity(realm.getKey())).map(ambitions::of)
					.filter(a -> a.kind() == Ambition.Kind.RECLAIM && a.targetId() == ruin.id()).isPresent();
				if (!chance(wanted ? 0.03 : founder ? 0.008 : 0.001)) continue;
				resettle(realm.getKey(), realm.getValue(), ruin);
				break;
			}
		}
		for (List<Site> realm : realms.values()) {
			for (Site site : realm) {
				int people = present.people(site.id());
				if (hasHomesLeft(realm) && people > 0 && people < Present.capacity(site) / 6 && !isSafe(site) && chance(0.05)) {
					happen(ABANDONED, "civ_id", present.holderOf(site), "site_id", site.id(), "refuge_site_id", refuge(realm, site));
				}
			}
		}
		settlers.season(realms(), land);
	}

	/** Places people build to live in, not tombs, lairs or camps. */
	private boolean isSettlement(Site site) {
		return Present.capacity(site) > 40;
	}

	private void resettle(int civ, List<Site> realm, Site ruin) {
		happen(RECLAIMED, "civ_id", civ, "site_civ_id", civ, "site_id", ruin.id());
		List<HistoricalFigure> settlers = new ArrayList<>(grown(refuge(realm, ruin)));
		Collections.shuffle(settlers, random);
		for (HistoricalFigure settler : settlers.subList(0, Math.min(3, settlers.size() / 2))) {
			happen(MOVED, "hfid", settler.id(), "state", "settled", "reason", "none", "site_id", ruin.id());
		}
	}

	private void makers() {
		if (chance(0.2)) {
			List<HistoricalFigure> people = present.sites().stream().filter(s -> present.holderOf(s) >= 0 && !Outlaws.isCamp(s) && !isSafe(s))
				.flatMap(s -> grown(s.id()).stream()).filter(f -> canBeStruck(f) && !present.mad().containsKey(f.id())).toList();
			List<HistoricalFigure> makers = people.stream().filter(Ambitions::isMaker).toList();
			any(makers.isEmpty() || chance(0.25) ? people : makers).ifPresent(this::strangeMood);
		}
		for (Site town : present.sites()) {
			if (present.holderOf(town) >= 0 && !Outlaws.isCamp(town) && !isSafe(town) && chance(0.006)) murder(town);
		}
	}

	/** Goblins make nothing worth remembering, and rulers have no time for it. */
	private boolean canBeStruck(HistoricalFigure figure) {
		return !figure.race().equalsIgnoreCase("GOBLIN") && !holdsOffice(figure);
	}

	/** A whole mood at once, because no player is there to see it. */
	private void strangeMood(HistoricalFigure maker) {
		StrangeMood mood = inspire(maker.id(), random).orElseThrow();
		if (mood.kind() == StrangeMood.Kind.MACABRE && chance(0.4)) {
			List<HistoricalFigure> near = grown(mood.siteId()).stream().filter(f -> f.id() != maker.id()).toList();
			if (near.isEmpty()) return;
			any(near).ifPresent(victim -> kill(victim, maker, mood.siteId(), "murdered"));
			// The victim is all they need.
			create(new StrangeMood(maker.id(), mood.siteId(), StrangeMood.Kind.FELL, mood.name(), mood.form(), mood.wants()), Artistry.anything(mood, random), "");
		} else if (chance(0.8)) {
			create(mood, Artistry.anything(mood, random), "");
		} else {
			lose(mood, List.of(Madness.values()).get(random.nextInt(Madness.values().length)));
		}
	}

	private void create(StrangeMood mood, List<String> items, String helper) {
		int id = present.nextArtifact(), site = mood.siteId();
		String material = Artistry.materialOf(mood, items);
		happen(ARTIFACT, "artifact_id", id, "name", mood.name().toLowerCase(Locale.ROOT), "item_type", mood.form().type(), "item_subtype", mood.form().subtype(),
			"mat", material, "site_id", site, "form", mood.form().name(), "description", Artistry.describe(mood, items, history, present.site(site), random));
		happen(CREATED, "artifact_id", id, "hist_figure_id", mood.figureId(), "site_id", site, MOOD, mood.kind().name(), "helper", helper);
	}

	private void lose(StrangeMood mood, Madness madness) {
		happen(WENT_MAD, "hfid", mood.figureId(), "madness", madness.name(), "site_id", mood.siteId());
	}

	/** The mad do not live long. Not even a player nearby can keep them alive. */
	private void madness() {
		new TreeMap<>(present.mad()).forEach((id, madness) -> happen(DIED, "hfid", id, "slayer_hfid", -1,
			"cause", madness.name().toLowerCase(Locale.ROOT), "site_id", present.homeOf(id)));
	}

	/**
	 * A strange mood for this person, or empty if they are not alive. Changes nothing. Never fell, because a player is
	 * supposed to be able to help.
	 */
	public Optional<StrangeMood> inspire(int figure, Random dice) {
		HistoricalFigure maker = present.figure(figure);
		if (maker == null || !maker.isAlive() || present.homeOf(figure) < 0) return Optional.empty();
		return Optional.of(Artistry.inspire(maker, present.homeOf(figure), ambitions.of(maker).kind() == Ambition.Kind.AVENGE, names, dice));
	}

	/**
	 * Writes down how a strange mood that players could see ended. No time passes.
	 *
	 * @param items   what was used for each want, in the same order. An empty list if the town found everything itself.
	 * @param helper  the player who is given the artifact, or an empty string
	 * @param madness what became of the maker instead, or null if they made it
	 */
	public List<HistoricalEvent> conclude(StrangeMood mood, List<String> items, String helper, Madness madness, Shield shield, List<Deed> deeds) {
		this.shield = shield;
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.told().size());
		events = new ArrayList<>();
		clock = SEASON_LENGTH / 2;
		deeds.forEach(this::record);
		if (present.figure(mood.figureId()).isAlive()) {
			if (madness == null) create(mood, items.isEmpty() ? Artistry.anything(mood, random) : items, helper);
			else lose(mood, madness);
		}
		remember();
		return List.copyOf(events);
	}

	/**
	 * A vampire comes to live in this town under a false name: one that history knows, or else a new one. No time passes.
	 * Nothing happens if nobody is left who could.
	 */
	public List<HistoricalEvent> disguise(int town, Shield shield, List<Deed> deeds) {
		this.shield = shield;
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.nextFigure());
		events = new ArrayList<>();
		clock = SEASON_LENGTH / 2;
		deeds.forEach(this::record);
		Site site = present.site(town);
		List<HistoricalFigure> here = present.residents(town).stream().filter(Chronicler::livesInPeace).toList();
		if (site != null && !here.isEmpty()) {
			HistoricalFigure vampire = wanderer().or(() -> newVampire(any(here).orElseThrow().race())).orElse(null);
			if (vampire != null) {
				names.person(vampire.race(), random).ifPresent(name -> happen(FIGURE, "hfid", present.nextFigure(), "name", name, "race", vampire.race(),
					"sex", vampire.sex(), "birth_year", present.year() - 25 - random.nextInt(30), "job", any(JOBS).orElseThrow(), "site_id", town,
					"civ_id", site.ownerId() >= 0 ? site.ownerId() : site.civId(), "parent_hfid", -1, "rival_hfid", -1, Curses.MASK_OF, vampire.id()));
			}
		}
		remember();
		return List.copyOf(events);
	}

	/**
	 * A player founds a new place. No time passes.
	 *
	 * @param civ the civilization that its settlers will come from
	 */
	public List<HistoricalEvent> found(String name, int civ, int x, int y, int z, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		happen(FOUNDED, "civ_id", civ, "site_civ_id", civ, "site_id", present.nextSite(), "name", name.toLowerCase(Locale.ROOT), "x", x, "y", y, "z", z, PLAYER, player);
		remember();
		return List.copyOf(events);
	}

	/**
	 * People move to a place that a player holds. Some are tired of the town they live in and bring their family, and
	 * the rest are new to history. No time passes. Fewer come if the world has no names for them.
	 */
	public List<HistoricalEvent> settle(int town, int count, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Site site = present.site(town);
		int holder = site == null ? -1 : present.holderOf(site), left = count;
		if (holder < 0) return List.copyOf(events);
		List<HistoricalFigure> restless = new ArrayList<>(realms().get(holder).stream()
			.filter(s -> !isSafe(s) && s.id() != town && present.residents(s.id()).size() > 2 * FEWEST_NAMED).flatMap(s -> grown(s.id()).stream())
			.filter(f -> !holdsOffice(f) && !present.mad().containsKey(f.id())).toList());
		Collections.shuffle(restless, random);
		// Most are new, or the towns nearby would soon be empty.
		for (HistoricalFigure settler : restless.subList(0, Math.min(restless.size(), 1 + count / 4))) {
			List<HistoricalFigure> family = familyOf(settler);
			if (family.size() > left || present.homeOf(settler.id()) == town) continue;
			for (HistoricalFigure member : family) {
				happen(MOVED, "hfid", member.id(), "state", "settled", "reason", "none", "site_id", town);
				left--;
			}
		}
		String race = present.entity(holder).race();
		for (; left > 0; left--) {
			Optional<String> name = names.person(race, random);
			if (name.isEmpty()) break;
			happen(FIGURE, "hfid", present.nextFigure(), "name", name.get(), "race", race, "sex", random.nextInt(2), "birth_year",
				present.year() - Ages.ADULT - 2 - random.nextInt(25), "job", any(SETTLERS).orElseThrow(), "site_id", town, "civ_id", holder, "parent_hfid", -1, "rival_hfid", -1);
		}
		remember();
		return List.copyOf(events);
	}

	/** Someone and those who go where they go. Empty if one of them cannot leave. */
	List<HistoricalFigure> familyOf(HistoricalFigure settler) {
		List<HistoricalFigure> family = new ArrayList<>(List.of(settler));
		for (HistoricalFigure.FigureLink link : settler.figureLinks()) {
			HistoricalFigure other = present.figure(link.figureId());
			boolean follows = other != null && other.isAlive() && present.homeOf(other.id()) == present.homeOf(settler.id())
				&& (link.type().equals("spouse") || link.type().equals("child") && other.birthYear() + Ages.ADULT > present.year());
			if (!follows || family.contains(other)) continue;
			if (shield.figures().contains(other.id()) || holdsOffice(other)) return List.of();
			family.add(other);
		}
		return family;
	}

	/** Someone has had enough of a player's fortress, and goes to the nearest town of their people. They stay if there is none. No time passes. */
	public List<HistoricalEvent> leave(int figure, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Site home = present.site(present.homeOf(figure));
		int town = home == null || present.holderOf(home) < 0 ? -1 : refuge(realms().get(present.holderOf(home)), home);
		if (town >= 0) happen(MOVED, "hfid", figure, "state", "settled", "reason", "none", "site_id", town);
		remember();
		return List.copyOf(events);
	}

	/** Writes down what players did, for someone who wants to hear of it before the season ends. No time passes. */
	public List<HistoricalEvent> note(Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		remember();
		return List.copyOf(events);
	}

	/**
	 * An adventurer is played no longer, and becomes a person in history like any other. No time passes.
	 * The {@link Events#FIGURE} among the events holds the id that they got.
	 */
	public List<HistoricalEvent> farewell(Farewell of, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		int id = present.nextFigure(), first = present.told().stream().filter(e -> Legend.namesIn(List.of(e)).contains(of.name())).mapToInt(HistoricalEvent::year).min().orElse(present.year());
		Site home = present.site(of.home());
		int civ = home == null ? -1 : home.ownerId() >= 0 ? home.ownerId() : home.civId();
		happen(FIGURE, "hfid", id, "name", of.name(), "race", of.race(), "sex", -1, "birth_year", first - Ages.ADULT - 4 - random.nextInt(8), "job", Farewell.JOB,
			"site_id", of.home(), "civ_id", civ, "parent_hfid", -1, "rival_hfid", -1, Legend.HERO, of.name(), FRIENDS, ids(of.friends()), FOES, ids(of.foes()));
		if (of.died()) {
			happen(DIED, "hfid", id, "slayer_hfid", present.figure(of.slayer()) == null ? -1 : of.slayer(), "cause", of.cause(), "site_id", of.site(), Legend.HERO, of.name());
		} else {
			happen(RETIRED, "hfid", id, "site_id", of.home(), Legend.HERO, of.name());
		}
		lords.farewell(of.name(), id, of.died());
		successions();
		remember();
		return List.copyOf(events);
	}

	private String ids(Collection<Integer> figures) {
		return figures.stream().filter(f -> present.figure(f) != null).map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
	}

	/** Towns honor those they owe much to, whether they are still around or not. */
	private void statues() {
		Set<String> heroes = Legend.namesIn(present.told());
		if (heroes.isEmpty()) return;
		Map<Integer, Integer> standing = new HashMap<>();
		Set<String> honored = new HashSet<>();
		for (HistoricalEvent event : present.told()) {
			if (!event.isType(STATUE)) continue;
			standing.merge(event.fields().getInt("site_id"), 1, Integer::sum);
			honored.add(event.fields().get(Legend.HERO) + "@" + event.fields().getInt("site_id"));
		}
		for (String hero : heroes) {
			Legend legend = Legend.of(history, present.told(), hero);
			legend.credit().entrySet().stream().filter(owed -> owed.getValue() >= Legend.STATUE)
				.filter(owed -> present.holderOf(present.site(owed.getKey())) >= 0 && !present.isPlayersOwn(owed.getKey()))
				.filter(owed -> standing.getOrDefault(owed.getKey(), 0) < MOST_STATUES && !honored.contains(hero + "@" + owed.getKey()))
				.max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(owed -> -owed.getKey())).ifPresent(owed -> {
					Feat feat = legend.greatestFor(owed.getKey()).orElseThrow();
					happen(STATUE, "site_id", owed.getKey(), Legend.HERO, hero, "feat", feat.event().id());
					standing.merge(owed.getKey(), 1, Integer::sum);
				});
		}
	}

	/** Writes down what became of a caravan, as {@link Events#CARAVAN_LOST} describes it. No time passes. */
	public List<HistoricalEvent> loseCaravan(int origin, int goal, String cause, int attacker, int camp, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Object[] fields = {"site_id", goal, ORIGIN, origin, CAUSE, cause, "attacker_civ_id", attacker, CAMP, camp};
		happen(CARAVAN_LOST, player.isEmpty() ? fields : and(fields, PLAYER, player));
		if (present.site(goal) != null) markets.miss(present.site(goal), camp);
		remember();
		return List.copyOf(events);
	}

	/** A player brought a caravan safely to where it was going. No time passes. */
	public List<HistoricalEvent> guardCaravan(int origin, int goal, boolean fought, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		happen(CARAVAN_GUARDED, "site_id", goal, ORIGIN, origin, "fought", fought, PLAYER, player);
		unload(goal, player);
		remember();
		return List.copyOf(events);
	}

	/**
	 * A player took a thing from an enemy that history had lost, or never heard of. No time passes.
	 *
	 * @param artifact an artifact of the world, or -1 for one that nobody knew of
	 * @param foe      who had it, such as "a goblin"
	 */
	public List<HistoricalEvent> win(int artifact, String foe, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		int id = artifact;
		if (id < 0) {
			id = present.nextArtifact();
			Form form = Form.values()[random.nextInt(Form.values().length)];
			String material = Artistry.anyMaterial(form, random);
			happen(ARTIFACT, "artifact_id", id, "name", names.thing(random).orElse("the nameless").toLowerCase(Locale.ROOT), "item_type", form.type(),
				"item_subtype", form.subtype(), "mat", material, "site_id", -1, "form", form.name(), "description", Artistry.describe(form, material, random));
		}
		happen(WON, "artifact_id", id, "foe", foe, "site_id", -1, PLAYER, player);
		remember();
		return List.copyOf(events);
	}

	/** A caravan that nobody watched over got to where it was going. No time passes. */
	public List<HistoricalEvent> arrive(int goal, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		unload(goal, "");
		remember();
		return List.copyOf(events);
	}

	private void unload(int goal, String player) {
		Shortage shortage = present.shortages().get(goal);
		if (shortage != null) markets.supply(shortage, (shortage.need() + CARAVANS - 1) / CARAVANS, "caravan", player);
	}

	/** A player brings a town what it lacks, counted as in {@link Shortage}. No time passes. */
	public List<HistoricalEvent> bring(int town, int amount, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Shortage shortage = present.shortages().get(town);
		if (shortage != null) markets.supply(shortage, amount, "goods", player);
		remember();
		return List.copyOf(events);
	}

	/** A player brings the timber that opens a mine again. No time passes. */
	public List<HistoricalEvent> prop(int town, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		Shortage shortage = present.shortages().get(town);
		if (shortage != null && shortage.isOwnMine()) markets.relieve(shortage, "mine", player);
		remember();
		return List.copyOf(events);
	}

	/** Whoever led the bandits on a road is gone, and traders pass again. No time passes. {@code player} is who did it, or an empty string. */
	public List<HistoricalEvent> clearRoad(int chief, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		present.shortages().values().stream().filter(s -> s.hasCamp() && s.chief() == chief).toList().forEach(s -> markets.relieve(s, "road", player));
		remember();
		return List.copyOf(events);
	}

	/** Has a town run short of something, for trying it out. No time passes, and nothing happens if it already lacks something. */
	public List<HistoricalEvent> runShort(int town, Ware ware, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		if (present.site(town) != null) markets.test(present.site(town), ware);
		remember();
		return List.copyOf(events);
	}

	/** Has a villain strike in this town or near it, for a player to look into. No time passes, and nothing happens if nobody could be behind it. */
	public List<HistoricalEvent> strike(int town, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		schemers.strikeNear(town);
		remember();
		return List.copyOf(events);
	}

	/**
	 * A player has found out someone who works for a villain, and they never will again. No time passes.
	 *
	 * @param punished true if the player handed them to the guards
	 */
	public List<HistoricalEvent> turnAgent(int villain, int agent, boolean punished, String player, Shield shield, List<Deed> deeds) {
		open(shield, deeds);
		schemers.lose(villain, agent, punished, player);
		remember();
		return List.copyOf(events);
	}

	/**
	 * A player has brought down a villain. Their captives go home. No time passes.
	 *
	 * @param alive true if the villain gave up and is handed over. If not, their death is among the deeds.
	 */
	public List<HistoricalEvent> exposeVillain(int villain, int site, boolean alive, String player, Shield shield, List<Deed> deeds) {
		open(shield, List.of());
		schemers.expose(villain, player, site, alive, deeds);
		remember();
		return List.copyOf(events);
	}

	static Object[] and(Object[] fields, Object... more) {
		Object[] all = Arrays.copyOf(fields, fields.length + more.length);
		System.arraycopy(more, 0, all, fields.length, more.length);
		return all;
	}

	/** Begins to write down something that takes no time. */
	private void open(Shield shield, List<Deed> deeds) {
		this.shield = shield;
		random = new Random(seed * 31 + present.seasons() * 1_009L + present.told().size() * 31L + present.nextFigure());
		events = new ArrayList<>();
		clock = SEASON_LENGTH / 2;
		deeds.forEach(this::record);
	}

	/** Names to choose from for a new place. */
	public static List<String> placeNames(int count, Random dice) {
		Set<String> found = new LinkedHashSet<>();
		for (int i = 0; i < count * 8 && found.size() < count; i++) found.add(NameMaker.place(dice));
		return List.copyOf(found);
	}

	/** Goblins do not mind a killer among them. */
	private static boolean livesInPeace(HistoricalFigure figure) { return !figure.race().equalsIgnoreCase("GOBLIN"); }

	/** A vampire in hiding who lives nowhere at the moment. */
	private Optional<HistoricalFigure> wanderer() {
		Set<Integer> settled = new HashSet<>();
		List<HistoricalFigure> hiding = new ArrayList<>();
		for (HistoricalFigure figure : history.world().figures()) {
			HistoricalFigure now = present.figure(figure.id());
			if (!now.isAlive()) continue;
			if (Curses.isMask(now)) settled.add(Curses.vampireBehind(now));
			else if (Curses.isVampire(now) && Curses.isHiding(now) && livesInPeace(now)) hiding.add(now);
		}
		return any(hiding.stream().filter(v -> !settled.contains(v.id())).toList());
	}

	/** Cursed by a god long ago, and older than anyone should be. */
	private Optional<HistoricalFigure> newVampire(String race) {
		return names.person(race, random).map(name -> {
			int id = present.nextFigure(), cursed = Math.max(1, present.year() - 60 - random.nextInt(120));
			happen(FIGURE, "hfid", id, "name", name, "race", race, "sex", random.nextInt(2), "birth_year", cursed - 20 - random.nextInt(30), "job", "standard",
				"site_id", -1, "civ_id", -1, "parent_hfid", -1, "rival_hfid", -1, Curses.INTERACTION, "DEITY_CURSE_VAMPIRE", Curses.HIDDEN, true);
			any(history.world().figures().stream().filter(f -> f.deity() && !f.name().isBlank()).toList()).ifPresent(god ->
				events.add(present.happen(cursed, random.nextInt(SEASON_LENGTH * 4), CURSED, "doer_hfid", god.id(), "target_hfid", id, "interaction", "DEITY_CURSE_VAMPIRE")));
			return present.figure(id);
		});
	}

	private void murder(Site town) {
		List<HistoricalFigure> people = grown(town.id());
		if (people.size() < FEWEST_NAMED) return;
		any(people.stream().filter(f -> f.relationships().stream().anyMatch(r -> r.type().contains("grudge") && people.contains(present.figure(r.figureId())))).toList())
			.ifPresent(killer -> killer.relationships().stream().filter(r -> r.type().contains("grudge")).map(r -> present.figure(r.figureId()))
				.filter(people::contains).findFirst().ifPresent(v -> kill(v, killer, town.id(), "murdered")));
	}

	private void oldAge() {
		for (int site : List.copyOf(present.inhabited())) {
			for (int id : List.copyOf(present.livingAt(site))) {
				if (id % 4 == present.season() && Ages.lastYear(present.figure(id), exportYear) <= present.year()) {
					kill(present.figure(id), null, site, "old age");
				}
			}
		}
	}

	/** People with a name that a town had at the export, and tries to keep. */
	int wanted(Site town) {
		return Math.clamp(namedAtExport.getOrDefault(town.id(), 0), present.holderOf(town) >= 0 ? FEWEST_NAMED : 0, MOST_NAMED);
	}

	Optional<String> nameFor(String race) { return names.person(race, random); }

	/** Someone nobody had written about yet, so towns never run out of names. As long as there are enough grown people, it is a child. */
	private void newcomers() {
		for (Site town : List.copyOf(present.sites())) {
			if (present.people(town.id()) == 0 || present.isPlayersOwn(town.id())) continue;
			int wanted = wanted(town);
			List<HistoricalFigure> here = present.residents(town.id());
			if (here.size() >= wanted || !chance(0.4)) continue;
			boolean child = here.stream().filter(f -> Ages.isGrown(f, present.year())).count() >= Math.max(FEWEST_NAMED, wanted * 2 / 3);
			int birth = present.year() - (child ? 3 + random.nextInt(13) : Ages.ADULT + random.nextInt(6));
			int holder = present.holderOf(town);
			Optional<HistoricalFigure> parent = any(here.stream().filter(f -> f.birthYear() + Ages.ADULT <= birth && !Curses.isMask(f)).toList());
			String race = parent.or(() -> any(here)).map(HistoricalFigure::race)
				.orElseGet(() -> present.entity(holder >= 0 ? holder : town.ownerId()) == null ? "" : present.entity(holder >= 0 ? holder : town.ownerId()).race());
			String job = child ? Families.CHILD : parent.map(HistoricalFigure::associatedType).filter(j -> Families.isTrade(j) && chance(0.5)).orElseGet(() -> any(JOBS).orElseThrow());
			names.person(race, random).ifPresent(name -> happen(FIGURE, "hfid", present.nextFigure(), "name", name, "race", race,
				"sex", random.nextInt(2), "birth_year", birth, "job", job, "site_id", town.id(),
				"civ_id", holder >= 0 ? holder : town.ownerId(), "parent_hfid", parent.map(HistoricalFigure::id).orElse(-1),
				"rival_hfid", !child && chance(0.12) ? any(here).map(HistoricalFigure::id).orElse(-1) : -1));
		}
	}

	/** One couple at a time, in towns with people who are free to marry. */
	private void weddings() {
		for (Site town : List.copyOf(present.sites())) {
			if (present.holderOf(town) < 0 || Outlaws.isCamp(town) || !chance(WEDDINGS)) continue;
			List<HistoricalFigure> single = grown(town.id()).stream().filter(f -> present.year() - f.birthYear() < MARRY_BEFORE)
				.filter(f -> f.figureLinks().stream().noneMatch(l -> (l.type().equals("spouse") || l.type().equals("lover")) && isAlive(l.figureId()))).toList();
			any(single).ifPresent(one -> any(single.stream().filter(o -> mayMarry(one, o)).toList())
				.ifPresent(other -> happen(LINKED, "hfid", one.id(), "hfid_target", other.id(), "link_type", "spouse", "site_id", town.id())));
		}
	}

	private boolean isAlive(int figure) {
		return present.figure(figure) != null && present.figure(figure).isAlive();
	}

	private static boolean mayMarry(HistoricalFigure one, HistoricalFigure other) {
		// One pair in ten that may marry is of the same sex.
		if (one.id() == other.id() || (one.sex() == other.sex()) != ((one.id() + other.id()) % 10 == 0)) return false;
		if (!one.race().equals(other.race()) || Math.abs(one.birthYear() - other.birthYear()) > 25) return false;
		Set<Integer> family = new HashSet<>();
		one.figureLinks().stream().filter(l -> !l.type().equals("deity")).forEach(l -> family.add(l.figureId()));
		return !family.contains(other.id()) && other.figureLinks().stream().noneMatch(l -> l.figureId() == one.id() || family.contains(l.figureId()) && !l.type().equals("deity"))
			&& one.relationships().stream().noneMatch(r -> r.figureId() == other.id() && r.type().contains("grudge"))
			&& other.relationships().stream().noneMatch(r -> r.figureId() == one.id() && r.type().contains("grudge"));
	}

	private void successions() {
		lords.inherit();
		Set<Integer> busy = new HashSet<>();
		present.entities().forEach(e -> e.assignments().forEach(a -> busy.add(a.figureId())));
		for (Present.Vacancy vacancy : List.copyOf(present.vacancies())) {
			Entity entity = present.entity(vacancy.entityId());
			List<HistoricalFigure> subjects = subjects(entity);
			Present.Claim claim = present.claimOn(vacancy.entityId(), vacancy.assignmentId()).filter(c -> isAlive(c.child())).orElse(null);
			HistoricalFigure before = present.figure(claim == null ? vacancy.before() : claim.before());
			List<HistoricalFigure> able = subjects.stream().filter(f -> Ages.isGrown(f, present.year()) && !busy.contains(f.id()) && !isHeldBack(f)).toList();
			successor(able, before).ifPresent(heir -> {
				busy.add(heir.id());
				Families.Kinship kinship = families.kinship(heir, before);
				// Only thrones wait for a child. For lesser offices somebody else will do.
				Optional<HistoricalFigure> child = kinship == Families.Kinship.CHILD || entity.assignments().getFirst().id() != vacancy.assignmentId() ? Optional.empty()
					: subjects.stream().filter(f -> !Ages.isGrown(f, present.year()) && families.kinship(f, before) == Families.Kinship.CHILD)
						.min(Comparator.comparingInt(HistoricalFigure::birthYear).thenComparingInt(HistoricalFigure::id));
				appoint(entity, vacancy.assignmentId(), heir, kinship == Families.Kinship.NONE && child.isEmpty() ? -1 : before.id(), child.map(HistoricalFigure::id).orElse(-1));
			});
		}
	}

	/**
	 * @param before whose heir they are, or -1 if they are not related
	 * @param child  whom they stand in for, or -1
	 */
	void appoint(Entity entity, int assignment, HistoricalFigure heir, int before, int child) {
		Entity.Assignment office = entity.assignments().stream().filter(a -> a.id() == assignment).findFirst().orElseThrow();
		happen(APPOINTED, "civ_id", entity.id(), "hfid", heir.id(), "link", "position", "position_id", office.positionId(), "assignment_id", office.id(),
			"site_id", present.homeOf(heir.id()), HEIR_OF, before, REGENT_FOR, child);
	}

	/** Everyone who lives where this group has a say, old and young. */
	List<HistoricalFigure> subjects(Entity entity) {
		List<HistoricalFigure> subjects = new ArrayList<>();
		int civ = present.civilizationOf(entity.id());
		boolean realm = entity.type().equals("civilization");
		for (Site site : present.sites()) {
			boolean theirs = site.ownerId() == entity.id() || realm && present.holderOf(site) == civ
				|| !entity.type().equals("sitegovernment") && !realm && present.holderOf(site) == civ && civ >= 0;
			if (theirs && present.people(site.id()) > 0) subjects.addAll(present.residents(site.id()));
		}
		return subjects;
	}

	/** The eldest child of the last holder, else other kin, else whoever has done most among those who can hold the office. */
	private Optional<HistoricalFigure> successor(List<HistoricalFigure> able, HistoricalFigure before) {
		return able.stream().min(Comparator.comparing((HistoricalFigure f) -> families.kinship(f, before))
			.thenComparing(f -> !f.race().equals(before.race())).thenComparingInt(f -> families.kinship(f, before) == Families.Kinship.NONE ? 0 : f.birthYear())
			.thenComparingInt(f -> -history.killsBy(f.id()).size()).thenComparingInt(HistoricalFigure::id));
	}
}
