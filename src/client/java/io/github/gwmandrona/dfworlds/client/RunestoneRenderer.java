package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.rune.Carving;
import io.github.gwmandrona.dfworlds.rune.Runes;
import io.github.gwmandrona.dfworlds.rune.RunestoneBlock;
import io.github.gwmandrona.dfworlds.rune.RunestoneBlockEntity;
import java.util.List;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Registry;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;

/** The runes on the front of a runestone, one below the other. They glow. */
final class RunestoneRenderer implements BlockEntityRenderer<RunestoneBlockEntity, RunestoneRenderer.State> {
	private static final float SIZE = 1 / 28F, FRONT = 0.5F - 5 / 16F + 0.005F, HIGHEST = 1.36F, STEP = 10;
	private static final int OLD = 0xff8fc8d8, CARVED = 0xffffc860;

	static final class State extends BlockEntityRenderState {
		private List<Integer> signs = List.of();
		private float turn;
		private int color;
	}

	private final Font font;

	RunestoneRenderer(BlockEntityRendererProvider.Context context) { font = context.font(); }

	static void register() {
		BlockEntityRendererProvider<RunestoneBlockEntity, State> provider = RunestoneRenderer::new;
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, Runes.id("runestone"), provider);
	}

	@Override
	public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(RunestoneBlockEntity stone, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(stone, state, partialTicks, camera, breaking);
		state.signs = stone.signs();
		state.turn = -stone.getBlockState().getValue(RunestoneBlock.FACING).toYRot();
		state.color = stone.isOld() ? OLD : CARVED;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		if (state.signs.isEmpty()) return;
		pose.pushPose();
		pose.translate(0.5F, 0, 0.5F);
		pose.rotateDegrees(Axis.YP, state.turn);
		// In the middle of the front, however many there are.
		pose.translate(0, (HIGHEST + 0.25F + state.signs.size() * STEP * SIZE) / 2, FRONT);
		pose.scale(SIZE, -SIZE, SIZE);
		for (int i = 0; i < state.signs.size(); i++) {
			var letter = Carving.letters(List.of(state.signs.get(i))).getVisualOrderText();
			nodes.submitText(pose, -font.width(letter) / 2F, i * STEP, letter, false, Font.DisplayMode.POLYGON_OFFSET, LightCoordsUtil.FULL_BRIGHT, state.color, 0, 0);
		}
		pose.popPose();
	}
}
