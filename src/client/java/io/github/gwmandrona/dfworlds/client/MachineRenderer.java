package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.machine.Machines;
import io.github.gwmandrona.dfworlds.machine.SourceBlockEntity;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Draws the wheels of water wheels and the sails of windmills. They are larger than their block, and they turn. */
final class MachineRenderer implements BlockEntityRenderer<SourceBlockEntity, MachineRenderer.State> {
	private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "textures/entity/machine.png");
	private static final int SHEET = 128, CLOTH = 64;
	private static final int PADDLES = 8, SAILS = 4;
	/** One sees a windmill from afar. */
	private static final int VIEW = 160;

	private final ModelPart wheel = wheel(), sails = sails();

	static final class State extends BlockEntityRenderState {
		boolean windmill;
		float angle, facing;
	}

	static void register() {
		BlockEntityRendererProvider<SourceBlockEntity, State> provider = context -> new MachineRenderer();
		Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Machines.SOURCE), provider);
	}

	private static float turn(int part, int parts) {
		return (float) (2 * Math.PI * part / parts);
	}

	/** Three by three blocks: two rims with spokes, and paddles between them. */
	private static ModelPart wheel() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int i = 0; i < PADDLES; i++) {
			CubeListBuilder cubes = CubeListBuilder.create().texOffs(0, 24).addBox(-0.75F, 16, -6.5F, 1.5F, 7.5F, 13);
			for (float z : new float[] {-7, 5}) {
				cubes.texOffs(0, 0).addBox(-1, 3, z, 2, 17, 2);
				// A bit shorter than the way to the next one, so that the ends do not flicker.
				cubes.texOffs(16, 0).addBox(-8.1F, 17.5F, z + (i % 2 == 0 ? 0.02F : -0.02F), 16.2F, 2.5F, 2);
			}
			root.addOrReplaceChild("spoke" + i, cubes, PartPose.rotation(0, 0, turn(i, PADDLES)));
		}
		root.addOrReplaceChild("hub", CubeListBuilder.create().texOffs(64, 0).addBox(-4.5F, -4.5F, -7.5F, 9, 9, 15), PartPose.ZERO);
		return LayerDefinition.create(mesh, SHEET, SHEET).bakeRoot();
	}

	/** Seven by seven blocks, one block in front of the windmill. */
	private static ModelPart sails() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		for (int i = 0; i < SAILS; i++) {
			PartDefinition arm = root.addOrReplaceChild("arm" + i, CubeListBuilder.create().texOffs(0, 0).addBox(-1, 0, -1, 2, 54, 2), PartPose.rotation(0, 0, turn(i, SAILS)));
			CubeListBuilder sail = CubeListBuilder.create().texOffs(0, CLOTH).addBox(1, 11, -0.25F, 12, 42, 0.5F);
			for (int bar = 0; bar < 5; bar++) sail.texOffs(16, 0).addBox(0, 11 + bar * 10.25F, 0.25F, 13.5F, 1, 1);
			sail.texOffs(8, 0).addBox(12.5F, 11, 0.25F, 1, 42, 1);
			// Set against the wind.
			arm.addOrReplaceChild("sail", sail, PartPose.rotation(0, 0.3F, 0));
		}
		root.addOrReplaceChild("hub", CubeListBuilder.create().texOffs(64, 0).addBox(-4, -4, -3, 8, 8, 6), PartPose.ZERO);
		root.addOrReplaceChild("shaft", CubeListBuilder.create().texOffs(64, 24).addBox(-2, -2, -5, 4, 4, 13), PartPose.ZERO);
		return LayerDefinition.create(mesh, SHEET, SHEET).bakeRoot();
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SourceBlockEntity source, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.CrumblingOverlay breaking) {
		BlockEntityRenderer.super.extractRenderState(source, state, partialTicks, camera, breaking);
		state.windmill = source.isWindmill();
		state.angle = source.angle(partialTicks);
		state.facing = 180 - source.facing().toYRot();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		pose.pushPose();
		pose.translate(0.5F, 0.5F, 0.5F);
		pose.rotateDegrees(Axis.YP, state.facing);
		if (state.windmill) pose.translate(0, 0, -0.95F);
		pose.rotateDegrees(Axis.ZP, state.angle);
		nodes.submitModelPart(state.windmill ? sails : wheel, pose, RenderTypes.entityCutout(TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY, null);
		pose.popPose();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return VIEW;
	}
}
