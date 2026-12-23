package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * What each civilization thinks of a player. Scores run from -100 to 100. Every method takes the id of any group, such as
 * a town's government, and uses the civilization it belongs to.
 */
public final class Standing {
	private static final Codec<Reputation> CODEC =
		Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(Standing::read, Standing::write);
	private static final AttachmentType<Reputation> REPUTATION =
		AttachmentRegistry.create(CreatureData.id("standing"), builder -> builder.persistent(CODEC).copyOnDeath());

	private Standing() {
	}

	/** Loads the class, which registers its data. */
	static void init() {
	}

	public static int of(ServerPlayer player, int civId) {
		return all(player).score(civilization(player, civId));
	}

	public static Reputation.Rank rank(ServerPlayer player, int civId) {
		return all(player).rank(civilization(player, civId));
	}

	public static boolean isEnemy(ServerPlayer player, int civId) {
		return civId != Allegiance.NO_CIV && rank(player, civId) == Reputation.Rank.ENEMY;
	}

	/** What a new character's origins make each civilization think. Replaces whatever they thought before, without a message. */
	public static void begin(ServerPlayer player, Map<Integer, Integer> scores) {
		player.setAttached(REPUTATION, new Reputation(scores));
	}

	public static void change(ServerPlayer player, int civId, int amount) {
		if (civId == Allegiance.NO_CIV) {
			return;
		}
		int civ = civilization(player, civId);
		Reputation before = all(player);
		Reputation after = before.change(civ, amount);
		player.setAttached(REPUTATION, after);
		if (before.rank(civ) != after.rank(civ)) {
			player.sendSystemMessage(Component.literal(nameOf(player, civ) + " now sees you as: " + after.rank(civ).title()));
		}
	}

	/** For a good deed the player can speak of: a persuasive one gains more by it. */
	public static void earn(ServerPlayer player, int civId, int amount) {
		change(player, civId, (int) Math.round(amount * (1 + PlayerSkills.of(player).bonus(Skill.PERSUADER))));
	}

	/** Pleases every civilization that is at war with this one. */
	static void pleaseEnemiesOf(ServerPlayer player, int civId) {
		if (civId == Allegiance.NO_CIV) {
			return;
		}
		ExportedWorld export = ExportedWorld.of(player.level());
		for (Entity entity : export.world().entities()) {
			if (entity.type().equals("civilization")
					&& export.relations().between(entity.id(), civId) == Allegiance.Relation.WAR) {
				change(player, entity.id(), Reputation.Deed.KILLED_THEIR_ENEMY.change());
			}
		}
	}

	static Reputation all(ServerPlayer player) {
		return player.getAttachedOrElse(REPUTATION, Reputation.EMPTY);
	}

	static String nameOf(ServerPlayer player, int civId) {
		Entity entity = ExportedWorld.of(player.level()).world().entity(civId);
		if (entity == null || entity.name().isEmpty()) {
			return "An unknown people";
		}
		return NamedCreatures.capitalized(entity.name());
	}

	/** The id of the civilization that a group belongs to, or of the group itself if it stands alone. */
	public static int peopleOf(ServerLevel level, int groupId) {
		ExportedWorld export = ExportedWorld.of(level);
		Entity civilization = export.lookup().civilizationOf(export.world().entity(groupId));
		return civilization == null ? groupId : civilization.id();
	}

	private static int civilization(ServerPlayer player, int groupId) {
		return peopleOf(player.level(), groupId);
	}

	private static Reputation read(Map<String, Integer> saved) {
		Map<Integer, Integer> scores = new HashMap<>();
		saved.forEach((civ, score) -> scores.put(Integer.valueOf(civ), score));
		return new Reputation(scores);
	}

	private static Map<String, Integer> write(Reputation reputation) {
		Map<String, Integer> saved = new HashMap<>();
		reputation.asMap().forEach((civ, score) -> saved.put(civ.toString(), score));
		return saved;
	}
}
