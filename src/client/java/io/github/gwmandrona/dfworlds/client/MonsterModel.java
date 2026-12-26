package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.monster.Body;
import io.github.gwmandrona.dfworlds.monster.Painter;
import io.github.gwmandrona.dfworlds.monster.Poser;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;

/** The boxes of one legendary monster. {@link Poser} knows how they move. */
final class MonsterModel extends EntityModel<MonsterRenderer.State> {
	private final Poser poser;
	private final List<ModelPart> parts;

	/** @param body null for something that cannot be seen */
	MonsterModel(Body body, Painter paint) { this(body, paint, new ArrayList<>()); }

	private MonsterModel(Body body, Painter paint, List<ModelPart> parts) {
		super(build(body, paint, parts));
		this.parts = parts;
		poser = body == null ? null : new Poser(body);
	}

	static ModelPart build(Body body, Painter paint, List<ModelPart> parts) {
		Map<String, ModelPart> roots = new HashMap<>();
		if (body == null) return new ModelPart(List.of(), roots);
		List<Map<String, ModelPart>> children = new ArrayList<>();
		int number = 0;
		for (Body.Part bone : body.parts()) {
			List<ModelPart.Cube> cubes = new ArrayList<>();
			for (Body.Box box : bone.boxes()) {
				int[] place = paint.places().get(number++);
				cubes.add(new ModelPart.Cube(place[0], place[1], box.x(), box.y(), box.z(), box.w(), box.h(), box.d(), 0, 0, 0, false, Painter.WIDTH, paint.height(), EnumSet.allOf(Direction.class)));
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
	public void setupAnim(MonsterRenderer.State state) {
		super.setupAnim(state);
		if (poser == null || state.now == null) return;
		float[][] pose = poser.pose(state.now);
		for (int i = 0; i < parts.size(); i++) {
			ModelPart part = parts.get(i);
			float[] by = pose[i];
			part.x += by[0];
			part.y += by[1];
			part.z += by[2];
			part.xRot += by[3];
			part.yRot += by[4];
			part.zRot += by[5];
			part.xScale *= by[6];
			part.yScale *= by[7];
			part.zScale *= by[8];
			// What is squeezed to nothing would still be drawn as a flat speck.
			part.visible = by[6] != 0;
		}
	}
}
