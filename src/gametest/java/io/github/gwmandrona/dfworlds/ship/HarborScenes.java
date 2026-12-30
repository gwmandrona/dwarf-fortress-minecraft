package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.story.Harborside;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Shows harbors to the tests. */
public final class HarborScenes {
	private HarborScenes() {}

	public static Harbor of(ServerPlayer player, int site) {
		return Harborside.harbors(player.level()).of(site).orElseThrow(() -> new IllegalStateException("Site " + site + " has no harbor"));
	}

	/** @param from where the eye is and @param to what it looks at, both in the harbor's own coordinates, with heights above the quay */
	public static void view(ServerPlayer player, int site, double[] from, double[] to) {
		Harbor harbor = of(player, site);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		Vec3 eye = at(harbor, from), way = at(harbor, to).subtract(eye);
		player.teleportTo(player.level(), eye.x, eye.y - player.getEyeHeight(), eye.z, Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
			(float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
	}

	private static Vec3 at(Harbor harbor, double[] at) { return new Vec3(harbor.worldX((int) at[0], (int) at[2]) + 0.5, Harbor.LEVEL + at[1], harbor.worldZ((int) at[0], (int) at[2]) + 0.5); }
}
