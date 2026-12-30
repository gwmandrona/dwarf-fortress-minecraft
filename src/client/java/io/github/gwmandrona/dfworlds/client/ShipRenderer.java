package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.gwmandrona.dfworlds.ship.Bolt;
import io.github.gwmandrona.dfworlds.ship.Hull;
import io.github.gwmandrona.dfworlds.ship.Ship;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** Draws the blocks of a ship. They are put together once, and again when a block or the sails change. */
final class ShipRenderer extends EntityRenderer<Ship, ShipRenderer.State> {
	private static final BlockDisplayContext ON_BOARD = BlockDisplayContext.create();
	/** The top of the water, seen from above and from below. */
	private static final float WATER = 0.89F, FILM = 0.02F;

	private record Piece(BakedQuad quad, QuadInstance look) {}

	private record Extra(BlockPos at, BlockState state, int light) {}

	/** Everything there is to draw of one ship. */
	private record Picture(Hull hull, int version, int sails, Map<ChunkSectionLayer, List<Piece>> pieces, List<Extra> extras, List<BlockPos> dry) {}

	static final class State extends EntityRenderState {
		private Picture picture;
		private float yaw, tilt;
		private int sky, block;
	}

	private final Map<Ship, Picture> pictures = new WeakHashMap<>();
	private final BlockModelResolver models;

	private ShipRenderer(EntityRendererProvider.Context context) {
		super(context);
		models = context.getBlockModelResolver();
	}

