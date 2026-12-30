package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.alchemy.Powers;
import io.github.gwmandrona.dfworlds.alchemy.ThrownFlask;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Flasks in the air, and what somebody with Earthsight sees through the ground. */
final class AlchemyClient {
	private static final int NEAR = 6, PER_LEVEL = 3;
	private static final int MOST = 160, PAUSE = 10;

	private static final Map<String, Integer> COLORS = Map.ofEntries(Map.entry("coal", 0x7A7A80), Map.entry("iron", 0xE0B090), Map.entry("copper", 0xE07A50), Map.entry("gold", 0xFFD84A), Map.entry("redstone", 0xFF3A30),
		Map.entry("lapis", 0x4A7AF0), Map.entry("diamond", 0x62F0E8), Map.entry("emerald", 0x3AE06A), Map.entry("tin", 0xB8C8D0), Map.entry("adamantine", 0x4AC8FF), Map.entry("quartz", 0xF4ECE4), Map.entry("ancient_debris", 0xA0705A),
		Map.entry("zinc", 0x9CB6CC), Map.entry("nickel", 0xB8B486), Map.entry("bismuth", 0xC488CC), Map.entry("silver", 0xEEF2F8), Map.entry("lead", 0x7E84A0), Map.entry("platinum", 0xC9D3C6));

	private record Ore(BlockPos pos, int color) {}

	private static List<Ore> ores = List.of();

	private AlchemyClient() {}

	static void register() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ThrownFlask.TYPE, ThrownItemRenderer::new);
		AlchemyScreen.register();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.player == null || client.level == null) ores = List.of();
			else if (client.player.tickCount % PAUSE == 0) ores = look(client);
		});
		LevelExtractionEvents.END_EXTRACTION.register(context -> draw(Minecraft.getInstance()));
	}

	private static int reach(Minecraft client) {
		int level = Powers.level(client.player, Virtue.SIGHT, true);
		return level == 0 ? 0 : NEAR + PER_LEVEL * level;
	}

	private static List<Ore> look(Minecraft client) {
		int reach = reach(client);
		if (reach == 0) return List.of();
		BlockPos eyes = client.player.blockPosition().above();
		Map<BlockState, Boolean> kinds = new HashMap<>();
		List<Ore> all = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(eyes.offset(-reach, -reach, -reach), eyes.offset(reach, reach, reach))) {
			if (pos.distSqr(eyes) > reach * reach) continue;
			BlockState state = client.level.getBlockState(pos);
			if (!state.isAir() && kinds.computeIfAbsent(state, s -> s.is(ConventionalBlockTags.ORES))) all.add(new Ore(pos.immutable(), colorOf(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath())));
		}
		all.sort(Comparator.comparingDouble(ore -> ore.pos.distSqr(eyes)));
		return List.copyOf(all.subList(0, Math.min(MOST, all.size())));
	}

	/** Every ore has the color of what is in it. */
	private static int colorOf(String ore) {
		for (Map.Entry<String, Integer> each : COLORS.entrySet()) if (ore.contains(each.getKey())) return 0xff000000 | each.getValue();
		return Look.INK;
	}

	private static void draw(Minecraft client) {
		if (client.player == null || client.level == null) return;
		int reach = reach(client);
		if (reach == 0) return;
		for (Ore ore : ores) Gizmos.cuboid(new AABB(ore.pos).deflate(0.06), GizmoStyle.stroke(ore.color, 2)).setAlwaysOnTop();
		for (LivingEntity other : client.level.getEntitiesOfClass(LivingEntity.class, client.player.getBoundingBox().inflate(reach * 2), e -> e != client.player && e.isAlive() && !e.isInvisible())) {
			if (!client.player.hasLineOfSight(other)) Gizmos.cuboid(other.getBoundingBox(), GizmoStyle.stroke(other instanceof Enemy ? Look.BAD : Look.GOOD, 2)).setAlwaysOnTop();
		}
	}
}
