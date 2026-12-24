package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.fortress.Spot;
import io.github.gwmandrona.dfworlds.story.Marking;
import io.github.gwmandrona.dfworlds.ui.MarkingPayloads;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** Outlines in the world, of what is marked for the settlers and of what the player is marking now. */
final class MarkedAreas {
	private static final int CHOSEN = 0xffffffff;
	private static final float LINE = 3;
	/** A little larger than the blocks, so that the lines are not inside them. */
	private static final double OVER = 0.02;

	private static MarkingPayloads.Areas areas = new MarkingPayloads.Areas(Optional.empty(), List.of());

	private MarkedAreas() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(MarkingPayloads.Areas.TYPE, (sent, context) -> areas = sent);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> areas = new MarkingPayloads.Areas(Optional.empty(), List.of())));
		LevelExtractionEvents.END_EXTRACTION.register(context -> draw(Minecraft.getInstance()));
	}

	private static void draw(Minecraft client) {
		if (client.player == null) return;
		if (client.gui.screen() instanceof OrderScreen open) {
			Plan plan = open.plan();
			box(plan.low(), plan.high(), open.problem().isEmpty() ? CHOSEN : Look.BAD, true);
			return;
		}
		if (!Marking.holdsRod(client.player)) return;
		areas.marked().forEach(area -> box(area.low(), area.high(), colorOf(area.kind()), false));
		areas.corner().ifPresent(corner -> {
			Spot from = corner.at(), to = from;
			if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
				to = new Spot(hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ());
			}
			box(new Spot(Math.min(from.x(), to.x()), Math.min(from.y(), to.y()), Math.min(from.z(), to.z())),
				new Spot(Math.max(from.x(), to.x()), Math.max(from.y(), to.y()), Math.max(from.z(), to.z())), CHOSEN, true);
		});
	}

	/** Gold for what is dug, blue for what is built, and green for trees. */
	private static int colorOf(PlanKind kind) {
		return kind == PlanKind.FELL ? Look.GOOD : kind.isBuilt() ? 0xff6ab0e0 : Look.GOLD;
	}

	private static void box(Spot low, Spot high, int color, boolean filled) {
		AABB box = new AABB(low.x() - OVER, low.y() - OVER, low.z() - OVER, high.x() + 1 + OVER, high.y() + 1 + OVER, high.z() + 1 + OVER);
		// Also seen through the ground, because most of what is dug lies in it.
		Gizmos.cuboid(box, filled ? GizmoStyle.strokeAndFill(color, LINE, color & 0xffffff | 0x28000000) : GizmoStyle.stroke(color, LINE)).setAlwaysOnTop();
	}

	/** Where someone stands, seen from the middle of the area. */
	static Side sideOf(Minecraft client, Plan.Click first, Plan.Click second) {
		return Side.towards(client.player.getX() - (first.at().x() + second.at().x() + 1) / 2.0, client.player.getZ() - (first.at().z() + second.at().z() + 1) / 2.0);
	}
}
