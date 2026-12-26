package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.creature.Boulder;
import io.github.gwmandrona.dfworlds.monster.Body;
import io.github.gwmandrona.dfworlds.monster.Painter;
import java.util.ArrayList;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** Draws the rock that a cyclops throws, tumbling as it flies. */
final class BoulderRenderer extends EntityRenderer<Boulder, EntityRenderState> {
	private static final float TUMBLE = 14;

	private final ModelPart rock;
	private final Identifier skin;

	private BoulderRenderer(EntityRendererProvider.Context context) {
		super(context);
		Body body = Body.boulder();
		Painter paint = Painter.of(body);
		rock = MonsterModel.build(body, paint, new ArrayList<>());
		skin = BehemothRenderer.texture("monster/boulder", Painter.WIDTH, paint.height(), paint.pixels(), new ArrayList<>());
		shadowRadius = 0.6F;
	}

	static void register() { EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Boulder.TYPE, BoulderRenderer::new); }

	@Override
	public EntityRenderState createRenderState() { return new EntityRenderState(); }

	@Override
	public void submit(EntityRenderState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0, state.boundingBoxHeight / 2, 0);
		pose.rotate(Axis.XP.rotationDegrees(state.ageInTicks * TUMBLE));
		pose.rotate(Axis.ZP.rotationDegrees(state.ageInTicks * TUMBLE * 0.6F));
		nodes.submitModelPart(rock, pose, RenderTypes.entityCutout(skin), state.lightCoords, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
		super.submit(state, pose, nodes, camera);
	}
}
