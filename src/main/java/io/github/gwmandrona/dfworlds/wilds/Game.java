package io.github.gwmandrona.dfworlds.wilds;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Quarry;
import io.github.gwmandrona.dfworlds.creature.Wildlife;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.Animal;

/** Wild animals grow scarce where players hunt a lot, and where a great beast does. */
public final class Game {
	private static final Codec<Quarry> QUARRY = RecordCodecBuilder.create(i -> i.group(
		Codec.DOUBLE.fieldOf("pressure").forGetter(Quarry::pressure),
		Codec.LONG.fieldOf("updated_at").forGetter(Quarry::updatedAt)).apply(i, Quarry::new));
	private static final AttachmentType<Map<String, Quarry>> HUNTED =
		AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "hunted"), Codec.unboundedMap(Codec.STRING, QUARRY));

	private Game() {
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Animal animal && source.getEntity() instanceof ServerPlayer hunter && animal.level() instanceof ServerLevel level
				&& CreatureModule.isDfLevel(level) && Wildlife.isGame(animal)) killed(level, animal.blockPosition(), hunter);
		});
	}

	private static boolean isOn(ServerLevel level) {
		return level.getGameRules().get(HistoryRules.WILD_LANDS);
	}

	private static String key(Coord tile) {
		return tile.x() + ":" + tile.y();
	}

	private static void killed(ServerLevel level, BlockPos pos, ServerPlayer hunter) {
		if (!isOn(level)) return;
		long now = level.getGameTime();
		String key = key(Landscape.tileAt(level, pos.getX(), pos.getZ()));
		Map<String, Quarry> all = new HashMap<>(level.getAttachedOrElse(HUNTED, Map.of()));
		Quarry before = all.getOrDefault(key, Quarry.UNTOUCHED), after = before.afterKill(now);
		all.values().removeIf(quarry -> quarry.at(now) == 0);
		all.put(key, after);
		level.setAttached(HUNTED, Map.copyOf(all));
		if (crosses(before, after, now, Quarry.GONE)) {
			hunter.sendSystemMessage(Component.literal("This land is hunted out. " + (level.getGameRules().get(WorldSettings.PROWLERS) ? "What lives on its animals is hungry now, and will come for you. " : "")
				+ "Give it " + Quarry.daysToRecover(after.at(now)) + " days, and animals will come back."));
		} else if (crosses(before, after, now, Quarry.SCARCE)) {
			hunter.sendSystemMessage(Component.literal("Animals are growing scarce here, and wary of you. Hunt somewhere else for a while."));
		}
	}

	private static boolean crosses(Quarry before, Quarry after, long now, double line) {
		return before.at(now) < line && after.at(now) >= line;
	}

	/** How hard this place is hunted, by players or a beast. See {@link Quarry}. */
	public static double pressureAt(ServerLevel level, BlockPos pos) {
		boolean beasts = !Landscape.isUnchanged(level), players = level.hasAttached(HUNTED);
		if (!beasts && !players || !isOn(level)) return 0;
		Coord tile = Landscape.tileAt(level, pos.getX(), pos.getZ());
		double pressure = players ? level.getAttached(HUNTED).getOrDefault(key(tile), Quarry.UNTOUCHED).at(level.getGameTime()) : 0;
		return beasts && Landscape.isHunted(level, tile) ? Math.max(pressure, Quarry.BEAST) : pressure;
	}

	/** True if an animal that would appear here does not. */
	public static boolean isMissing(ServerLevel level, BlockPos pos) {
		double pressure = pressureAt(level, pos);
		return pressure > 0 && level.getRandom().nextDouble() < Quarry.emptiness(pressure);
	}

	/** True where predators find so little that they turn on people, as in a hard winter. */
	public static boolean isHungry(ServerLevel level, BlockPos pos) {
		return level.getGameRules().get(WorldSettings.PROWLERS) && (pressureAt(level, pos) >= Quarry.GONE || Seasons.isHardWinter(level, pos.getX(), pos.getZ()));
	}

	/** Lets all land recover at once. For tests. */
	public static void recover(ServerLevel level) {
		level.removeAttached(HUNTED);
	}
}
