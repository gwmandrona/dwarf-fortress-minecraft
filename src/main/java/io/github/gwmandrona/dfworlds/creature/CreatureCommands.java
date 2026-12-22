package io.github.gwmandrona.dfworlds.creature;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** {@code /df skills} and {@code /df standing}. */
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
					text.append(" none yet. They improve as you fight and sneak.");
				}
				context.getSource().sendSuccess(() -> Component.literal(text.toString()), false);
				return 1;
			}))));
	}
}
