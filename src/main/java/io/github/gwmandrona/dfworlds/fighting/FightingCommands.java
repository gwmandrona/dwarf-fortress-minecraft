package io.github.gwmandrona.dfworlds.fighting;

import java.util.Locale;
import java.util.Random;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;

/** /df moves: opens the page, and with cheats gives everything to try out. */
final class FightingCommands {
	private FightingCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var gamemaster = Commands.<net.minecraft.commands.CommandSourceStack>hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
			var moves = Commands.literal("moves").executes(c -> {
				FightingPayloads.show(c.getSource().getPlayerOrException(), true);
				return 1;
			});
			moves.then(Commands.literal("learn").requires(gamemaster).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				learnAll(player);
				FightingPayloads.show(player, true);
				return 1;
			}));
			moves.then(Commands.literal("manual").requires(gamemaster).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				ItemStack manual = ManualItem.any(player.level(), new Random());
				if (!manual.isEmpty()) {
					player.getInventory().placeItemBackInInventory(manual, Prediction.SERVER_ONLY);
				}
				return manual.isEmpty() ? 0 : 1;
			}));
			var foe = Commands.literal("foe").requires(gamemaster);
			for (Weapon weapon : Weapon.values()) {
				if (!Move.ofFoes(weapon).isEmpty() && weapon != Weapon.SHIELD) {
					foe.then(Commands.literal(weapon.name().toLowerCase(Locale.ROOT)).executes(c -> {
						foe(c.getSource().getPlayerOrException(), weapon);
						return 1;
					}));
				}
			}
			dispatcher.register(Commands.literal("df").then(moves.then(foe)));
		});
	}

	/** Every move and stance, and word of every style. */
	static void learnAll(ServerPlayer player) {
		Fighting.change(player, training -> {
			for (Move move : Move.values()) {
				move.weapons().forEach(weapon -> training.learn(move, weapon));
			}
			Fighting.schools(player.level()).all().forEach(school -> {
				while (!training.teach(school).isEmpty()) {
					// Until there is no lesson left.
				}
			});
		});
	}

	/** Somebody to practice on, who knows every move for a weapon that enemies can know. */
	static Husk foe(ServerPlayer player, Weapon weapon) {
		Husk foe = EntityTypes.HUSK.create(player.level(), EntitySpawnReason.COMMAND);
		BlockPos at = player.blockPosition().relative(player.getDirection(), 5);
		foe.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, player.getYRot() + 180, 0);
		foe.setItemSlot(EquipmentSlot.MAINHAND, Fighting.sample(weapon));
		foe.setPersistenceRequired();
		Foes.teach(foe, Move.ofFoes(weapon));
		player.level().addFreshEntity(foe);
		return foe;
	}
}
