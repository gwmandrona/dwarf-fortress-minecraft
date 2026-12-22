package io.github.gwmandrona.dfworlds.creature;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** {@code /df skills} lists the player's skills. */
final class SkillsCommand {
	private SkillsCommand() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("df").then(Commands.literal("skills").executes(context -> {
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
