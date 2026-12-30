package io.github.gwmandrona.dfworlds.ship;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Somebody who walks about on a ship. Places and speeds are in the ship's own coordinates, so it makes no difference how
 * fast she sails. The numbers are those of a player's walk on land.
 */
public final class DeckBody {
	private static final double GRAVITY = 0.08, DRAG = 0.98, GRIP = 0.546, AIR_GRIP = 0.91, AIR_SPEED = 0.02, JUMP = 0.42, CLIMB = 0.2, GLIDE = 0.15;
	private static final double SPRINT_JUMP = 0.2;

	private final double width, height, step;
	private final boolean opensDoors;
	private Vec3 at;
	private Vec3 speed = Vec3.ZERO;
	private boolean onDeck;

	public DeckBody(Vec3 at, double width, double height, double step, boolean opensDoors) {
		this.at = at;
		this.width = width;
		this.height = height;
		this.step = step;
		this.opensDoors = opensDoors;
	}

	public Vec3 at() { return at; }

	public Vec3 speed() { return speed; }

	public boolean isOnDeck() { return onDeck; }

	public void put(Vec3 at) {
		this.at = at;
		speed = Vec3.ZERO;
	}

	public void push(Vec3 by) { speed = speed.add(by); }

	private AABB box() { return Hull.box(at, width, height); }

	/**
	 * One tick.
	 *
	 * @param wish where to go, at most 1 long
	 * @param pace how fast somebody walks, 0.1 for a player
	 * @param careful does not step over an edge
	 */
	public void step(Hull hull, Vec3 wish, double pace, boolean jump, boolean sprint, boolean careful) {
		boolean ladder = hull.isLadder(at);
		double pull = onDeck ? pace : AIR_SPEED * (sprint ? 1.3 : 1);
		speed = speed.add(wish.x * pull, 0, wish.z * pull);
		if (jump && onDeck) {
			speed = new Vec3(speed.x, JUMP, speed.z);
			if (sprint) speed = speed.add(wish.scale(SPRINT_JUMP));
		}
		if (ladder) {
			speed = new Vec3(Math.clamp(speed.x, -GLIDE, GLIDE), Math.max(speed.y, careful ? 0 : -GLIDE), Math.clamp(speed.z, -GLIDE, GLIDE));
		}
		Vec3 want = careful && onDeck ? keepOn(hull, speed) : speed;
		boolean wasOnDeck = onDeck;
		Vec3 moved = collide(hull, box(), want);
		boolean stopped = Math.abs(moved.x - want.x) > 1e-7 || Math.abs(moved.z - want.z) > 1e-7;
		if (stopped && (wasOnDeck || want.y < 0 && moved.y != want.y)) {
			// Up a step, if that leads further.
			AABB box = box();
			Vec3 up = collide(hull, box, new Vec3(0, step, 0)), over = collide(hull, box.move(up), new Vec3(want.x, 0, want.z));
			Vec3 down = collide(hull, box.move(up).move(over), new Vec3(0, -up.y, 0));
			if (over.horizontalDistanceSqr() > moved.horizontalDistanceSqr() + 1e-7) moved = new Vec3(over.x, up.y + down.y, over.z);
		}
		at = at.add(moved);
		boolean blocked = Math.abs(moved.x - want.x) > 1e-7 || Math.abs(moved.z - want.z) > 1e-7;
		onDeck = want.y < 0 && moved.y > want.y + 1e-7 || wasOnDeck && moved.y > 0 && speed.y <= 0;
		double vy = onDeck || want.y > 0 && moved.y < want.y - 1e-7 ? 0 : speed.y;
		if (ladder && (blocked || jump)) vy = CLIMB;
		else vy -= GRAVITY;
		double grip = wasOnDeck ? GRIP : AIR_GRIP;
		speed = new Vec3(Math.abs(moved.x - want.x) > 1e-7 ? 0 : speed.x * grip, vy * DRAG, Math.abs(moved.z - want.z) > 1e-7 ? 0 : speed.z * grip);
	}

	/** Shortens a step so that it does not lead over an edge. */
	private Vec3 keepOn(Hull hull, Vec3 step) {
		double x = step.x, z = step.z;
		AABB box = box().move(0, -this.step, 0);
		for (int i = 0; i < 20 && x != 0 && hull.fits(box.move(x, 0, 0), !opensDoors); i++) x = Math.abs(x) < 0.05 ? 0 : x - Math.signum(x) * 0.05;
		for (int i = 0; i < 20 && z != 0 && hull.fits(box.move(0, 0, z), !opensDoors); i++) z = Math.abs(z) < 0.05 ? 0 : z - Math.signum(z) * 0.05;
		if (x != 0 && z != 0 && hull.fits(box.move(x, 0, z), !opensDoors)) z = 0;
		return new Vec3(x, step.y, z);
	}

	private Vec3 collide(Hull hull, AABB box, Vec3 way) {
		if (way.lengthSqr() == 0) return way;
		List<VoxelShape> shapes = hull.shapes(box.expandTowards(way), !opensDoors);
		if (shapes.isEmpty()) return way;
		double y = Shapes.collide(Direction.Axis.Y, box, shapes, way.y);
		box = box.move(0, y, 0);
		boolean zFirst = Math.abs(way.x) < Math.abs(way.z);
		double x = 0, z = 0;
		if (zFirst) {
			z = Shapes.collide(Direction.Axis.Z, box, shapes, way.z);
			box = box.move(0, 0, z);
		}
		x = Shapes.collide(Direction.Axis.X, box, shapes, way.x);
		box = box.move(x, 0, 0);
		if (!zFirst) z = Shapes.collide(Direction.Axis.Z, box, shapes, way.z);
		return new Vec3(x, y, z);
	}
}
