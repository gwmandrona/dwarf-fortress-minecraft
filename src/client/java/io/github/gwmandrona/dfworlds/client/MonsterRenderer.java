package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.gwmandrona.dfworlds.creature.LegendaryBeast;
import io.github.gwmandrona.dfworlds.monster.Body;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Painter;
import io.github.gwmandrona.dfworlds.monster.Poser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Draws dragons, giants and the others of their rank. */
final class MonsterRenderer extends MobRenderer<LegendaryBeast, MonsterRenderer.State, MonsterModel> {
	static final class State extends LivingEntityRenderState {
		Kind kind;
		Poser.State now;
	}

	private record Kind(Breed breed, int twist) {}

	private record Drawn(MonsterModel model, Identifier skin, Identifier glow, List<TextureResources> textures) {}

	private static final Map<Kind, Drawn> DRAWN = new HashMap<>();
	private static final MonsterModel NOTHING = new MonsterModel(null, null);
	private static int made;

	private MonsterRenderer(EntityRendererProvider.Context context) {
		super(context, NOTHING, 1);
		addLayer(new Glow(this));
	}

	static void register() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, LegendaryBeast.TYPE, MonsterRenderer::new);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(MonsterRenderer::forget));
	}

	private static void forget() {
		for (Drawn drawn : DRAWN.values()) {
			Minecraft.getInstance().getTextureManager().release(drawn.skin());
			Minecraft.getInstance().getTextureManager().release(drawn.glow());
			drawn.textures().forEach(TextureResources::close);
		}
		DRAWN.clear();
	}

	private static Drawn drawn(Kind kind) {
		return DRAWN.computeIfAbsent(kind, k -> {
			Body body = Body.of(k.breed(), k.twist());
			Painter paint = Painter.of(body);
			List<TextureResources> textures = new ArrayList<>();
			String name = "monster/" + made++;
			return new Drawn(new MonsterModel(body, paint), BehemothRenderer.texture(name, Painter.WIDTH, paint.height(), paint.pixels(), textures),
				BehemothRenderer.texture(name + "_glow", Painter.WIDTH, paint.height(), paint.glow(), textures), textures);
		});
	}

	@Override
	public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(LegendaryBeast beast, State state, float partial) {
		super.extractRenderState(beast, state, partial);
		state.kind = beast.breed() == null ? null : new Kind(beast.breed(), beast.twist());
		if (state.kind == null) return;
		// Long legs take fewer steps.
		float walked = state.walkAnimationPos * (float) (1.1 / Math.sqrt(beast.getBbHeight()));
		state.now = beast.pose(partial, state.ageInTicks, walked, Math.min(1, state.walkAnimationSpeed * 1.4F), Math.clamp(state.yRot, -60, 60) * Mth.DEG_TO_RAD,
			Math.clamp(state.xRot, -45, 45) * Mth.DEG_TO_RAD);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		// The server tells what it is right after it tells that it is there.
		if (state.kind == null) return;
		model = drawn(state.kind).model();
		super.submit(state, pose, nodes, camera);
	}

	@Override
	public Identifier getTextureLocation(State state) { return drawn(state.kind).skin(); }

	@Override
	protected AABB getBoundingBoxForCulling(LegendaryBeast beast, float partial) {
		// Necks, wings and tails reach far beyond what can be hit.
		return super.getBoundingBoxForCulling(beast, partial).inflate(8, 4, 8);
	}

	@Override
	protected float getShadowRadius(State state) { return state.kind == null ? 0 : (float) state.kind.breed().width() / 2; }

	private static final class Glow extends RenderLayer<State, MonsterModel> {
		private Glow(MonsterRenderer renderer) { super(renderer); }

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, State state, float yRot, float xRot) {
			if (state.kind == null || state.isInvisible) return;
			nodes.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(drawn(state.kind).glow()), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		}
	}
}
