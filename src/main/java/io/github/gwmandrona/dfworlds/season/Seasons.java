package io.github.gwmandrona.dfworlds.season;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;

/** What the seasons of history do to the land that players see. The calendar itself belongs to the story. */
public final class Seasons {
	/** Biomes at least this warm never see snow. Plains are at 0.8, and jungles at 0.95. */
	private static final float WARM = 0.9F;
	/** Ticks of snow at the start of a winter. */
	private static final int FIRST_SNOW = 6000;

	private static final class Year {
		final Snowfall snow;
		/** Null while seasons are turned off, or if history does not go on. */
		Moment now;
		/** False until the first look at the calendar. */
		boolean known;
		final Map<Coord, Boolean> hard = new HashMap<>();
		final Map<ServerPlayer, SeasonPayload> sent = new WeakHashMap<>();

		Year(ServerLevel level) {
			snow = new Snowfall(level, chunk -> depthAt(level, this, chunk));
		}
	}

	private static final Map<ServerLevel, Year> YEARS = new HashMap<>();

	private Seasons() {
	}

	public static void init() {
		SeasonPayload.register();
		Farming.init();
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, isNew) -> YEARS.computeIfAbsent(level, Year::new).snow.loaded(chunk));
		ServerChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> {
			Year year = YEARS.get(level);
			if (year != null) year.snow.unloaded(chunk);
		});
		ServerTickEvents.END_LEVEL_TICK.register(Seasons::tick);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> YEARS.clear());
	}

	private static void tick(ServerLevel level) {
		Year year = YEARS.computeIfAbsent(level, Year::new);
		if (level.getGameTime() % 20 == 0) look(level, year);
		if (!year.known) return;
		year.snow.tick();
		if (isWinter(year) && level.isRaining()) year.snow.snow();
	}

	private static void look(ServerLevel level, Year year) {
		Moment before = year.now, now = level.getGameRules().get(HistoryRules.SEASONS) ? StoryModule.moment(level).orElse(null) : null;
		year.now = now;
		if (!year.known || (before == null ? null : before.season()) != (now == null ? null : now.season()) || before != null && before.year() != now.year()) {
			year.hard.clear();
			boolean turned = year.known;
			year.known = true;
			year.snow.turn();
			if (turned && before != null && isWinter(year) && level.getGameRules().get(GameRules.ADVANCE_WEATHER)) {
				// The snow should be seen to fall.
				level.getServer().setWeatherParameters(0, FIRST_SNOW, true, false);
			}
		}
		for (ServerPlayer player : level.players()) {
			if (!ServerPlayNetworking.canSend(player, SeasonPayload.TYPE)) continue;
			SeasonPayload view = now == null ? SeasonPayload.NONE
				: new SeasonPayload(true, now.season(), now.half(), isHardWinter(level, player.getBlockX(), player.getBlockZ()), StoryModule.festivalNear(player));
			if (!view.equals(year.sent.put(player, view))) ServerPlayNetworking.send(player, view);
		}
	}

	private static boolean isWinter(Year year) {
		return year.now != null && year.now.season() == Season.WINTER;
	}

	private static int depthAt(ServerLevel level, Year year, ChunkPos chunk) {
		if (!isWinter(year)) return 0;
		return isHard(level, year, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ()) ? 2 : 1;
	}

	private static boolean isHard(ServerLevel level, Year year, int x, int z) {
		Coord tile = Landscape.tileAt(level, x, z);
		return year.hard.computeIfAbsent(tile, t -> Climate.isHard(level.getSeed(), year.now.year(), t.x(), t.y()));
	}

	// --- For others --------------------------------------------------------------------------------------------------

	/** True while the snow lies deep around here. */
	public static boolean isHardWinter(ServerLevel level, int x, int z) {
		Year year = YEARS.get(level);
		return year != null && isWinter(year) && isHard(level, year, x, z) && hasWinter(level.getBiome(new BlockPos(x, level.getSeaLevel(), z)));
	}

	/** True if it is this season, and seasons are not turned off. */
	public static boolean is(ServerLevel level, Season season) {
		Year year = YEARS.get(level);
		return year != null && year.now != null && year.now.season() == season;
	}

	/** True where rain turns to snow for one season of the year, or for all of them. */
	public static boolean hasWinter(Holder<Biome> biome) {
		return !biome.is(Biomes.MANGROVE_SWAMP) && hasWinter(biome.value());
	}

	/** The same, for whoever does not know which biome it is. */
	public static boolean hasWinter(Biome biome) {
		return biome.hasPrecipitation() && biome.getBaseTemperature() < WARM;
	}

	/** Minecraft looks after the snow there by itself. */
	static boolean isColdAllYear(Level level, BlockPos pos) {
		return level.getBiome(pos).value().getPrecipitationAt(pos, level.getSeaLevel()) == Biome.Precipitation.SNOW;
	}

	/** Rain is snow in winter. Called by the mixin. */
	public static Biome.Precipitation precipitation(ServerLevel level, BlockPos pos, Biome.Precipitation usual) {
		return usual == Biome.Precipitation.RAIN && is(level, Season.WINTER) && hasWinter(level.getBiome(pos)) ? Biome.Precipitation.SNOW : usual;
	}

	/** What will be there again in spring, for whoever writes down how the land is. */
	public static BlockState withoutWinter(LevelChunk chunk, BlockPos pos, BlockState there) {
		return Snowfall.withoutWinter(chunk, pos, there);
	}

	/** True once the snow of this chunk is as it should be. */
	public static boolean isDone(ServerLevel level, LevelChunk chunk) {
		Year year = YEARS.get(level);
		return year != null && year.known && year.snow.isDone(chunk);
	}
}
