package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.dungeon.Room;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** Finds dungeons on the real land and goes into them, for the test in the real client. */
public final class DungeonScenes {
	private DungeonScenes() {}

	private static List<PlacedDungeon> all(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return story.places().stream().flatMap(p -> story.dungeonOf(p.site().id()).stream()).toList();
	}

	/** How many of each make fit into the land. */
	public static String count(ServerPlayer player) {
		return all(player).stream().collect(Collectors.groupingBy(d -> d.dungeon().make(), java.util.TreeMap::new, Collectors.mapping(d -> d.dungeon().danger(), Collectors.toList()))).toString();
	}

	private static PlacedDungeon find(ServerPlayer player, String make) {
		return all(player).stream().filter(d -> d.dungeon().make() == Make.valueOf(make)).max(java.util.Comparator.comparingInt(d -> d.dungeon().rooms().size())).orElseThrow();
	}

	public static void above(ServerPlayer player, String make) { look(player, find(player, make).at(0, 2, 0), 14, 22, 12); }

	/** Everything a room was given, seen from beside its entrance. Its number, or -1 if there is no such room. */
	public static int enter(ServerPlayer player, String make, String role, boolean back) {
		PlacedDungeon placed = find(player, make);
		Dungeon dungeon = placed.dungeon();
		int number = dungeon.find(Room.Role.valueOf(role));
		if (number < 0) return -1;
		Room room = dungeon.rooms().get(number);
		int across = room.form() == Room.Form.SQUARE && room.role() != Room.Role.NAVE ? room.across() - 1 : 0, along = (back ? 1 : -1) * (room.along() - 1);
		BlockPos from = placed.at(room.atX(across, along), room.y(), room.atZ(across, along)), to = placed.at(room.atX(0, -along / 3), room.y() + 1, room.atZ(0, -along / 3));
		look(player, to, from.getX() - to.getX(), from.getZ() - to.getZ(), Math.min(room.height() - 2, 2));
		return number;
	}

	public static String tell(ServerPlayer player, String make) {
		PlacedDungeon placed = find(player, make);
		return placed.middle() + " " + placed.dungeon().danger() + " " + placed.dungeon().rooms().stream().map(r -> r.role() + "@" + r.y()).toList() + " | " + placed.dungeon().warning() + " | "
			+ placed.spots(io.github.gwmandrona.dfworlds.dungeon.Spot.Kind.TABLET).stream().map(io.github.gwmandrona.dfworlds.dungeon.Spot::text).toList() + " | " + placed.dungeon().riddle();
	}

	private static void look(ServerPlayer player, BlockPos at, int dx, int dz, int up) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		double y = at.getY() + up - 1;
		player.teleportTo(player.level(), at.getX() + dx + 0.5, y, at.getZ() + dz + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(dx, -dz)),
			(float) Math.toDegrees(Math.atan2(y + player.getEyeHeight() - at.getY() - 0.5, Math.hypot(dx, dz))), true);
	}
}
