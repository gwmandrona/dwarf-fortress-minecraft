package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.cavern.CavernModule;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.Caverns;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;

/**
 * Forgotten beasts from the export, which have no place on the map. Each keeps to one of the three caverns and
 * comes for a player who stays there long enough, once.
 */
public final class ForgottenBeasts {
	private static final int CHECK_TICKS = 100;
	/** With a check every five seconds, about ten minutes in a cavern on average. */
	private static final double ODDS = 1 / 120.0;
	/** Below these heights begin the second and third caverns. */
	private static final int SECOND = -29;
	private static final int THIRD = -103;
	private static final int NEAREST = 20;
	private static final int FARTHEST = 36;

	/** The beasts that have come already, alive or not. */
	private static final class Met extends SavedData {
		private static final Codec<Met> CODEC = Codec.INT.listOf().xmap(Met::new, met -> List.copyOf(met.figures));
		private static final SavedDataType<Met> TYPE =
			new SavedDataType<>(CreatureData.id("forgotten_beasts"), () -> new Met(List.of()), CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

		private final Set<Integer> figures;

		private Met(List<Integer> figures) {
			this.figures = new HashSet<>(figures);
		}
	}

	private ForgottenBeasts() {
	}

	static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK_TICKS != 0 || !CreatureModule.isDfLevel(level)) {
				return;
			}
			for (ServerPlayer player : List.copyOf(level.players())) {
				GameRules rules = level.getGameRules();
				if (rules.get(WorldSettings.FORGOTTEN_BEASTS) && player.isAlive() && !player.isCreative() && !player.isSpectator() && isInCavern(player)
						&& level.getRandom().nextDouble() < rules.get(WorldSettings.FORGOTTEN_BEAST_STRENGTH).odds(ODDS)) {
					next(level, ExportedWorld.of(level).world().figures(), layerAt(player.getBlockY()), ExportedWorld.of(level).lookup().scale().tileAt(player.getBlockX(), player.getBlockZ()))
						.filter(beast -> !StoryModule.isThreat(level, beast.id())).ifPresent(beast -> send(player, beast));
				}
			}
		});
	}

	/**
	 * The next beast of a cavern that nobody has met. Those that history last saw below this very land come first.
	 *
	 * @param tile where on the map to look, or null for anywhere
	 */
	public static Optional<HistoricalFigure> next(ServerLevel level, Collection<HistoricalFigure> figures, int layer, Coord tile) {
		DfWorld world = ExportedWorld.of(level).world();
		Set<Integer> met = level.getDataStorage().computeIfAbsent(Met.TYPE).figures;
		return figures.stream().filter(figure -> figure.isAlive() && figure.siteLinks().isEmpty() && !met.contains(figure.id())
			&& Caverns.layerOf(figure) == layer && figure.race().toUpperCase(Locale.ROOT).startsWith("FORGOTTEN_BEAST"))
			.min(Comparator.comparing(figure -> !Caverns.isUnder(world, figure, tile)));
	}

	/** Those that have come. They are where players left them, and nowhere else. */
	public static Set<Integer> met(ServerLevel level) { return Set.copyOf(level.getDataStorage().computeIfAbsent(Met.TYPE).figures); }

	/** Brings the beast close to the player, out of reach. Returns null if there is no room, and it can come another time. */
	public static Mob send(ServerPlayer player, HistoricalFigure figure) {
		ServerLevel level = player.level();
		BlockPos pos = roomNear(player);
		Mob beast = pos == null ? null : NamedCreatures.spawn(level, pos, figure);
		if (beast == null) {
			return null;
		}
		Met met = level.getDataStorage().computeIfAbsent(Met.TYPE);
		met.figures.add(figure.id());
		met.setDirty();
		player.sendSystemMessage(Component.literal("Something huge stirs in the dark."));
		return beast;
	}

	private static boolean isInCavern(ServerPlayer player) {
		var biome = player.level().getBiome(player.blockPosition());
		return (biome.is(Biomes.LUSH_CAVES) || biome.is(Biomes.DRIPSTONE_CAVES)) && !player.level().canSeeSky(player.blockPosition())
			&& CavernModule.isCavern(player.level(), player.blockPosition());
	}

	static int layerAt(int y) {
		return y >= SECOND ? 0 : y >= THIRD ? 1 : 2;
	}

	private static BlockPos roomNear(ServerPlayer player) {
		ServerLevel level = player.level();
		for (int attempt = 0; attempt < 30; attempt++) {
			double angle = player.getRandom().nextDouble() * Math.PI * 2;
			double distance = NEAREST + player.getRandom().nextDouble() * (FARTHEST - NEAREST);
			BlockPos.MutableBlockPos pos = player.blockPosition().offset((int) (Math.cos(angle) * distance), 10, (int) (Math.sin(angle) * distance)).mutable();
			if (!level.isLoaded(pos)) {
				continue;
			}
			for (int down = 0; down < 24; down++, pos.move(0, -1, 0)) {
				if (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
						&& level.noCollision(new AABB(pos).inflate(1.3, 0, 1.3).expandTowards(0, 3, 0)) && level.getFluidState(pos).isEmpty()) {
					return pos.immutable();
				}
			}
		}
		return null;
	}
}
