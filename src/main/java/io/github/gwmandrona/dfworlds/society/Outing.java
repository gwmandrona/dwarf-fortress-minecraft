package io.github.gwmandrona.dfworlds.society;

import java.util.function.Predicate;
import net.minecraft.world.phys.Vec3;

/** Where someone is headed, and what for. With neither a need nor a pastime, it is a talk. */
final class Outing {
	final Need need;
	final Pastime pastime;
	Vec3 spot;
	/** What they look at once there. */
	final Vec3 focus;
	/** The room it is in, and the place in front of its door. Null in the open. */
	final Predicate<Vec3> room;
	final Vec3 door;
	final int stay;
	/** Game time by which they have to be there. */
	final long giveUp;
	/** Game time at which they arrived, or -1. */
	long since = -1;
	/** True once they have come in by the door, also while they climb over a chair. */
	boolean entered;
	/** Ticks since then without getting to their spot. */
	int searched;
	float speed = Routines.SPEED;
	/** The bed they are going to sleep in, or null. */
	net.minecraft.core.BlockPos bed;
	/** What they look at right now, or null for the focus. */
	Vec3 glance;

	Outing(Need need, Vec3 spot, Vec3 focus, int stay, long giveUp) { this(need, null, spot, focus, null, null, stay, giveUp); }

	Outing(Need need, Vec3 spot, Vec3 focus, Predicate<Vec3> room, Vec3 door, int stay, long giveUp) { this(need, null, spot, focus, room, door, stay, giveUp); }

	Outing(Need need, Pastime pastime, Vec3 spot, Vec3 focus, Predicate<Vec3> room, Vec3 door, int stay, long giveUp) {
		this.need = need;
		this.pastime = pastime;
		this.spot = spot;
		this.focus = focus;
		this.room = room;
		this.door = door;
		this.stay = stay;
		this.giveUp = giveUp;
	}

	boolean isTalk() { return need == null && pastime == null; }
}
