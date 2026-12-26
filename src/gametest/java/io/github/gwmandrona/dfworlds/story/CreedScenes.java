package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.faith.Creed;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.faith.Temples;
import io.github.gwmandrona.dfworlds.living.Calling;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Routines;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Brings prophets and cults to towns of the sample world, for the test in the real client. */
public final class CreedScenes {
	/** Ashenlantern and Goldendagger. A beast lives close to the second. */
	public static final int TOWN = 5, FEARFUL = 7;

	private CreedScenes() {}

	private static LivingWorld living(ServerPlayer player) { return StoryModule.livingOf(player.level()).orElseThrow(); }
	private static BlockPos middle(ServerPlayer player, int town) { return Spoils.ground(living(player).story(), living(player).story().place(town).orElseThrow(), 0, 0); }

	private static void fly(ServerPlayer player, Vec3 at, Vec3 to) {
		Vec3 way = to.subtract(at.add(0, player.getEyeHeight(), 0));
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), at.x, at.y, at.z, Set.of(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), true);
	}

	public static void arrive(ServerPlayer player, int town) {
		Vec3 middle = Vec3.atBottomCenterOf(middle(player, town));
		fly(player, middle.add(0, 16, 13), middle);
	}

	/** Has a prophet begin here. */
	public static void prophet(ServerPlayer player) {
		LivingWorld living = living(player);
		if (living.creeds().faiths().prophetIn(TOWN).isEmpty()) living.stirFaith(TOWN, false);
		living.creeds().rites().callSermon(TOWN);
	}

	private static Mob body(ServerPlayer player, int figure) {
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(100), m -> m.isAlive() && Inhabitants.figureId(m) == figure).stream().findFirst().orElse(null);
	}

	private static Faiths.Prophet preacher(ServerPlayer player) { return living(player).creeds().faiths().prophetIn(TOWN).orElseThrow(); }

	/** True once enough people listen. */
	public static boolean isHeard(ServerPlayer player) {
		Mob body = body(player, preacher(player).figure());
		return body != null && Routines.isStill(body) && body.distanceToSqr(Vec3.atBottomCenterOf(Spoils.ground(living(player).story(), living(player).story().place(TOWN).orElseThrow(), 0, -3))) < 9
			&& player.level().getEntitiesOfClass(Mob.class, new AABB(middle(player, TOWN)).inflate(8), m -> Inhabitants.figureId(m) >= 0).size() >= 6;
	}

	/** What keeps people from listening, for the message when nobody does. */
	public static String problem(ServerPlayer player) {
		LivingWorld living = living(player);
		int prophet = living.creeds().faiths().prophetIn(TOWN).map(Faiths.Prophet::figure).orElse(-1);
		Mob body = body(player, prophet);
		return "prophet " + prophet + ", preaches " + StoryModule.isPreachedAt(player.level(), TOWN) + ", festival " + living.festivities().at(TOWN).isPresent() + ", body "
			+ (body == null ? "none" : body.position() + (Routines.isStill(body) ? " still" : "")) + ", pulpit " + Spoils.ground(living.story(), living.story().place(TOWN).orElseThrow(), 0, -3)
			+ ", square " + middle(player, TOWN) + ", still " + player.level().getEntitiesOfClass(Mob.class, new AABB(middle(player, TOWN)).inflate(80), Routines::isStill).stream().map(Mob::blockPosition).toList();
	}

	/** From the back of the crowd. */
	public static void listen(ServerPlayer player) {
		Vec3 middle = Vec3.atBottomCenterOf(middle(player, TOWN));
		fly(player, middle.add(5, 2.4, 3.5), middle.add(0, 0.9, -2));
	}

	/** Stands before the prophet and says this, or asks what they preach if it is empty. */
	public static void speak(ServerPlayer player, String id) {
		HistoricalFigure prophet = living(player).story().world().figure(preacher(player).figure());
		Mob body = body(player, prophet.id());
		fly(player, body.position().add(0, 0, 2.2), body.getEyePosition());
		Conversation talk = new Conversation(player.level(), living(player).story(), player, body);
		if (id.isEmpty()) talk.talk(prophet);
		else talk.reply(prophet, Creeds.REPLY + (id.equals("take") ? "take:" + preacher(player).creed() : id));
	}

	/** Wins the whole town for the faith that the player took. */
	public static void convert(ServerPlayer player) {
		LivingWorld living = living(player);
		living.story().places().forEach(p -> StoryData.of(player.level()).journal(player.getUUID()).visitedSites().add(p.site().id()));
		Creed creed = living.creeds().faiths().of(Legends.nameOf(player)).orElseThrow();
		for (int i = 0; i < 9; i++) living.preach(Legends.nameOf(player), Calling.preach(creed.id(), TOWN, 10));
		Faith.please(player, living.story().history().gods().figureOf(creed.id()).orElseThrow().id(), 80);
		if (living.creeds().faiths().known(TOWN).temple() != creed.id()) throw new AssertionError("The temple is not theirs");
	}

	public static void temple(ServerPlayer player) {
		StoryLevel story = living(player).story();
		BlockPos altar = Temples.altarsOf(story, story.place(TOWN).orElseThrow()).getFirst();
		fly(player, Vec3.atBottomCenterOf(altar).add(1, 0.3, 4.3), Vec3.atCenterOf(altar).add(0, 0.6, 0));
	}

	/** Goes high above the town, and has a cult meet outside of it. */
	public static void cult(ServerPlayer player) {
		LivingWorld living = living(player);
		if (living.creeds().faiths().cultIn(FEARFUL).isEmpty()) living.stirFaith(FEARFUL, true);
		if (living.creeds().faiths().cultIn(FEARFUL).isEmpty()) throw new AssertionError("The cult is elsewhere: " + living.creeds().faiths().cults());
		living.creeds().rites().callRite(FEARFUL);
		Vec3 middle = Vec3.atBottomCenterOf(middle(player, FEARFUL));
		fly(player, middle.add(0, 60, 0), middle);
	}

	private static List<Mob> members(ServerLevel level, ServerPlayer player) {
		return level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(120), m -> m.entityTags().contains("dfworlds.rite"));
	}

	public static boolean isMeeting(ServerPlayer player) { return !members(player.level(), player).isEmpty(); }

	/** Close enough to see them, and not close enough to be seen. */
	public static void watch(ServerPlayer player) {
		List<Mob> members = members(player.level(), player);
		Vec3 fire = members.stream().map(Mob::position).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / members.size());
		// Nobody should stand before the fire.
		List<Vec3> sides = IntStream.range(0, 16).mapToObj(turn -> new Vec3(Math.cos(turn * Math.PI / 8), 0, Math.sin(turn * Math.PI / 8)))
			.sorted(Comparator.comparingDouble(side -> members.stream().mapToDouble(m -> m.position().subtract(fire).normalize().dot(side)).max().orElse(0))).toList();
		for (Vec3 side : sides) {
			Vec3 at = fire.add(side.scale(6)).add(0, 1.5, 0);
			if (!player.level().noCollision(player.getType().getDimensions().makeBoundingBox(at))) continue;
			fly(player, at, fire.add(0, 0.8, 0));
			if (player.hasLineOfSight(members.getFirst())) return;
		}
	}
}