	static void register() {
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Ship.TYPE, ShipRenderer::new);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Bolt.TYPE, BoltRenderer::new);
	}

	/** An arrow, much larger. */
	private static final class BoltRenderer extends ArrowRenderer<Bolt, ArrowRenderState> {
		private static final Identifier SKIN = Identifier.withDefaultNamespace("textures/entity/projectiles/arrow.png");

		private BoltRenderer(EntityRendererProvider.Context context) { super(context); }

		@Override
		public ArrowRenderState createRenderState() { return new ArrowRenderState(); }

		@Override
		protected Identifier getTextureLocation(ArrowRenderState state) { return SKIN; }

		@Override
		public void submit(ArrowRenderState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
			pose.pushPose();
			pose.scale(2.2F, 2.2F, 2.2F);
			super.submit(state, pose, nodes, camera);
			pose.popPose();
		}
	}

	// --- Light on board ----------------------------------------------------------------------------------------------

	/** The ship as Minecraft's own renderer wants to see it, with the light of her lanterns and shade in her cabins. */
	private static final class Scene implements BlockAndTintGetter {
		private final Hull hull;
		private final byte[] sky, block;

		Scene(Hull hull) {
			this.hull = hull;
			sky = new byte[(hull.sizeX + 2) * (hull.sizeY + 2) * (hull.sizeZ + 2)];
			block = new byte[sky.length];
			ArrayDeque<BlockPos> bright = new ArrayDeque<>(), lamps = new ArrayDeque<>();
			for (int x = -1; x <= hull.sizeX; x++) {
				for (int z = -1; z <= hull.sizeZ; z++) {
					boolean open = true;
					for (int y = hull.sizeY; y >= -1; y--) {
						BlockState state = hull.get(x, y, z);
						open &= !blocks(state) || hull.isSail(x, y, z);
						BlockPos at = new BlockPos(x, y, z);
						if (open) {
							sky[index(at)] = 15;
							bright.add(at);
						}
						int shine = state.getLightEmission();
						if (shine > 0) {
							block[index(at)] = (byte) shine;
							lamps.add(at);
						}
					}
				}
			}
			spread(sky, bright);
			spread(block, lamps);
		}

		private static boolean blocks(BlockState state) { return state.canOcclude() && state.isSolidRender(); }

		private boolean has(BlockPos at) { return at.getX() >= -1 && at.getY() >= -1 && at.getZ() >= -1 && at.getX() <= hull.sizeX && at.getY() <= hull.sizeY && at.getZ() <= hull.sizeZ; }

		private int index(BlockPos at) { return ((at.getY() + 1) * (hull.sizeZ + 2) + at.getZ() + 1) * (hull.sizeX + 2) + at.getX() + 1; }

		private void spread(byte[] light, ArrayDeque<BlockPos> next) {
			while (!next.isEmpty()) {
				BlockPos at = next.poll();
				int here = light[index(at)] - 1;
				if (here <= 0) continue;
				for (Direction way : Direction.values()) {
					BlockPos near = at.relative(way);
					if (!has(near) || light[index(near)] >= here || blocks(hull.getBlockState(near))) continue;
					light[index(near)] = (byte) here;
					next.add(near);
				}
			}
		}

		@Override
		public int getBrightness(LightLayer layer, BlockPos pos) { return !has(pos) ? layer == LightLayer.SKY ? 15 : 0 : (layer == LightLayer.SKY ? sky : block)[index(pos)]; }

		@Override
		public CardinalLighting cardinalLighting() { return CardinalLighting.DEFAULT; }

		@Override
		public LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }

		@Override
		public int getBlockTint(BlockPos pos, ColorResolver color) { return 0xff7a9a4a; }

		@Override
		public BlockEntity getBlockEntity(BlockPos pos) { return null; }

		@Override
		public BlockState getBlockState(BlockPos pos) { return hull.getBlockState(pos); }

		@Override
		public FluidState getFluidState(BlockPos pos) { return hull.getFluidState(pos); }

		@Override
		public int getHeight() { return hull.sizeY; }

		@Override
		public int getMinY() { return 0; }
	}

	// --- Putting it together -----------------------------------------------------------------------------------------

	private static float shown(int sails) { return sails >= Ship.FULL ? 1 : sails == Ship.HALF ? 0.5F : 0; }

	private Picture picture(Ship ship) {
		Hull hull = ship.hull();
		int sails = Math.max(Ship.OARS, ship.sails());
		Picture old = pictures.get(ship);
		if (old != null && old.hull == hull && old.version == hull.version() && old.sails == sails) return old;
		Minecraft client = Minecraft.getInstance();
		ModelBlockRenderer renderer = new ModelBlockRenderer(true, true, client.getBlockColors());
		Scene scene = new Scene(hull);
		Map<ChunkSectionLayer, List<Piece>> pieces = new EnumMap<>(ChunkSectionLayer.class);
		List<Extra> extras = new ArrayList<>();
		List<BlockPos> dry = new ArrayList<>();
		int[] count = new int[1];
		for (int y = 0; y < hull.sizeY; y++) {
			for (int z = 0; z < hull.sizeZ; z++) {
				for (int x = 0; x < hull.sizeX; x++) {
					BlockPos at = new BlockPos(x, y, z);
					if (y == hull.waterline && hull.isDry(x, y, z)) dry.add(at);
					BlockState state = hull.get(x, y, z);
					if (state.isAir() || !hull.isSet(x, y, z, shown(sails))) continue;
					count[0] = 0;
					renderer.tesselateBlock((dx, dy, dz, quad, look) -> {
						count[0]++;
						pieces.computeIfAbsent(quad.materialInfo().layer(), l -> new ArrayList<>()).add(new Piece(move(quad, dx, dy, dz), copy(look)));
					}, x, y, z, scene, at, state, client.getModelManager().getBlockStateModelSet().get(state), state.getSeed(at));
					if (count[0] == 0 && !state.is(net.minecraft.world.level.block.Blocks.BARRIER)) {
						extras.add(new Extra(at, state, LightCoordsUtil.pack(Math.max(scene.getBrightness(LightLayer.BLOCK, at), state.getLightEmission()), scene.getBrightness(LightLayer.SKY, at))));
					}
				}
			}
		}
		Picture made = new Picture(hull, hull.version(), sails, pieces, extras, dry);
		pictures.put(ship, made);
		return made;
	}

	private static Vector3fc move(Vector3fc at, float x, float y, float z) { return new Vector3f(at).add(x, y, z); }

	private static BakedQuad move(BakedQuad q, float x, float y, float z) {
		return new BakedQuad(move(q.position0(), x, y, z), move(q.position1(), x, y, z), move(q.position2(), x, y, z), move(q.position3(), x, y, z),
			q.packedUV0(), q.packedUV1(), q.packedUV2(), q.packedUV3(), q.direction(), q.materialInfo());
	}

	private static QuadInstance copy(QuadInstance from) {
		QuadInstance to = new QuadInstance();
		to.setColor(from.getColor());
		for (int i = 0; i < 4; i++) {
			to.setBrightness(i, from.getBrightness(i));
			to.setLightCoords(i, from.getLightCoords(i));
		}
		return to;
	}

	// --- Each frame --------------------------------------------------------------------------------------------------

	@Override
	public State createRenderState() { return new State(); }

	@Override
	public void extractRenderState(Ship ship, State state, float partialTicks) {
		super.extractRenderState(ship, state, partialTicks);
		state.picture = ship.hull() == null ? null : picture(ship);
		if (state.picture == null) return;
		state.yaw = ship.getYRot(partialTicks);
		BlockPos above = BlockPos.containing(ship.getX(), ship.getY() + ship.hull().waterline + 3, ship.getZ());
		state.sky = ship.level().getBrightness(LightLayer.SKY, above);
		state.block = ship.level().getBrightness(LightLayer.BLOCK, above);
	}

	private static int lit(int light, int sky, int block) {
		return LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), Math.min(block, LightCoordsUtil.sky(light))), Math.min(LightCoordsUtil.sky(light), sky));
	}

	private static void draw(List<Piece> pieces, State state, PoseStack.Pose pose, VertexConsumer buffer) {
		boolean plain = state.sky == 15 && state.block == 0;
		for (Piece piece : pieces) {
			if (plain) {
				buffer.putBakedQuad(pose, piece.quad, piece.look);
				continue;
			}
			QuadInstance look = copy(piece.look);
			for (int i = 0; i < 4; i++) look.setLightCoords(i, lit(look.getLightCoords(i), state.sky, state.block));
			buffer.putBakedQuad(pose, piece.quad, look);
		}
	}

	private static RenderType typeOf(ChunkSectionLayer layer) {
		return switch (layer) {
			case SOLID -> RenderTypes.solidMovingBlock();
			case CUTOUT -> RenderTypes.cutoutMovingBlock();
			case TRANSLUCENT -> RenderTypes.translucentMovingBlock();
		};
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
		if (state.picture == null) return;
		Hull hull = state.picture.hull;
		pose.pushPose();
		pose.rotateDegrees(Axis.YP, -state.yaw);
		pose.translate(-hull.sizeX / 2F, 0, -hull.sizeZ / 2F);
		state.picture.pieces.forEach((layer, pieces) -> nodes.submitCustomGeometry(pose, typeOf(layer), (at, buffer) -> draw(pieces, state, at, buffer)));
		for (Extra extra : state.picture.extras) {
			BlockModelRenderState model = new BlockModelRenderState();
			models.update(model, extra.state, ON_BOARD);
			pose.pushPose();
			pose.translate(extra.at.getX(), extra.at.getY(), extra.at.getZ());
			model.submit(pose, nodes, lit(extra.light, state.sky, state.block), OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		List<BlockPos> dry = state.picture.dry;
		if (!dry.isEmpty()) nodes.order(1).submitCustomGeometry(pose, RenderTypes.waterMask(), (at, buffer) -> {
			for (BlockPos cell : dry) {
				film(at, buffer, cell, WATER + FILM, true);
				film(at, buffer, cell, WATER - FILM, false);
			}
		});
		pose.popPose();
		super.submit(state, pose, nodes, camera);
	}

	/** Hides the sea where the hull keeps it out. */
	private static void film(PoseStack.Pose pose, VertexConsumer buffer, BlockPos cell, float height, boolean up) {
		float x = cell.getX(), y = cell.getY() + height, z = cell.getZ();
		float[][] corners = up ? new float[][] {{0, 0}, {0, 1}, {1, 1}, {1, 0}} : new float[][] {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
		for (float[] corner : corners) buffer.addVertex(pose, x + corner[0], y, z + corner[1]);
	}

	@Override
	protected AABB getBoundingBoxForCulling(Ship ship, float partialTicks) { return ship.reach(); }
}
