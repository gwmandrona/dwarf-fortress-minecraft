package io.github.gwmandrona.dfworlds.embark;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.InterfaceModule;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;

/** Lets each new player choose who they are and what they bring. Called once when the mod starts. */
public final class EmbarkModule {
	private EmbarkModule() {
	}

	public static void init() {
		Origins.init();
		EmbarkPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(EmbarkPayloads.SetOut.TYPE,
			(choice, context) -> setOut(context.player(), choice.siteId(), choice.loadout()));
		FirstSteps.init();
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			if (Origins.isChoosing(player) || isNew(player)) {
				if (!offer(player, "")) {
					GuideBook.catchUp(player);
				}
			} else {
				FirstSteps.remind(player);
				GuideBook.catchUp(player);
			}
		});
		// Nobody should die behind a screen they have to finish first.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> !(victim instanceof ServerPlayer player)
			|| !Origins.isChoosing(player) || !canChoose(player) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("df")
			.then(Commands.literal("embark").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(context -> {
					if (offer(context.getSource().getPlayerOrException(), "")) {
						return 1;
					}
					context.getSource().sendFailure(Component.literal("You can only embark in a world made from a Dwarf Fortress export, with the mod in your own game too."));
					return 0;
				}))));
	}

	/** Worlds from before this step existed have players with a life of their own. They are left alone. */
	private static boolean isNew(ServerPlayer player) {
		return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) == 0;
	}

	/** Players without the mod in their own game have no screen to choose on. They start as in any Minecraft world. */
	private static boolean canChoose(ServerPlayer player) {
		return CreatureModule.isDfLevel(player.level()) && ServerPlayNetworking.canSend(player, EmbarkPayloads.Offer.TYPE);
	}

	private static boolean offer(ServerPlayer player, String problem) {
		StoryLevel story = canChoose(player) ? StoryModule.storyOf(player.level()).orElse(null) : null;
		if (story == null) {
			return false;
		}
		Origins.startChoosing(player);
		Peoples peoples = new Peoples(story.history(), story.residents());
		ServerPlayNetworking.send(player, new EmbarkPayloads.Offer(peoples.setting(), peoples.living(), problem));
		InterfaceModule.sendMap(player.level().getServer(), player);
		return true;
	}

	/** Starts a character's life, if the player may still choose and the choice follows the rules. Public for tests. */
	public static boolean setOut(ServerPlayer player, int siteId, Loadout loadout) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null || !Origins.isChoosing(player)) {
			return false;
		}
		Peoples peoples = new Peoples(story.history(), story.residents());
		StoryLevel.PlacedSite home = story.place(siteId).orElse(null);
		Entity people = home == null ? null : peoples.homeland(home.site()).orElse(null);
		if (siteId >= 0 && people == null) {
			// History went on while the player was choosing.
			offer(player, "That town has fallen. Choose another home.");
			return false;
		}
		String race = people == null ? "" : Peoples.raceOf(people);
		if (!loadout.isAllowed(race)) {
			offer(player, "You cannot bring all of that.");
			return false;
		}
		if (people == null) {
			Origins.choose(player, null);
		} else {
			Origins.choose(player, new Origins.Origin(siteId, people.id(), race));
			Arrival.settle(player, story, home, peoples.firstImpressions(people));
		}
		Arrival.equip(player, loadout);
		GuideBook.give(player);
		if (ServerPlayNetworking.canSend(player, EmbarkPayloads.Done.TYPE)) {
			ServerPlayNetworking.send(player, new EmbarkPayloads.Done());
		}
		return true;
	}

	/** For tests, whose players have no client that could be asked. */
	public static void startChoosing(ServerPlayer player) {
		Origins.startChoosing(player);
	}
}
