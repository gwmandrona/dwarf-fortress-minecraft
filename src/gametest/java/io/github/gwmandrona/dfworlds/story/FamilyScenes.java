package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.society.Society;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/** A family of smiths, and a ruler with a child, in a town of the sample world. For the tests on the server and in the real client. */
public final class FamilyScenes {
	/** Goldenwood, a human town. */
	public static final int TOWN = 6;
	private static final int FIRST = 900_001;
	public static final int GRANDFATHER = FIRST, SMITH = FIRST + 1, HUSBAND = FIRST + 2, DAUGHTER = FIRST + 3, SON = FIRST + 4, HEIR = FIRST + 5, GOBLIN = FIRST + 6;

	private FamilyScenes() {}

	static LivingWorld living(ServerLevel level) { return StoryModule.livingOf(level).orElseThrow(); }

	/** Writes them into the history of the level, as if they had always been there. */
	public static void moveIn(ServerLevel level) {
		StoryLevel story = living(level).story();
		Site town = story.world().site(TOWN);
		int year = story.year();
		List<HistoricalEvent> events = new ArrayList<>();
		add(events, town, year, GRANDFATHER, "bomrek ironhand", "HUMAN", 1, 68, Families.ELDER, -1, -1);
		add(events, town, year, SMITH, "adil ironhand", "HUMAN", 0, 41, "blacksmith", GRANDFATHER, -1);
		add(events, town, year, HUSBAND, "torrin ironhand", "HUMAN", 1, 43, "standard", -1, -1);
		events.add(event(events.size(), year, Events.LINKED, "hfid", SMITH, "hfid_target", HUSBAND, "link_type", "spouse", "site_id", TOWN));
		add(events, town, year, DAUGHTER, "mira ironhand", "HUMAN", 0, 17, Families.CHILD, SMITH, HUSBAND);
		add(events, town, year, SON, "pell ironhand", "HUMAN", 1, 8, Families.CHILD, SMITH, HUSBAND);
		add(events, town, year, HEIR, "osric youngblood", "HUMAN", 1, 17, Families.CHILD, ruler(level), -1);
		add(events, town, year, GOBLIN, "snang mudfoot", "GOBLIN", 1, 6, Families.CHILD, -1, -1);
		LivingData.of(level).record(events, LivingData.of(level).deeds());
		// Makes the level read its history again.
		StoryModule.setSource(null);
	}

	/** Whoever is first in the town's own government. */
	public static int ruler(ServerLevel level) {
		StoryLevel story = living(level).story();
		Entity government = story.world().entity(story.world().site(TOWN).ownerId());
		return government.assignments().getFirst().figureId();
	}

	private static void add(List<HistoricalEvent> events, Site town, int year, int id, String name, String race, int sex, int age, String job, int parent, int other) {
		events.add(event(events.size(), year, Events.FIGURE, "hfid", id, "name", name, "race", race, "sex", sex, "birth_year", year - age, "job", job, "site_id", town.id(),
			"civ_id", town.civId(), "parent_hfid", parent, "other_parent_hfid", other, "rival_hfid", -1));
	}

	private static HistoricalEvent event(int number, int year, String type, Object... fields) {
		Fields all = Fields.EMPTY;
		for (int i = 0; i < fields.length; i += 2) all = all.with(fields[i].toString(), fields[i + 1].toString());
		return new HistoricalEvent(FIRST + number, type, "", year, 0, all);
	}

	/** The body of someone in the town, or null. */
	public static Villager body(ServerLevel level, int figure) {
		StoryLevel.PlacedSite place = living(level).story().place(TOWN).orElseThrow();
		int reach = place.plan().radius() + 32;
		AABB area = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		Mob body = level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && Inhabitants.figureId(m) == figure).stream().findFirst().orElse(null);
		return body instanceof Villager villager ? villager : null;
	}

	/** Puts the player above the middle of the town. */
	public static void arrive(ServerPlayer player) {
		StoryLevel.PlacedSite town = living(player.level()).story().place(TOWN).orElseThrow();
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), town.centerX() + 0.5, town.gateY() + 20, town.centerZ() + 0.5, Set.of(), 0, 60, true);
	}

	public static void befriend(ServerPlayer player, int figure) { Society.befriend(player, figure, 120, ""); }

	/** The player kills this person with their own hands. */
	public static void slay(ServerPlayer player, int figure) {
		body(player.level(), figure).hurtServer(player.level(), player.damageSources().playerAttack(player), 100_000);
	}

	/** Nobody is to blame for this. */
	public static void die(ServerLevel level, int figure) { body(level, figure).hurtServer(level, level.damageSources().genericKill(), 100_000); }

	/** The people of the town forget what the player did, but its families do not. */
	public static void pardon(ServerPlayer player) { Standing.change(player, MobRoles.civilizationOf(body(player.level(), DAUGHTER)), 200); }

	public static void pass(ServerLevel level, int seasons) { living(level).passNow(seasons); }

	/** Puts the player in front of someone, and says how they look. False if they are not there. */
	public static boolean lookAt(ServerPlayer player, int figure) {
		Villager body = body(player.level(), figure);
		if (body == null) return false;
		body.setNoAi(true);
		// Families stand close together, and only one of them should be in the picture.
		player.level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(2, 1, 3), m -> m != body).forEach(m -> m.setPos(m.getX(), m.getY(), body.getZ() - 5));
		body.setYRot(180);
		body.setYHeadRot(180);
		body.setYBodyRot(180);
		player.teleportTo(player.level(), body.getX(), body.getY(), body.getZ() - 2, Set.of(), 0, body.isBaby() ? 20 : 5, true);
		return true;
	}

	public static void ask(ServerPlayer player, int figure, String reply) {
		StoryLevel story = living(player.level()).story();
		HistoricalFigure speaker = story.world().figure(figure);
		Conversation talk = new Conversation(player.level(), story, player, body(player.level(), figure));
		if (reply.isEmpty()) talk.talk(speaker);
		else talk.reply(speaker, reply);
	}
}
