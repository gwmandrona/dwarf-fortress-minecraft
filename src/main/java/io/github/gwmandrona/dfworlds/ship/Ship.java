package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A ship: one entity that carries a {@link Hull} of blocks. Whoever is on board rides it, but walks about on the deck as
 * on land, in the ship's own coordinates (see {@link DeckBody}). So nobody slips off, however she turns.
 */
public final class Ship extends Entity {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "ship"));
	public static final EntityType<Ship> TYPE = EntityType.Builder.<Ship>of(Ship::new, MobCategory.MISC).sized(1, 1).fireImmune()
		.clientTrackingRange(16).updateInterval(1).noSummon().build(KEY);

	private static final EntityDataAccessor<Integer> SAILS = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> HELMSMAN = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> SIDE = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WIND = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> STRENGTH = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> SOUND = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<String> NAME = SynchedEntityData.defineId(Ship.class, EntityDataSerializers.STRING);

	/** What the helmsman can ask for. */
	public static final int BACK = -1, STOP = 0, OARS = 1, HALF = 2, FULL = 3;
	private static final double OAR_SPEED = 0.09, BACK_SPEED = 0.06, GATHER = 0.004, SLOW = 0.009;
	/** Running aground this fast hurts the hull. */
	private static final double HARD = 0.2;
	private static final float AGROUND = 40, MEND = 8;
	private static final int SHARE_TICKS = 2, SHARE_ALL_TICKS = 40, COME_ALONG_TICKS = 20;
	private static final int REBOARD = 10, SINK_TICKS = 160;
	private static final double REACH = 6, PARTY_REACH = 14;
	private static final double WALK = 0.09;

	/** Who plays this game walks by their own keys. Set by the client. */
	public static BiConsumer<Ship, Player> walker = (ship, player) -> {};

	/** Somebody or something on board. */
	static final class Rider {
		final DeckBody body;
		private Vec3 goal;
		private int steps;
		private float yaw = Float.NaN;
		private double highest;
		private Vec3 shared = Vec3.ZERO;
		/** Where they stand when nothing happens, or null to stay anywhere. */
		Vec3 post;
		/** Whom they came with, or null. */
		UUID with;
		private List<Vec3> path = List.of();
		private int think, rest;
		private Vec3 before;
		private float stride;

		Rider(DeckBody body) {
			this.body = body;
			goal = body.at();
			highest = goal.y;
		}
	}

	/** Steers a ship that no player owns. */
	interface Captain {
		void tick(Ship ship, ServerLevel level);

		/** Something hit her. */
		default void harmed(Ship ship, @Nullable Entity by) {}

		/** True if nobody else may touch the cargo. */
		default boolean guards(Ship ship) { return DeckWork.crewStands(ship); }

		/** The ship goes down. */
		void lost(Ship ship, @Nullable Entity by);
	}

	private @Nullable Hull hull;
	private final Map<Entity, Rider> riders = new HashMap<>();
	private final Map<UUID, Integer> left = new HashMap<>();
	private @Nullable UUID owner;
	private double fullSpeed = 0.4, speed, rudder;
	private Input keys = Input.EMPTY;
	/** Ballistas that are being wound up, and when that is done. */
	private final Map<BlockPos, Integer> winding = new HashMap<>();
	private int overlap = -1, sinking, asked, warned;
	private @Nullable Captain captain;
	/** Steered along a known course, close to the ground. */
	private boolean pilot;
	/** The last tick in which she followed a course. */
	private int following = -1;
	/** Rudder from -1 to 1, as a captain sets it. */
	private double order;

	private Ship(EntityType<Ship> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	static void init() { Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE); }

	/**
	 * A new ship, not yet in the world.
	 *
	 * @param y of the lowest blocks of the hull
	 */
	static Ship create(Level level, Hull hull, double x, double y, double z, float yaw, float strength, double fullSpeed) {
		Ship ship = new Ship(TYPE, level);
		ship.hull = hull;
		ship.fullSpeed = fullSpeed;
		ship.entityData.set(SOUND, strength);
		ship.entityData.set(STRENGTH, strength);
		ship.setPos(x, y, z);
		ship.setYRot(yaw);
		ship.setOldPosAndRot();
		return ship;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		data.define(SAILS, 0).define(HELMSMAN, -1).define(SIDE, 0).define(SPEED, 0F).define(WIND, 1F).define(STRENGTH, 1F).define(SOUND, 1F).define(NAME, "");
	}

	// --- What is known about her -------------------------------------------------------------------------------------

	public @Nullable Hull hull() { return hull; }

	void setHull(Hull hull) { this.hull = hull; }

	public int sails() { return entityData.get(SAILS); }

	void setSails(int sails) { entityData.set(SAILS, Math.clamp(sails, BACK, FULL)); }

	/** Blocks a tick, below 0 when she goes backwards. */
	public float speed() { return entityData.get(SPEED); }

	public float wind() { return entityData.get(WIND); }

	public float strength() { return entityData.get(STRENGTH); }

	/** The strength of the whole hull. */
	public float soundness() { return entityData.get(SOUND); }

	public String title() { return entityData.get(NAME); }

	void setTitle(String name) { entityData.set(NAME, name); }

	public boolean isSteeredBy(Entity entity) { return entityData.get(HELMSMAN) == entity.getId(); }

	public boolean isPirate() { return entityData.get(SIDE) == 2; }

	void setCaptain(@Nullable Captain captain, boolean pirate) {
		this.captain = captain;
		entityData.set(SIDE, captain == null ? 0 : pirate ? 2 : 1);
	}

	@Nullable Captain captain() { return captain; }

	void order(int sails, double rudder) {
		setSails(sails);
		order = Math.clamp(rudder, -1, 1);
	}

	@Nullable UUID owner() { return owner; }

	void setOwner(@Nullable UUID owner) { this.owner = owner; }

	double fullSpeed() { return fullSpeed; }

	boolean isSinking() { return sinking > 0; }

	Map<Entity, Rider> riders() { return riders; }

	// --- Between her own coordinates and those of the world ------------------------------------------------------------

	private static Vec3 turn(Vec3 v, double yaw) {
		double a = Math.toRadians(yaw), sin = Math.sin(a), cos = Math.cos(a);
		return new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos);
	}

	private static Vec3 toWorld(Hull hull, Vec3 local, Vec3 at, double yaw) { return turn(local.subtract(hull.sizeX / 2.0, 0, hull.sizeZ / 2.0), yaw).add(at); }

	public Vec3 toWorld(Vec3 local) { return hull == null ? position() : toWorld(hull, local, position(), getYRot()); }

	public Vec3 toLocal(Vec3 world) { return hull == null ? Vec3.ZERO : turn(world.subtract(position()), -getYRot()).add(hull.sizeX / 2.0, 0, hull.sizeZ / 2.0); }

	/** Turns a direction, without moving it. */
	public Vec3 inward(Vec3 way) { return turn(way, -getYRot()); }

	public Vec3 outward(Vec3 way) { return turn(way, getYRot()); }

	/** Everything she could touch, whichever way she points. */
	public AABB reach() {
		if (hull == null) return getBoundingBox();
		double half = Math.hypot(hull.sizeX, hull.sizeZ) / 2;
		return new AABB(getX() - half, getY(), getZ() - half, getX() + half, getY() + hull.sizeY, getZ() + half);
	}

	/** All ships that this box may touch. */
	public static List<Ship> near(Level level, AABB box) { return level.getEntities(TYPE, box.inflate(48, 64, 48), ship -> ship.hull != null && ship.reach().intersects(box)); }

	public static @Nullable Ship under(Entity entity) { return entity.getVehicle() instanceof Ship ship ? ship : null; }

	// --- Each tick ---------------------------------------------------------------------------------------------------

	@Override
	protected InterpolationHandler createInterpolationHandler() { return LinearInterpolationHandler.create(this, 3); }

	@Override
	public void tick() {
		if (level().isClientSide()) {
			getInterpolation().interpolate();
			if (hull == null) {
				if (asked++ % 20 == 0) level().sendPacketToServer(ShipPayloads.packet(new ShipPayloads.Ask(getId())));
				return;
			}
			riders.keySet().removeIf(entity -> entity.getVehicle() != this);
			for (Entity entity : getPassengers()) {
				if (entity instanceof Player player && player.isLocalPlayer()) walker.accept(this, player);
				else glide(riders.get(entity));
			}
			stride();
			splash();
			return;
		}
		if (!(level() instanceof ServerLevel level)) return;
		if (hull == null) {
			discard();
			return;
		}
		riders.keySet().removeIf(entity -> entity.getVehicle() != this);
		left.values().removeIf(until -> tickCount >= until);
		if (sinking > 0) {
			sink(level);
			return;
		}
		if (captain != null) captain.tick(this, level);
		if (isRemoved()) return;
		steer(level);
		sail(level);
		welcome(level);
		for (Entity entity : List.copyOf(getPassengers())) {
			Rider rider = rider(entity);
			if (entity instanceof Mob mob) work(level, mob, rider);
			else if (!(entity instanceof Player)) rider.body.step(hull, Vec3.ZERO, 0, false, false, false);
		}
		stopArrows(level);
		winding.entrySet().removeIf(entry -> tickCount >= entry.getValue() && wind(level, entry.getKey()));
		stride();
		if (tickCount % SHARE_TICKS == 0) share(level, tickCount % SHARE_ALL_TICKS == 0);
		if (tickCount % COME_ALONG_TICKS == 0) comeAlong(level);
		if (owner != null && tickCount % 100 == 0) Fleet.of(level).note(this);
	}

	private void stride() {
		for (Rider rider : riders.values()) {
			Vec3 now = rider.body.at();
			rider.stride = rider.before == null ? 0 : (float) flat(now, rider.before);
			rider.before = now;
		}
	}

	/** How far somebody walked on board in the last tick. Their legs move by this, and not by how fast the ship sails. */
	public float strideOf(Entity entity) {
		Rider rider = riders.get(entity);
		return rider == null ? 0 : rider.stride;
	}

	private static void glide(@Nullable Rider rider) {
		if (rider == null || rider.steps <= 0) return;
		rider.body.put(rider.body.at().lerp(rider.goal, 1.0 / rider.steps--));
	}

	private void splash() {
		float speed = Math.abs(speed());
		if (speed < 0.08) return;
		double line = hull.waterline + 0.95;
		for (int i = 0; i < 6; i++) {
			int side = random.nextBoolean() ? 1 : -1;
			double along = random.nextDouble();
			Vec3 at = toWorld(new Vec3(hull.sizeX / 2.0 + side * (hull.sizeX / 2.0 - 0.3) * Math.min(1, 0.3 + (1 - along) * 2), line, hull.sizeZ * along * 0.9));
			Vec3 way = outward(new Vec3(side * 0.12, 0, 0));
			level().addParticle(ParticleTypes.SPLASH, at.x, at.y, at.z, way.x, 0.1, way.z);
			if (i < 2 && speed > 0.2) level().addParticle(ParticleTypes.BUBBLE_POP, at.x, at.y + 0.1, at.z, way.x * 0.3, 0.02, way.z * 0.3);
		}
	}

	// --- Sailing -----------------------------------------------------------------------------------------------------

	/** The wind changes slowly and is the same everywhere. */
	static float windAt(long time) { return (float) (1 + 0.13 * Math.sin(time / 2900.0) + 0.09 * Math.sin(time / 1130.0 + 2)); }

	private void steer(ServerLevel level) {
		if (!(level.getEntity(entityData.get(HELMSMAN)) instanceof ServerPlayer player) || player.getVehicle() != this) {
			entityData.set(HELMSMAN, -1);
			keys = Input.EMPTY;
			if (captain == null) order = 0;
			// Nobody lets a ship sail on alone.
			if (captain == null && sails() != STOP) setSails(STOP);
			return;
		}
		Input now = player.getLastClientInput();
		if (now.jump() || now.shift()) {
			leaveHelm(player);
			return;
		}
		int before = sails();
		if (now.forward() && !keys.forward()) setSails(before + 1);
		if (now.backward() && !keys.backward()) setSails(before - 1);
		if (sails() != before) {
			boolean oars = Math.max(sails(), before) <= OARS;
			level.playSound(null, player.blockPosition(), oars ? SoundEvents.BOAT_PADDLE_WATER : sound("block.wool.place"), SoundSource.NEUTRAL, 1.2F, 0.7F);
		}
		keys = now;
		order = (now.right() ? 1 : 0) - (now.left() ? 1 : 0);
	}

	private void leaveHelm(ServerPlayer player) {
		entityData.set(HELMSMAN, -1);
		player.sendOverlayMessage(Component.literal("You let go of the helm."));
	}

	private double wanted() {
		return switch (sails()) {
			case BACK -> -BACK_SPEED;
			case OARS -> OAR_SPEED;
			case HALF -> Math.max(OAR_SPEED * 1.2, fullSpeed * 0.55 * wind());
			case FULL -> Math.max(OAR_SPEED * 1.3, fullSpeed * wind());
			default -> 0;
		};
	}

	private void sail(ServerLevel level) {
		if (tickCount % 40 == 0) entityData.set(WIND, windAt(level.getGameTime()));
		if (following == tickCount) return;
		double want = wanted();
		speed += Math.clamp(want - speed, -SLOW, GATHER);
		if (want == 0 && Math.abs(speed) < GATHER) speed = 0;
		rudder += Math.clamp(order - rudder, -0.08, 0.08);
		double turning = rudder * Math.clamp(26.0 / hull.sizeZ, 0.45, 1.6) * (0.35 + 0.65 * Math.min(1, Math.abs(speed) / 0.3));
		if (Math.abs(turning) < 0.01) turning = 0;
		if (speed != 0 || turning != 0) {
			float yaw = Mth.wrapDegrees(getYRot() + (float) turning);
			Vec3 to = position().add(turn(new Vec3(0, 0, speed), yaw));
			if (overlap < 0) overlap = blocked(level, position(), getYRot());
			if (!tryMove(level, to, yaw)) {
				double hit = Math.abs(speed);
				if (!tryMove(level, position(), yaw)) tryMove(level, to, getYRot());
				speed = Math.clamp(speed, -0.03, 0.03);
				if (hit > HARD) {
					level.playSound(null, getX(), getY() + hull.waterline, getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.NEUTRAL, 1.5F, 0.6F);
					harm(level, (float) (hit * AGROUND), null);
				}
				if (tickCount > warned && level.getEntity(entityData.get(HELMSMAN)) instanceof ServerPlayer player) {
					warned = tickCount + 60;
					player.sendOverlayMessage(Component.literal("Something is in the way. Press S to back off."));
				}
			}
		}
		if (Math.abs(entityData.get(SPEED) - speed) > 0.004 || speed == 0) entityData.set(SPEED, (float) speed);
		if (tickCount % 130 == 0 && Math.abs(speed) > 0.1) level.playSound(null, getX(), getY() + hull.waterline + 2, getZ(), sound("block.ladder.step"), SoundSource.AMBIENT, 0.9F, 0.5F);
	}

	/** Follows a course that somebody worked out before. False if something is in the way. */
	boolean follow(ServerLevel level, Vec3 to, float yaw, boolean force) {
		if (overlap < 0) overlap = blocked(level, position(), getYRot());
		double way = to.subtract(position()).horizontalDistance();
		if (!force && !tryMove(level, to, yaw)) {
			speed = 0;
			entityData.set(SPEED, 0F);
			return false;
		}
		if (force) {
			setPos(to);
			setYRot(yaw);
			overlap = -1;
		}
		speed = way;
		if (Math.abs(entityData.get(SPEED) - speed) > 0.01) entityData.set(SPEED, (float) speed);
		following = tickCount;
		return true;
	}

	/** Ropes pull her sideways and turn her, as far as there is room. */
	void haul(ServerLevel level, Vec3 step, float turn) {
		if (overlap < 0) overlap = blocked(level, position(), getYRot());
		tryMove(level, position(), Mth.wrapDegrees(getYRot() + turn));
		tryMove(level, position().add(step), getYRot());
	}

	private boolean tryMove(ServerLevel level, Vec3 to, float yaw) {
		int then = blocked(level, to, yaw);
		if (then > overlap) return false;
		overlap = then;
		setPos(to);
		setYRot(yaw);
		return true;
	}

	/** How many blocks of the hull are inside something else. */
	private int blocked(ServerLevel level, Vec3 to, float yaw) {
		int count = 0;
		AABB there = reach().move(to.subtract(position()));
		List<Ship> others = near(level, there).stream().filter(ship -> ship != this).toList();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (BlockPos cell : hull.skin()) {
			Vec3 at = toWorld(hull, Vec3.atCenterOf(cell), to, yaw);
			pos.set(at.x, at.y, at.z);
			if (!level.isLoaded(pos)) return Integer.MAX_VALUE;
			// Traders know the channels, so sand banks and reefs do not stop them.
			BlockState state = pilot && pos.getY() < Shipwright.SEA ? Blocks.AIR.defaultBlockState() : level.getBlockState(pos);
			if (!state.isAir() && !(pilot && state.is(BlockTags.CORAL_BLOCKS)) && !state.getCollisionShape(level, pos).isEmpty()) {
				if (state.is(Blocks.ICE) || state.is(Blocks.FROSTED_ICE)) level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
				else if (state.is(Blocks.LILY_PAD) || state.is(Blocks.SEA_PICKLE)) level.destroyBlock(pos, true);
				else count++;
			}
			for (Ship other : others) {
				BlockPos in = BlockPos.containing(other.toLocal(at));
				if (!other.hull.getBlockState(in).isAir()) count++;
			}
		}
		return count;
	}

	void setPilot() { pilot = true; }

	/** Nobody steers her any more, and she is like any other ship. */
	void release() {
		setCaptain(null, false);
		pilot = false;
		overlap = -1;
	}

	/** Whether she could lie here. */
	boolean isFree(ServerLevel level) { return blocked(level, position(), getYRot()) == 0; }

	// --- On board ----------------------------------------------------------------------------------------------------

	Rider rider(Entity entity) {
		return riders.computeIfAbsent(entity, e -> {
			Vec3 helm = helmSpot(), at = hull == null ? null : hull.nearestStand(helm);
			return new Rider(bodyOf(e, at == null ? helm : at));
		});
	}

	/** Where the helmsman stands. */
	Vec3 helmSpot() {
		if (hull == null) return Vec3.ZERO;
		BlockPos helm = hull.find(ShipBlocks.HELM);
		return helm == null ? new Vec3(hull.sizeX / 2.0, hull.waterline + 2, hull.sizeZ / 2.0) : Vec3.atBottomCenterOf(helm.relative(hull.getBlockState(helm).getValue(HelmBlock.FACING).getOpposite()));
	}

	private static DeckBody bodyOf(Entity entity, Vec3 at) {
		boolean person = entity instanceof Player;
		return new DeckBody(at, Math.min(0.6, entity.getBbWidth()), Math.min(1.8, entity.getBbHeight()), person ? 0.6 : 1.05, !person);
	}

	/** Takes somebody on board. @param at in the ship's coordinates */
	boolean board(Entity entity, Vec3 at) {
		if (isSinking() || hull == null) return false;
		riders.put(entity, new Rider(bodyOf(entity, at)));
		if (!entity.startRiding(this, true, false)) {
			riders.remove(entity);
			return false;
		}
		if (entity instanceof ServerPlayer player) ServerPlayNetworking.send(player, new ShipPayloads.Place(getId(), at));
		share((ServerLevel) level(), true);
		return true;
	}

	/** The place of the player who plays this game, on the client. */
	public DeckBody bodyOf(Player player) { return rider(player).body; }

	void placed(Player player, Vec3 at) { rider(player).body.put(at); }

	void moved(Entity entity, Vec3 to) {
		Rider rider = riders.get(entity);
		if (rider == null) {
			riders.put(entity, new Rider(bodyOf(entity, to)));
			return;
		}
		rider.goal = to;
		rider.steps = 3;
	}

	/** A player says where they walked. */
	void walked(ServerPlayer player, Vec3 to, boolean onDeck) {
		Rider rider = rider(player);
		// Somebody far from where they were has a bad connection, or cheats.
		if (!Double.isFinite(to.lengthSqr()) || to.distanceTo(rider.body.at()) > 8) {
			ServerPlayNetworking.send(player, new ShipPayloads.Place(getId(), rider.body.at()));
			return;
		}
		rider.body.put(to);
		if (onDeck || hull.isLadder(to)) {
			double fell = rider.highest - to.y;
			rider.highest = to.y;
			if (fell > 3 && !player.getAbilities().mayfly) player.causeFallDamage(fell, 1, damageSources().fall());
		} else {
			rider.highest = Math.max(rider.highest, to.y);
		}
	}

	/** A player goes over the side. */
	void leave(ServerPlayer player, Vec3 speed) {
		if (player.getVehicle() != this || !Double.isFinite(speed.lengthSqr())) return;
		left.put(player.getUUID(), tickCount + REBOARD);
		player.stopRiding();
		Vec3 out = outward(speed).add(turn(new Vec3(0, 0, this.speed), getYRot()));
		if (out.length() > 3) out = out.normalize().scale(3);
		player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), out));
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		if (hull == null) {
			move.accept(passenger, getX(), getY() + 6, getZ());
			return;
		}
		Rider rider = rider(passenger);
		Vec3 at = toWorld(rider.body.at());
		move.accept(passenger, at.x, at.y, at.z);
		boolean mine = level().isClientSide() ? passenger instanceof Player player && player.isLocalPlayer() : !(passenger instanceof Player);
		if (mine && !Float.isNaN(rider.yaw)) {
			float turned = Mth.wrapDegrees(getYRot() - rider.yaw);
			if (turned != 0) {
				passenger.setYRot(passenger.getYRot() + turned);
				passenger.setYHeadRot(passenger.getYHeadRot() + turned);
				if (passenger instanceof LivingEntity living) living.yBodyRot += turned;
			}
		}
		rider.yaw = getYRot();
		passenger.setDeltaMovement(Vec3.ZERO);
		passenger.setOnGround(rider.body.isOnDeck());
	}

	/** Players who come over a deck, or swim against the hull, are on board. */
	private void welcome(ServerLevel level) {
		AABB reach = reach();
		for (ServerPlayer player : level.players()) {
			if (player.isPassenger() || player.isSpectator() || !player.isAlive() || player.getAbilities().flying || player.isFallFlying() || left.containsKey(player.getUUID())) continue;
			if (!reach.contains(player.position())) continue;
			Vec3 at = toLocal(player.position()), deck = hull.deckUnder(at, 0.4 + Math.max(0, -player.getKnownMovement().y));
			if (deck == null) {
				BlockPos cell = BlockPos.containing(at);
				if (cell.getY() > hull.waterline || !hull.isDry(cell.getX(), cell.getY(), cell.getZ())) continue;
				deck = hull.nearestStand(at.with(net.minecraft.core.Direction.Axis.Y, hull.waterline + 2));
			}
			if (deck != null) board(player, deck);
		}
		if (tickCount % 5 != 0) return;
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, reach, item -> !item.isPassenger())) {
			Vec3 at = toLocal(item.position()), deck = hull.deckUnder(at, 1.5);
			if (deck != null) board(item, deck);
		}
	}

	/** Companions and pets go where their friend goes. */
	private void comeAlong(ServerLevel level) {
		for (Map.Entry<Entity, Rider> entry : List.copyOf(riders.entrySet())) {
			UUID with = entry.getValue().with;
			if (with == null || !(level.getPlayerByUUID(with) instanceof ServerPlayer friend) || friend.getVehicle() == this) continue;
			if (!friend.onGround() || Math.abs(speed) > 0.05 || friend.distanceTo(entry.getKey()) > 40) continue;
			entry.getKey().stopRiding();
			entry.getKey().snapTo(friend.position());
		}
		if (Math.abs(speed) > 0.12) return;
		for (Entity entity : List.copyOf(getPassengers())) {
			if (!(entity instanceof ServerPlayer player)) continue;
			for (Mob mob : Party.of(player, reach().inflate(PARTY_REACH))) {
				Vec3 at = nearFree(rider(player).body.at());
				if (at != null && board(mob, at)) rider(mob).with = player.getUUID();
			}
		}
	}

	private @Nullable Vec3 nearFree(Vec3 at) {
		return hull.stands().stream().filter(s -> s.distanceTo(at) > 1 && riders.values().stream().noneMatch(r -> r.body.at().distanceTo(s) < 0.8))
			.min(java.util.Comparator.comparingDouble(s -> s.distanceToSqr(at))).orElse(null);
	}

	/** One tick of somebody who is no player: they fight, follow or stand at their post. */
	private void work(ServerLevel level, Mob mob, Rider rider) {
		Vec3 at = rider.body.at(), goal = null;
		Vec3 blow = mob.getDeltaMovement();
		if (mob.isAlive() && blow.horizontalDistanceSqr() > 0.01) rider.body.push(inward(blow).multiply(0.6, 0.4, 0.6));
		if (rider.rest > 0) rider.rest--;
		LivingEntity target = mob.getTarget();
		double near = 1;
		if (target != null && target.isAlive() && target.getVehicle() == this) {
			goal = rider(target).body.at();
			near = 1.4;
			if (at.distanceTo(goal) < 2 && rider.rest == 0) {
				rider.rest = 20;
				mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
				if (mob.doHurtTarget(level, target) && target instanceof ServerPlayer player) {
					player.connection.send(new ClientboundSetEntityMotionPacket(player.getId(), player.position().subtract(mob.position()).multiply(1, 0, 1).normalize().scale(0.35).add(0, 0.25, 0)));
				}
			}
		} else if (rider.with != null && level.getPlayerByUUID(rider.with) instanceof ServerPlayer friend && friend.getVehicle() == this) {
			goal = rider(friend).body.at();
			near = 3.5;
		} else if (rider.post != null) {
			goal = rider.post;
			near = 0.4;
		}
		Vec3 wish = Vec3.ZERO;
		if (goal != null && at.distanceTo(goal) > near) {
			if (--rider.think <= 0) {
				rider.think = 15;
				rider.path = DeckPath.find(hull, at, goal);
			}
			while (!rider.path.isEmpty() && flat(rider.path.getFirst(), at) < 0.35) rider.path = rider.path.subList(1, rider.path.size());
			Vec3 next = rider.path.isEmpty() ? null : rider.path.getFirst();
			if (next != null) wish = next.subtract(at).multiply(1, 0, 1).normalize();
		}
		rider.body.step(hull, wish, WALK, false, false, true);
		Vec3 look = wish.lengthSqr() > 0 ? wish : target != null && goal != null ? goal.subtract(at) : null;
		if (look != null) {
			float yaw = (float) Math.toDegrees(Math.atan2(-outward(look).x, outward(look).z));
			mob.setYRot(yaw);
			mob.setYHeadRot(yaw);
			mob.yBodyRot = yaw;
		}
	}

	private static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }

	/** Tells everyone who sees her where the people on board stand. */
	private void share(ServerLevel level, boolean all) {
		List<ShipPayloads.Spot> spots = new ArrayList<>();
		riders.forEach((entity, rider) -> {
			if (!all && rider.shared.distanceToSqr(rider.body.at()) < 1e-4) return;
			rider.shared = rider.body.at();
			spots.add(new ShipPayloads.Spot(entity.getId(), rider.shared));
		});
		if (!spots.isEmpty()) tell(new ShipPayloads.Spots(getId(), spots));
	}

	private void tell(CustomPacketPayload payload) {
		for (ServerPlayer player : PlayerLookup.tracking(this)) ServerPlayNetworking.send(player, payload);
	}

	/** Changes one block, and shows it to everyone. */
	void change(BlockPos cell, BlockState state) {
		hull.set(cell, state);
		overlap = -1;
		tell(new ShipPayloads.Change(getId(), cell, state));
	}

	/** A ballista has shot, and somebody winds it up again. */
	void unwind(BlockPos cell) {
		change(cell, hull.getBlockState(cell).setValue(BallistaBlock.WOUND, false));
		winding.put(cell, tickCount + BallistaBlock.WIND_TICKS);
	}

	private boolean wind(ServerLevel level, BlockPos cell) {
		BlockState state = hull.getBlockState(cell);
		if (state.is(ShipBlocks.BALLISTA)) change(cell, state.setValue(BallistaBlock.WOUND, true));
		return true;
	}

	// --- Using what is on board --------------------------------------------------------------------------------------

	/** A player uses one of her blocks. */
	void use(ServerPlayer player, BlockPos cell, net.minecraft.world.InteractionHand hand) {
		if (hull == null || isSinking() || !player.isAlive() || player.isSpectator()) return;
		Vec3 at = toWorld(Vec3.atCenterOf(cell));
		if (player.getEyePosition().distanceTo(at) > REACH + 1) return;
		if (player.getVehicle() != this) {
			Vec3 stand = hull.nearestStand(Vec3.atBottomCenterOf(cell.above()));
			if (stand == null) return;
			if (player.isPassenger()) player.stopRiding();
			left.remove(player.getUUID());
			board(player, stand);
			return;
		}
		DeckWork.use(this, (ServerLevel) level(), player, cell, hull.getBlockState(cell), player.getItemInHand(hand));
	}

	/** Puts a player at the helm. */
	void takeHelm(ServerPlayer player) {
		if (isSteeredBy(player)) {
			leaveHelm(player);
			return;
		}
		Vec3 spot = hull.nearestStand(helmSpot());
		if (spot != null) {
			rider(player).body.put(spot);
			ServerPlayNetworking.send(player, new ShipPayloads.Place(getId(), spot));
		}
		keys = player.getLastClientInput();
		entityData.set(HELMSMAN, player.getId());
		Progress.did(player, Milestone.SAILED);
		player.sendOverlayMessage(Component.literal("W and S: sails.  A and D: rudder.  Jump: let go of the helm."));
	}

	boolean isHelmFree() { return entityData.get(HELMSMAN) == -1; }

	// --- Harm --------------------------------------------------------------------------------------------------------

	private void stopArrows(ServerLevel level) {
		for (Projectile projectile : level.getEntitiesOfClass(Projectile.class, reach().inflate(4), p -> !p.isRemoved())) {
			Entity shooter = projectile.getOwner();
			if (projectile.isPassenger() || shooter != null && shooter.getVehicle() == this) continue;
			Vec3 now = projectile.position(), before = new Vec3(projectile.xo, projectile.yo, projectile.zo);
			BlockHitResult hit = hull.clip(toLocal(before), toLocal(now), false);
			if (hit == null || hull.isSail(hit.getBlockPos().getX(), hit.getBlockPos().getY(), hit.getBlockPos().getZ())) continue;
			boolean bolt = projectile instanceof Bolt;
			Vec3 at = toWorld(hit.getLocation());
			level.playSound(null, at.x, at.y, at.z, bolt ? SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR : SoundEvents.ARROW_HIT, SoundSource.NEUTRAL, bolt ? 1.5F : 1, bolt ? 0.7F : 1);
			if (bolt) {
				level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, hull.getBlockState(hit.getBlockPos())), at.x, at.y, at.z, 30, 0.4, 0.4, 0.4, 0.1);
				harm(level, Bolt.HULL_DAMAGE, shooter);
			}
			projectile.discard();
		}
	}

	/** @param by whoever did it, or null */
	void harm(ServerLevel level, float amount, @Nullable Entity by) {
		if (isSinking()) return;
		if (captain != null) captain.harmed(this, by);
		float left = strength() - amount;
		entityData.set(STRENGTH, Math.max(0, left));
		if (left > 0) return;
		sinking = 1;
		speed = 0;
		entityData.set(SPEED, 0F);
		level.playSound(null, getX(), getY() + hull.waterline, getZ(), SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.NEUTRAL, 4, 0.5F);
		for (Entity entity : getPassengers()) {
			if (entity instanceof ServerPlayer player) player.sendSystemMessage(Component.literal(title() + " is going down!").withStyle(net.minecraft.ChatFormatting.RED));
		}
		if (captain != null) captain.lost(this, by);
		if (owner != null) Fleet.of(level).remove(getUUID());
	}

	/** Repairs a part of the hull. False if she is whole. */
	boolean mend() {
		if (strength() >= soundness()) return false;
		entityData.set(STRENGTH, Math.min(soundness(), strength() + MEND));
		return true;
	}

	private void sink(ServerLevel level) {
		sinking++;
		setPos(getX(), getY() - 0.05, getZ());
		if (sinking % 4 == 0) {
			Vec3 at = toWorld(new Vec3(random.nextDouble() * hull.sizeX, hull.waterline, random.nextDouble() * hull.sizeZ));
			level.sendParticles(ParticleTypes.SPLASH, at.x, at.y, at.z, 12, 1, 0.5, 1, 0.1);
		}
		if (sinking == SINK_TICKS / 4) {
			double top = getY() + sinking * 0.05 + hull.waterline + 1.2;
			for (Container hold : hull.holds()) {
				for (int i = 0; i < hold.getContainerSize(); i++) {
					ItemStack stack = hold.removeItemNoUpdate(i);
					if (stack.isEmpty()) continue;
					Vec3 at = toWorld(new Vec3(random.nextDouble() * hull.sizeX, 0, random.nextDouble() * hull.sizeZ));
					level.addFreshEntity(new ItemEntity(level, at.x, top, at.z, stack));
				}
			}
			ejectPassengers();
		}
		if (sinking >= SINK_TICKS) discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (!source.is(DamageTypeTags.IS_EXPLOSION) || hull == null) return false;
		harm(level, amount, source.getEntity());
		return true;
	}

	/** After she was built or rebuilt. */
	void refit(float strength, double fullSpeed) {
		entityData.set(SOUND, strength);
		entityData.set(STRENGTH, strength);
		this.fullSpeed = fullSpeed;
	}

	// --- What Minecraft wants to know --------------------------------------------------------------------------------

	@Override
	protected boolean canAddPassenger(Entity passenger) { return true; }

	/** Or she would be saved with the player and go away with them. */
	@Override
	public boolean hasExactlyOnePlayerPassenger() { return false; }

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) { return passenger.position(); }

	/** The sea around the hold makes nobody wet. */
	@Override
	protected @Nullable AABB modifyPassengerFluidInteractionBox(AABB box) { return null; }

	@Override
	public boolean dismountsUnderwater() { return false; }

	@Override
	public boolean canUsePortal(boolean ignorePassenger) { return false; }

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) { return distance < 320 * 320; }

	@Override
	public boolean shouldBeSaved() { return captain == null && super.shouldBeSaved(); }

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		if (hull == null) return;
		hull.save(output.child("hull"));
		output.putString("title", title());
		output.putFloat("strength", strength());
		output.putFloat("soundness", soundness());
		output.putDouble("full_speed", fullSpeed);
		output.storeNullable("owner", UUIDUtil.CODEC, owner);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		input.child("hull").ifPresent(saved -> hull = Hull.load(saved));
		setTitle(input.getStringOr("title", ""));
		entityData.set(SOUND, input.getFloatOr("soundness", 100));
		entityData.set(STRENGTH, input.getFloatOr("strength", 100));
		fullSpeed = input.getDoubleOr("full_speed", 0.4);
		owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
	}

	static net.minecraft.sounds.SoundEvent sound(String name) { return net.minecraft.sounds.SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(name)); }

	/** What the hull is mended with. */
	static boolean isPlank(ItemStack stack) { return stack.is(net.minecraft.tags.ItemTags.PLANKS); }
}
