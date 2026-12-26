package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Brings a player to power among the humans of the sample world, for the test in the real client. */
public final class ReignScenes {
	private static final int HUMANS = 1;
	/** Ashenlantern, where their ruler lives. */
	private static final int CAPITAL = 5;

	private ReignScenes() {}

	private static LivingWorld living(ServerPlayer player) { return StoryModule.livingOf(player.level()).orElseThrow(); }

	/** Puts the player above the capital, as somebody whom its people trust. */
	public static void arrive(ServerPlayer player) {
		StoryLevel.PlacedSite town = living(player).story().place(CAPITAL).orElseThrow();
		Standing.change(player, HUMANS, 90 - Standing.of(player, HUMANS));
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), town.centerX() + 0.5, town.gateY() + 20, town.centerZ() + 0.5, Set.of(), 0, 60, true);
	}

	private static int ruler(ServerPlayer player) { return living(player).story().world().entity(HUMANS).assignments().getFirst().figureId(); }

	/** Gives them a town, or the throne. */
	public static void raise(ServerPlayer player, boolean throne) {
		if (!living(player).reigns().raise(player, throne)) throw new IllegalStateException("Nobody lets them rise");
	}

	/** They are at war, and their people had to pay for it for some time. */
	public static void rule(ServerPlayer player) {
		Reigns reigns = living(player).reigns();
		ReignData.of(player.level()).add(Legends.nameOf(player), 90);
		reigns.act(player, "tax:-1:HIGH");
		reigns.of(player).orElseThrow().others().stream().findFirst().ifPresent(civ -> reigns.act(player, "war:" + civ));
	}

	private static Mob body(ServerPlayer player) {
		int ruler = ruler(player);
		return player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(150), m -> m.isAlive() && Inhabitants.figureId(m) == ruler).stream().findFirst().orElse(null);
	}

	/** Puts the player in front of the ruler. False if they are not there. */
	public static boolean meetRuler(ServerPlayer player) {
		Mob body = body(player);
		if (body == null) return false;
		body.setNoAi(true);
		player.level().getEntitiesOfClass(Mob.class, body.getBoundingBox().inflate(3), m -> m != body).forEach(m -> m.setPos(m.getX(), m.getY(), body.getZ() - 6));
		body.setYRot(180);
		body.setYHeadRot(180);
		body.setYBodyRot(180);
		player.teleportTo(player.level(), body.getX(), body.getY(), body.getZ() - 2, Set.of(), 0, 5, true);
		return true;
	}

	/** Says this to the ruler, or greets them if it is empty. */
	public static void speak(ServerPlayer player, String id) {
		LivingWorld living = living(player);
		HistoricalFigure ruler = living.story().world().figure(ruler(player));
		Conversation talk = new Conversation(player.level(), living.story(), player, body(player));
		if (id.isEmpty()) talk.talk(ruler);
		else talk.reply(ruler, Reigns.REPLY + id);
	}
}
