package io.github.gwmandrona.dfworlds.husbandry;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.ItemStack;

/** Catching, training and riding wild animals. Called once when the mod starts. */
public final class HusbandryModule {
	private static final int PASS_TICKS = 100;
	private static final int BITE_TICKS = 20;
	private static final double BITE_REACH = 1.3;

	private HusbandryModule() {
	}

	/** Has to come before anything asks for a block of the terrain. */
	public static void initBlocks() {
		Cages.init();
	}

	public static void init() {
		Animals.init();
		AnimalTalk.init();
		Cavalry.init();
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob mob) {
				Animals.loaded(mob);
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer person && hand == InteractionHand.MAIN_HAND && !person.isSpectator() && entity instanceof Mob mob ? use(person, mob) : InteractionResult.PASS);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
			!(source.getEntity() instanceof Mob attacker && attacker != victim && Animals.isTrained(attacker) && Obedience.isFriend(attacker, victim)));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && Animals.isTrained(mob) && !Animals.isHound(mob) && Animals.ownerOf(mob) instanceof ServerPlayer owner) {
				owner.sendSystemMessage(Component.literal(Animals.nameOf(mob) + ", your " + (Animals.trainingOf(mob).war() ? "war animal" : "animal") + ", has died."));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(HusbandryModule::tick);
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			var kinds = Commands.literal("animal").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)));
			for (Species species : Species.values()) {
				kinds.then(Commands.literal(species.name().toLowerCase(Locale.ROOT)).executes(context -> give(context.getSource(), species, true))
					.then(Commands.literal("wild").executes(context -> give(context.getSource(), species, false))));
			}
			dispatcher.register(Commands.literal("df").then(kinds));
		});
	}

	private static int give(CommandSourceStack source, Species species, boolean trained) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ItemStack cage = Cages.with(player.level(), species, trained ? Training.of(player.getUUID(), Stage.WELL_TRAINED, species.fights()) : null);
		if (!player.addItem(cage)) {
			player.drop(cage, false, Prediction.SERVER_ONLY);
		}
		return 1;
	}

	static boolean forgets(ServerLevel level) {
		return level.getGameRules().get(WorldSettings.TRAINING_FADES);
	}

	private static InteractionResult use(ServerPlayer player, Mob mob) {
		ItemStack held = player.getMainHandItem();
		if (Animals.isHound(mob)) {
			if (!((Wolf) mob).isOwnedBy(player)) {
				return InteractionResult.PASS;
			}
			if (held.isEmpty() && player.isShiftKeyDown()) {
				return AnimalTalk.open(player, mob) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
			}
			Training training = Animals.trainingOf(mob);
			return training != null && training.drilled() && training.isReady() && Animals.eats(mob, held) && Animals.feed(player, mob, held, null)
				? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
		}
		Species species = Animals.speciesOf(mob);
		if (species == null) {
			// Someone else's war dog cannot be won over with a bone.
			return MobRoles.of(mob) == Role.WAR_ANIMAL ? InteractionResult.FAIL : InteractionResult.PASS;
		}
		if (!held.isEmpty()) {
			if (Animals.eats(mob, held) && Animals.feed(player, mob, held, null)) {
				return InteractionResult.SUCCESS_SERVER;
			}
			// A bone would make a wolf of it.
			return species == Species.BEAK_DOG && !held.has(DataComponents.CUSTOM_NAME) ? InteractionResult.FAIL : InteractionResult.PASS;
		}
		if (player.isShiftKeyDown() && AnimalTalk.open(player, mob)) {
			return InteractionResult.SUCCESS_SERVER;
		}
		if (species == Species.DRALTHA) {
			Training training = Animals.trainingOf(mob);
			if (training == null || !training.stage().obeys()) {
				player.sendOverlayMessage(Component.literal("It is too wild to ride. Teach it first, with " + species.diet().title() + "."));
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		}
		return !player.isShiftKeyDown() && mount(player, mob) ? InteractionResult.SUCCESS_SERVER : InteractionResult.PASS;
	}

	/** Puts a player on the back of their own animal, if it carries anyone. */
	static boolean mount(ServerPlayer player, Mob mob) {
		if (!Riding.carries(mob) || mob.isBaby() || mob.isVehicle() || !Animals.isOwnedBy(mob, player)) {
			return false;
		}
		mob.setTarget(null);
		mob.getNavigation().stop();
		return player.startRiding(mob);
	}

	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % BITE_TICKS != 0) {
			return;
		}
		for (Mob mob : Animals.trained()) {
			if (mob.getControllingPassenger() instanceof ServerPlayer rider) {
				bite(mob, rider);
			}
			if (server.getTickCount() % PASS_TICKS == 0) {
				pass(server, mob, PASS_TICKS);
			}
		}
	}

	/** Under a rider, it does not choose its own way, but it still bites what comes near. */
	private static void bite(Mob mob, ServerPlayer rider) {
		if (!Animals.trainingOf(mob).war() || !Animals.isOwnedBy(mob, rider)) {
			return;
		}
		rider.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(BITE_REACH), other -> other != mob && other != rider && other.isAlive() && Obedience.defends(mob, other))
			.stream().min(Comparator.comparingDouble(mob::distanceToSqr)).ifPresent(foe -> mob.doHurtTarget(rider.level(), foe));
	}

	/** Time stands still for an animal while its owner is not in the game. */
	static void pass(MinecraftServer server, Mob mob, int ticks) {
		Training training = Animals.trainingOf(mob);
		ServerPlayer owner = training.owner() == null ? null : server.getPlayerList().getPlayer(training.owner());
		if (owner == null) {
			return;
		}
		boolean forgets = forgets((ServerLevel) mob.level());
		Optional<Training> now = training.pass(ticks, forgets);
		if (now.isEmpty()) {
			owner.sendSystemMessage(Component.literal(Animals.nameOf(mob) + " has gone wild again.").withStyle(ChatFormatting.RED));
			Animals.set(mob, null);
			return;
		}
		if (now.get().equals(training)) {
			return;
		}
		if (now.get().stage() != training.stage()) {
			owner.sendSystemMessage(Component.literal(Animals.nameOf(mob) + " is forgetting its training. It is only "
				+ now.get().stage().title().toLowerCase(Locale.ROOT) + " now.").withStyle(ChatFormatting.GOLD));
		} else if (forgets && training.warns(ticks)) {
			owner.sendSystemMessage(Component.literal(Animals.nameOf(mob) + " needs a lesson soon, or it forgets some of its training.").withStyle(ChatFormatting.GRAY));
		}
		Animals.set(mob, now.get());
	}
}
