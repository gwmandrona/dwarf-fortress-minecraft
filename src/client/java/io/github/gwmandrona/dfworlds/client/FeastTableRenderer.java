package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.kitchen.FeastTableBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Registry;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** What is served stands on the table, in two rows. */
final class FeastTableRenderer implements BlockEntityRenderer<FeastTableBlockEntity, FeastTableRenderer.State> {
	private static final float TOP = 14 / 16F, SIZE = 0.36F;

	static final class State extends BlockEntityRenderState {
		private final List<ItemStackRenderState> served = new ArrayList<>();
	}

	private final ItemModelResolver models;

	private FeastTableRenderer(BlockEntityRendererProvider.Context context) { models = context.itemModelResolver(); }

	static void register() {
		BlockEntityRendererProvider<FeastTableBlockEntity, State> provider = FeastTableRenderer::new;
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, Cookery.id("feast_table"), provider);
	}

	@Override
	public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(FeastTableBlockEntity table, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(table, state, partialTicks, camera, breaking);
		state.served.clear();
		for (int i = 0; i < table.served().size(); i++) {
			ItemStackRenderState one = new ItemStackRenderState();
			models.updateForTopItem(one, table.served().get(i), ItemDisplayContext.FIXED, table.getLevel(), null, i);
			state.served.add(one);
		}
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		for (int i = 0; i < state.served.size(); i++) {
			pose.pushPose();
			pose.translate(0.19F + i % 3 * 0.31F, TOP + SIZE / 2 - 0.02F, i < 3 ? 0.28F : 0.72F);
			pose.rotateDegrees(Axis.YP, (i < 3 ? 180 : 0) + 25 - i % 3 * 25);
			pose.scale(SIZE, SIZE, SIZE);
			state.served.get(i).submit(pose, nodes, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}
}
