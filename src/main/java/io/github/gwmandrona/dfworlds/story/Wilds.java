package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Wilderness;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import io.github.gwmandrona.dfworlds.wilds.Look;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * The land between the towns, as history has it: shows it in the game, tells players what became of land they know and what
 * they can do about it, and lets them drive evil out.
 */
final class Wilds {
	/** How many of the dead have to fall on evil land until it is free. */
	static final int CLEANSED = 30;
	/** Evil creeps back this many world tiles from its source. */
	static final String HUNTING_GROUND = "Hunting ground of ";
	private static final int CREEP = 4;
	/** Nobody is told twice about the same beast or evil within this many ticks. */
	private static final int QUIET = 12_000;

	/** The dead that fell on each tile, by {@link #key}. */
	private static final AttachmentType<Map<String, Integer>> FALLEN = AttachmentRegistry.createPersistent(id("fallen_on_evil_land"), Codec.unboundedMap(Codec.STRING, Codec.INT));
	/** What each tile was like when a player was last there, by {@link #key}. */
	private static final AttachmentType<Map<String, State>> SEEN = AttachmentRegistry.create(id("land_seen"),
		builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.STRING.xmap(State::read, State::write))).copyOnDeath());

	/** @param beast the one that hunts there, or -1 */
	record State(boolean evil, int beast) {
		static State read(String saved) { return new State(saved.startsWith("e"), Integer.parseInt(saved.substring(1))); }

		String write() { return (evil ? "e" : "n") + beast; }
	}


	private static final int HUNTED = 0x8c2f1e, BLIGHTED = 0x4b3a5e;

	private final LivingWorld living;
	private final ServerLevel level;
	private final Prowler prowler;
	private Wilderness written = Wilderness.UNCHANGED;
	/** What is written, without the land of beasts that a player killed since. */
	private Wilderness now = Wilderness.UNCHANGED;
	private Map<Coord, HistoricalEvent> causes = Map.of();
	private final Map<ServerPlayer, Map<Integer, Long>> told = new WeakHashMap<>();

	Wilds(LivingWorld living, ServerLevel level) {
		this.living = living;
		this.level = level;
		prowler = new Prowler(living, level, this);
		Landscape.show(level, Look.AS_EXPORTED);
	}

	/** Loads the class, which registers what it saves. */
	static void init() {}

	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	static String key(Coord tile) { return tile.x() + ":" + tile.y(); }

	Prowler prowler() { return prowler; }
	Wilderness now() { return now; }

	/** History went on. */
	void changed(Wilderness turned) {
		written = turned;
		causes = Wilderness.causes(living.since());
		refresh();
	}

	private void refresh() {
		StoryData data = StoryData.of(level);
		now = written.without(written.claims().values().stream().map(Wilderness.Claim::beast).filter(data::isGone).collect(Collectors.toSet()));
		Map<Coord, Look.Marks> hunted = new HashMap<>();
		now.claims().forEach((tile, claim) -> {
			HistoricalFigure beast = living.story().world().figure(claim.beast());
			if (beast != null) hunted.put(tile, Look.Marks.of(living.story().world(), beast));
		});
		Landscape.show(level, new Look(now.evil(), hunted));
	}

	/** Tiles around the beds of players, and around the places they founded. They stay as they are. */
	Set<Coord> beds() {
		Set<Coord> beds = new HashSet<>();
		level.players().forEach(player -> {
			ServerPlayer.RespawnConfig bed = player.getRespawnConfig();
			if (bed != null && bed.respawnData().dimension() == level.dimension()) beds.add(Landscape.tileAt(level, bed.respawnData().pos().getX(), bed.respawnData().pos().getZ()));
		});
		for (Deed deed : StoryData.of(level).deeds()) {
			if (deed.kind() != Deed.Kind.FOUNDED && deed.kind() != Deed.Kind.RECLAIMED) continue;
			living.story().place(deed.subjectId()).ifPresent(place -> beds.add(Landscape.tileAt(level, place.centerX(), place.centerZ())));
		}
		return beds;
	}

	void tick(int ticks) {
		prowler.tick(ticks);
		if (!now.isUnchanged() || !causes.isEmpty()) List.copyOf(level.players()).forEach(this::look);
	}

	/** Someone killed something. Call it once the deed is written down. */
	void died(LivingEntity entity, ServerPlayer slayer) {
		int figure = Inhabitants.figureId(entity);
		if (figure >= 0 && written.claims().values().stream().anyMatch(claim -> claim.beast() == figure)) {
			prowler.died(figure);
			refresh();
			if (slayer != null) say(slayer, "The land where " + nameOf(figure) + " hunted is free again. It will recover from now on.");
		} else if (slayer != null && MobRoles.of(entity) == Role.UNDEAD) {
			purge(slayer, Landscape.tileAt(level, entity.getBlockX(), entity.getBlockZ()));
		}
	}

	// --- Driving out evil -------------------------------------------------------------------------------------------

	private boolean isEvil(Coord tile) {
		WorldTile land = living.story().world().tile(tile.x(), tile.y());
		return land != null && land.isEvil();
	}

	private void purge(ServerPlayer slayer, Coord tile) {
		if (!living.canGoOn() || !level.getGameRules().get(HistoryRules.WILD_LANDS) || !isEvil(tile)) return;
		Map<String, Integer> all = new HashMap<>(level.getAttachedOrElse(FALLEN, Map.of()));
		int fallen = all.merge(key(tile), 1, Integer::sum);
		if (fallen >= CLEANSED) all.remove(key(tile));
		level.setAttached(FALLEN, Map.copyOf(all));
		if (fallen < CLEANSED) {
			slayer.sendOverlayMessage(Component.literal("The hold of evil on this land weakens: " + fallen + " of " + CLEANSED + "."));
			return;
		}
		living.cleanse(tile, Legends.nameOf(slayer));
		say(slayer, "You have driven the evil out of this land. It begins to heal." + sourceOf(tile).map(cause -> " It may creep back, though. " + remedy(cause, slayer)).orElse(""));
	}

	/** What still feeds evil near this tile, if history knows. */
	private Optional<HistoricalEvent> sourceOf(Coord tile) {
		return causes.entrySet().stream().filter(e -> e.getValue().isType(Events.LAND_BLIGHTED) && isEvil(e.getKey()))
			.filter(e -> Math.max(Math.abs(e.getKey().x() - tile.x()), Math.abs(e.getKey().y() - tile.y())) <= CREEP)
			.map(Map.Entry::getValue).filter(e -> isFed(Wilderness.culpritOf(e))).findFirst();
	}

	/** Whoever keeps this tile evil, if it is not evil by itself. */
	Optional<HistoricalFigure> feederOf(Coord tile) { return sourceOf(tile).map(e -> living.story().world().figure(Wilderness.culpritOf(e))); }

	private boolean isFed(int culprit) {
		HistoricalFigure figure = living.story().world().figure(culprit);
		return figure != null && figure.isAlive() && !StoryData.of(level).isGone(culprit);
	}

	// --- News of the land --------------------------------------------------------------------------------------------

	private State stateOf(Coord tile) {
		return new State(isEvil(tile), now.claimOf(tile).map(Wilderness.Claim::beast).orElse(-1));
	}

	/** Tells a player who has just come to a tile what is new there. */
	private void look(ServerPlayer player) {
		if (player.isSpectator() || !level.canSeeSky(player.blockPosition().above())) return;
		Coord tile = Landscape.tileAt(level, player.getBlockX(), player.getBlockZ());
		Map<String, State> seen = player.getAttachedOrElse(SEEN, Map.of());
		State state = stateOf(tile), before = seen.get(key(tile));
		if (state.equals(before)) return;
		Map<String, State> all = new HashMap<>(seen);
		all.put(key(tile), state);
		player.setAttached(SEEN, Map.copyOf(all));
		HistoricalEvent cause = causes.get(tile);
		if (before == null) {
			// They cannot know that it was different, only what it is.
			if (state.beast() >= 0 && isNews(player, state.beast())) say(player, "This is the hunting ground of " + titleOf(state.beast()) + ". " + remedyFor(state.beast(), player));
			else if (cause != null && state.evil() && cause.isType(Events.LAND_BLIGHTED) && isNews(player, Wilderness.culpritOf(cause))) tell(player, "This land has turned evil.", cause);
			return;
		}
		if (state.beast() != before.beast()) {
			if (state.beast() >= 0) {
				if (isNews(player, state.beast())) say(player, "This land has changed since you were here. " + titleOf(state.beast()) + " hunts here now. " + remedyFor(state.beast(), player));
			} else if (isNews(player, before.beast())) {
				HistoricalFigure beast = living.story().world().figure(before.beast());
				boolean dead = beast == null || !beast.isAlive() || StoryData.of(level).isGone(before.beast());
				say(player, "The land is quiet again. " + nameOf(before.beast()) + (dead ? " is dead, and" : "") + " hunts here no more.");
			}
		}
		if (state.evil() != before.evil() && cause != null && isNews(player, Wilderness.culpritOf(cause) * 2 + (state.evil() ? 1_000_000 : 1_000_001))) {
			tell(player, state.evil() ? "This land has turned evil since you were here." : "This land was evil when you were last here, and now it heals.", cause);
		}
	}

	/** What is wrong with the land where the player stands, or an empty string. */
	String troubleAt(ServerPlayer player) {
		State state = stateOf(Landscape.tileAt(level, player.getBlockX(), player.getBlockZ()));
		return state.beast() >= 0 ? HUNTING_GROUND + nameOf(state.beast()) : state.evil() ? Optional.of(CursedLands.brief(player)).filter(curse -> !curse.isEmpty()).orElse("Evil land") : "";
	}

	private void tell(ServerPlayer player, String first, HistoricalEvent cause) {
		String why = new Teller(living.story().history()).tell(cause).map(line -> " " + line).orElse("");
		say(player, first + why + (cause.isType(Events.LAND_BLIGHTED) ? " " + remedy(cause, player) : ""));
		// The journal keeps it, under the place it came from.
		StoryData data = StoryData.of(level);
		data.journal(player.getUUID()).knownEvents().add(cause.id());
		data.setDirty();
	}

	private boolean isNews(ServerPlayer player, int about) {
		Long last = told.computeIfAbsent(player, p -> new HashMap<>()).put(about, level.getGameTime());
		return last == null || level.getGameTime() - last > QUIET;
	}

	private String remedy(HistoricalEvent cause, ServerPlayer player) {
		int culprit = Wilderness.culpritOf(cause);
		String where = directionTo(History.id(cause, History.SITE), player);
		if (!isFed(culprit)) return "Whoever caused it is gone, so it will heal in time.";
		HistoricalFigure figure = living.story().world().figure(culprit);
		return (Demons.isDemon(figure.race()) ? "It will not end until the way to the underworld is sealed" : "It will not end until " + nameOf(culprit) + " is dead") + where
			+ ". Slay " + CLEANSED + " of the dead on a stretch of evil land, and that much is free for now.";
	}

	private String remedyFor(int beast, ServerPlayer player) {
		int lair = now.claims().values().stream().filter(c -> c.beast() == beast).mapToInt(Wilderness.Claim::lair).findFirst().orElse(-1);
		causes.values().stream().filter(e -> e.isType(Events.LAND_CLAIMED) && History.id(e, "hfid") == beast).findFirst().ifPresent(e -> {
			StoryData.of(level).journal(player.getUUID()).knownEvents().add(e.id());
			StoryData.of(level).setDirty();
		});
		return "Animals are scarce here until it is dead. Its lair is" + directionTo(lair, player).replaceFirst(",", "") + ".";
	}

	private String directionTo(int site, ServerPlayer player) {
		return living.story().place(site).map(p -> ", " + Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse(", somewhere out there");
	}

	String nameOf(int figure) { return Names.title(living.story().history().figureName(figure)); }

	private String titleOf(int figure) {
		HistoricalFigure beast = living.story().world().figure(figure);
		String race = beast == null ? "" : Names.race(beast);
		return nameOf(figure) + (race.isEmpty() ? "" : " the " + race);
	}

	static void say(ServerPlayer player, String line) {
		player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GOLD));
	}

	/** Forgets what this player has seen of the land. */
	static void forget(ServerPlayer player) { player.removeAttached(SEEN); }

	// --- The map -----------------------------------------------------------------------------------------------------

	/** The borders a player knows, with the hunting grounds and the spreading evil that they have seen. */
	Borders on(Borders borders, ServerPlayer player) {
		Map<String, Set<Coord>> hunted = new HashMap<>();
		Set<Coord> evil = new HashSet<>();
		player.getAttachedOrElse(SEEN, Map.of()).forEach((key, state) -> {
			String[] at = key.split(":");
			Coord tile = new Coord(Integer.parseInt(at[0]), Integer.parseInt(at[1]));
			if (state.beast() >= 0 && !StoryData.of(level).isGone(state.beast())) hunted.computeIfAbsent("Hunting ground of " + nameOf(state.beast()), k -> new HashSet<>()).add(tile);
			else if (state.evil() && now.evil().containsKey(tile)) evil.add(tile);
		});
		List<Borders.Land> lands = new ArrayList<>();
		hunted.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> lands.add(new Borders.Land(e.getKey(), HUNTED, e.getValue())));
		if (!evil.isEmpty()) lands.add(new Borders.Land("Withered land", BLIGHTED, evil));
		WorldScale scale = WorldScale.of(living.story().world());
		return borders.with(lands, scale.widthTiles(), scale.heightTiles());
	}

	// --- For the command and for tests ---------------------------------------------------------------------------------

	/** Changes the tile a player stands on. Tells if anything changed. */
	boolean shiftHere(ServerPlayer player, String how) {
		Coord tile = Landscape.tileAt(level, player.getBlockX(), player.getBlockZ());
		State before = stateOf(tile);
		if (how.equals("heal")) living.cleanse(tile, Legends.nameOf(player));
		else living.shift(tile, how.equals("evil"));
		living.catchUp();
		return !before.equals(stateOf(tile));
	}
}
