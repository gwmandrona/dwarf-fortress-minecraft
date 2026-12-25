package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.husbandry.CageBlockEntity;
import io.github.gwmandrona.dfworlds.husbandry.Cages;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.SpawnerRenderState;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Shows the animal in a cage, small enough to fit. */
final class CageRenderer implements BlockEntityRenderer<CageBlockEntity, SpawnerRenderState> {
	private static final float ROOM = 0.72F;

	private final EntityRenderDispatcher entities;

	CageRenderer(BlockEntityRendererProvider.Context context) {
		entities = context.entityRenderer();
	}

	static void register() {
		BlockEntityRendererProvider<CageBlockEntity, SpawnerRenderState> provider = CageRenderer::new;
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Cages.TYPE), provider);
	}

	@Override
	public SpawnerRenderState createRenderState() {
		return new SpawnerRenderState();
	}

	@Override
	public void extractRenderState(CageBlockEntity cage, SpawnerRenderState state, float partialTicks, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(cage, state, partialTicks, camera, breaking);
		Mob mob = cage.shown();
		state.displayEntity = null;
		if (mob == null) {
			return;
		}
		state.displayEntity = entities.extractEntity(mob, partialTicks);
		state.displayEntity.lightCoords = state.lightCoords;
		state.displayEntity.nameTag = null;
		state.scale = Math.min(1, ROOM / Math.max(mob.getBbWidth() * 1.2F, mob.getBbHeight()));
		// It turns to whoever looks at it.
		state.spin = (float) Math.toDegrees(Math.atan2(camera.x - cage.getBlockPos().getX() - 0.5, camera.z - cage.getBlockPos().getZ() - 0.5));
	}

	@Override
	public void submit(SpawnerRenderState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		if (state.displayEntity == null) {
			return;
		}
		pose.pushPose();
		pose.translate(0.5F, 0.13F, 0.5F);
		pose.rotateDegrees(Axis.YP, state.spin);
		pose.scale(state.scale, state.scale, state.scale);
		entities.submit(state.displayEntity, camera, 0, 0, 0, pose, nodes);
		pose.popPose();
	}
}
