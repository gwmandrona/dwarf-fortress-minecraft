package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.beast.Reading;
import io.github.gwmandrona.dfworlds.monster.Breed;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.EntitySpawnReason;

/** {@code /df skills}, {@code /df standing}, and {@code /df beast} for trying out forgotten beasts and legendary monsters. */
final class CreatureCommands {
	private CreatureCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("df").then(Commands.literal("standing").executes(context -> {
				ServerPlayer player = context.getSource().getPlayerOrException();
				Reputation reputation = Standing.all(player);
				StringBuilder text = new StringBuilder("Your standing:");
				reputation.asMap().forEach((civ, score) -> text.append("\n").append(Standing.nameOf(player, civ)).append(": ")
					.append(reputation.rank(civ).title()).append(" (").append(score).append(")"));
				if (reputation.asMap().isEmpty()) {
					text.append(" no civilization knows you yet.");
				}
				context.getSource().sendSuccess(() -> Component.literal(text.toString()), false);
				return 1;
			})).then(Commands.literal("skills").executes(context -> {
				SkillSheet sheet = PlayerSkills.of(context.getSource().getPlayerOrException());
				StringBuilder text = new StringBuilder("Your skills:");
				for (Skill skill : Skill.values()) {
					int experience = sheet.experience(skill);
					if (experience > 0) {
						int level = sheet.level(skill);
						text.append("\n").append(skill.title()).append(": ").append(SkillLevels.nameOf(level));
						if (level < SkillLevels.MAX) {
							text.append(" (").append(experience).append("/").append(SkillLevels.experienceFor(level + 1)).append(")");
						}
					}
				}
				if (sheet.equals(SkillSheet.EMPTY)) {
					text.append(" none yet. They improve as you use them.");
				}
				context.getSource().sendSuccess(() -> Component.literal(text.toString()), false);
				return 1;
			})).then(Commands.literal("beast").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(context -> summon(context.getSource().getPlayerOrException(), Forms.any(context.getSource().getLevel().getRandom().nextLong())))
				.then(Commands.argument("description", StringArgument.greedyString()).executes(context -> {
					ServerPlayer player = context.getSource().getPlayerOrException();
					String wanted = StringArgument.getString(context, "description");
					long dice = context.getSource().getLevel().getRandom().nextLong();
					return Breed.named(wanted).map(breed -> summon(player, breed, (int) (dice >>> 33))).orElseGet(() -> summon(player, Reading.description(wanted, Forms.any(dice))));
				})))));
	}

	private static BlockPos ahead(ServerPlayer player) {
		return BlockPos.containing(player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(12)).add(0, 0.5, 0));
	}

	private static int summon(ServerPlayer player, Breed breed, int twist) {
		LegendaryBeast beast = LegendaryBeast.TYPE.create(player.level(), null, ahead(player), EntitySpawnReason.COMMAND, false, false);
		if (beast == null) {
			return 0;
		}
		beast.setBreed(breed, twist);
		beast.setCustomName(Component.literal(NamedCreatures.capitalized(breed.title())));
		beast.setPersistenceRequired();
		return player.level().addFreshEntity(beast) ? 1 : 0;
	}

	/** Puts a beast some way ahead of the player. */
	private static int summon(ServerPlayer player, Form form) {
		BlockPos pos = ahead(player);
		Behemoth beast = Behemoth.TYPE.create(player.level(), null, pos, EntitySpawnReason.COMMAND, false, false);
		if (beast == null) {
			return 0;
		}
		beast.setForm(form);
		beast.setPersistenceRequired();
		return player.level().addFreshEntity(beast) ? 1 : 0;
	}
}
