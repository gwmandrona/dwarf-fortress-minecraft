package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.beast.Bones;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Hide;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/** The boxes of one beast, and how they move. */
final class BehemothModel extends EntityModel<BehemothRenderer.State> {
	record Plan(Form form, List<Bones.Part> bones, Hide hide) {}

	private final Form form;
	private final List<Bones.Part> bones;
	private final List<ModelPart> parts;

	/** @param plan null for something that cannot be seen */
	BehemothModel(Plan plan) { this(plan, new ArrayList<>()); }

	private BehemothModel(Plan plan, List<ModelPart> parts) {
		super(build(plan, parts));
		this.parts = parts;
		form = plan == null ? null : plan.form();
		bones = plan == null ? List.of() : plan.bones();
	}

	private static ModelPart build(Plan plan, List<ModelPart> parts) {
		Map<String, ModelPart> roots = new HashMap<>();
		if (plan == null) return new ModelPart(List.of(), roots);
		List<Map<String, ModelPart>> children = new ArrayList<>();
		int number = 0;
		for (Bones.Part bone : plan.bones()) {
			List<ModelPart.Cube> cubes = new ArrayList<>();
			for (Bones.Box box : bone.boxes()) {
				int[] place = plan.hide().places().get(number++);
				cubes.add(new ModelPart.Cube(place[0], place[1], box.x(), box.y(), box.z(), box.w(), box.h(), box.d(), 0, 0, 0, false, plan.hide().width(), plan.hide().height(),
					EnumSet.allOf(Direction.class)));
			}
			Map<String, ModelPart> under = new HashMap<>();
			ModelPart part = new ModelPart(cubes, under);
			part.setInitialPose(PartPose.offsetAndRotation(bone.x(), bone.y(), bone.z(), bone.xr(), bone.yr(), bone.zr()));
			part.resetPose();
			(bone.parent() < 0 ? roots : children.get(bone.parent())).put("part" + parts.size(), part);
			children.add(under);
			parts.add(part);
		}
		return new ModelPart(List.of(), roots);
	}

	@Override
	public void setupAnim(BehemothRenderer.State state) {
		super.setupAnim(state);
		if (form == null) return;
		float time = state.ageInTicks * (float) form.pace() * 3.2F, stride = state.walkAnimationPos * 0.45F, speed = Math.min(1, state.walkAnimationSpeed);
		// Up quickly and down slowly.
		float blow = Mth.sin(Mth.sqrt(state.strike) * Mth.PI), rear = state.rearing, aloft = state.aloft;
		float alive = state.deathTime > 0 ? 0 : 1;
		for (int i = 0; i < parts.size(); i++) {
			Bones.Part bone = bones.get(i);
			ModelPart part = parts.get(i);
			float phase = bone.phase(), side = bone.side();
			switch (bone.joint()) {
				case STILL -> {
				}
				case HEAD -> {
					part.yRot += Math.clamp(state.yRot, -45, 45) * Mth.DEG_TO_RAD;
					part.xRot += Math.clamp(state.xRot, -35, 35) * Mth.DEG_TO_RAD - rear * 0.35F + blow * 0.45F;
					part.z -= blow * 2;
					part.zRot += Mth.sin(time * 0.09F) * 0.03F * alive;
				}
				case JAW -> part.xRot += Math.max(rear * 0.7F, blow * 0.6F) + (Mth.sin(time * 0.1F) + 1) * 0.03F * alive;
				case LEG -> part.xRot += Mth.cos(stride + phase) * 0.75F * speed * (1 - aloft) + aloft * 0.5F;
				case CRAWL -> {
					part.yRot += Mth.cos(stride * 1.6F + phase) * 0.35F * speed;
					part.zRot += side * Math.abs(Mth.sin(stride * 1.6F + phase)) * -0.3F * speed;
				}
				case ARM -> {
					part.xRot += Mth.cos(stride + phase) * 0.45F * speed - blow * 1.3F - rear * 0.9F;
					part.zRot += side * -(0.04F + Mth.sin(time * 0.07F) * 0.03F) * alive;
				}
				case WING -> part.zRot += side * (Mth.lerp(aloft, Mth.sin(time * 0.07F) * 0.06F + rear * 0.4F, Mth.sin(state.ageInTicks * 0.55F) * 0.75F));
				case WINGTIP -> part.zRot += side * (Mth.lerp(aloft, Mth.sin(time * 0.07F + 0.5F) * 0.04F, Mth.sin(state.ageInTicks * 0.55F - 0.9F) * 0.5F));
				case TAIL -> {
					part.yRot += Mth.sin(time * 0.08F + phase) * 0.14F * alive + Mth.sin(stride + phase) * 0.1F * speed;
					part.xRot += Mth.cos(time * 0.05F + phase) * 0.03F;
				}
				case STING -> {
					part.xRot += Mth.sin(time * 0.08F + phase) * 0.04F * alive + blow * 0.3F - rear * 0.12F;
					part.yRot += Mth.sin(time * 0.06F + phase) * 0.05F * alive;
				}
				case WAVE -> {
					part.yRot += Mth.sin(time * 0.1F + stride * 0.6F + phase) * (0.06F + 0.14F * speed) * alive;
					part.xRot += Mth.cos(time * 0.07F + phase) * 0.03F * alive;
				}
				case TENTACLE -> {
					part.xRot += Mth.sin(time * 0.09F + phase) * (0.12F + 0.1F * speed) * alive - rear * 0.25F - (phase < 1.5F ? blow * 0.4F : 0);
					part.zRot += Mth.cos(time * 0.07F + phase * 1.7F) * 0.1F * alive;
				}
				case PULSE -> {
					float breath = Mth.sin(time * 0.1F + phase) * 0.025F * alive;
					part.xScale += breath + rear * 0.04F;
					part.zScale += breath;
					part.yScale += (form.shape().eyes() == 0 ? -breath * 1.5F + Mth.sin(stride * 1.2F) * 0.08F * speed : -breath * 0.4F);
				}
			}
		}
	}
}
