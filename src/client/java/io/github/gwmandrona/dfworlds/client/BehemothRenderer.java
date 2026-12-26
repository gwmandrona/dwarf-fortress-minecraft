package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.beast.Bones;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Hide;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;

/** Draws forgotten beasts, titans and demons. Each has a model and a skin of its own, made when it is first seen. */
final class BehemothRenderer extends MobRenderer<Behemoth, BehemothRenderer.State, BehemothModel> {
	static final class State extends LivingEntityRenderState {
		Form form;
		/** 1 when it has just begun to strike, 0 once it is done. */
		float strike;
		float rearing;
		float aloft;
	}

	/** @param glow what shines in the dark, or null if nothing does */
	private record Body(BehemothModel model, Identifier skin, Identifier glow, List<TextureResources> textures) {}

	private static final Map<Form, Body> BODIES = new HashMap<>();
	private static final BehemothModel NOTHING = new BehemothModel(null);
	private static int made;

	private BehemothRenderer(EntityRendererProvider.Context context) {
		super(context, NOTHING, 1);
		addLayer(new Glow(this));
	}

	static void register() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Behemoth.TYPE, BehemothRenderer::new);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(BehemothRenderer::forget));
	}

	private static void forget() {
		for (Body body : BODIES.values()) {
			Minecraft.getInstance().getTextureManager().release(body.skin());
			if (body.glow() != null) Minecraft.getInstance().getTextureManager().release(body.glow());
			body.textures().forEach(TextureResources::close);
		}
		BODIES.clear();
	}

	private static Body bodyOf(Form form) {
		return BODIES.computeIfAbsent(form, f -> {
			List<Bones.Part> bones = Bones.of(f);
			Hide hide = Hide.of(f, bones);
			int number = made++;
			List<TextureResources> textures = new ArrayList<>();
			Identifier skin = texture("beast/" + number, hide.width(), hide.height(), hide.pixels(), textures);
			boolean glows = Arrays.stream(hide.glow()).anyMatch(pixel -> pixel >>> 24 != 0);
			return new Body(new BehemothModel(new BehemothModel.Plan(f, bones, hide)), skin, glows ? texture("beast/" + number + "_glow", hide.width(), hide.height(), hide.glow(), textures) : null, textures);
		});
	}

	static Identifier texture(String name, int width, int height, int[] pixels, List<TextureResources> textures) {
		Identifier id = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name);
		try (NativeImage image = new NativeImage(width, height, false)) {
			for (int i = 0; i < pixels.length; i++) image.setPixel(i % width, i / width, pixels[i]);
			textures.add(TextureResources.from2dImage(() -> "Skin of a beast", image));
		}
		Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(textures.getLast()));
		return id;
	}

	@Override
	public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(Behemoth beast, State state, float partial) {
		super.extractRenderState(beast, state, partial);
		state.form = beast.form();
		state.strike = beast.strike(partial);
		state.rearing = beast.rearing(partial);
		state.aloft = beast.aloft(partial);
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		// The server tells what it is right after it tells that it is there.
		if (state.form == null) return;
		model = bodyOf(state.form).model();
		super.submit(state, pose, nodes, camera);
	}

	@Override
	public Identifier getTextureLocation(State state) { return bodyOf(state.form).skin(); }

	@Override
	protected RenderType getRenderType(State state, boolean visible, boolean ghostly, boolean outlined) {
		return visible && state.form.stuff().isClear() ? RenderTypes.entityTranslucent(getTextureLocation(state)) : super.getRenderType(state, visible, ghostly, outlined);
	}

	@Override
	protected AABB getBoundingBoxForCulling(Behemoth beast, float partial) {
		// Wings, legs and tails reach far beyond what can be hit.
		return super.getBoundingBoxForCulling(beast, partial).inflate(4, 2, 4);
	}

	@Override
	protected float getShadowRadius(State state) { return state.form == null ? 0 : (float) state.form.width() / 2 * state.scale; }

	private static final class Glow extends RenderLayer<State, BehemothModel> {
		private Glow(BehemothRenderer renderer) { super(renderer); }

		@Override
		public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, State state, float yRot, float xRot) {
			Identifier glow = state.form == null || state.isInvisible ? null : bodyOf(state.form).glow();
			if (glow != null) nodes.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(glow), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
		}
	}
}
