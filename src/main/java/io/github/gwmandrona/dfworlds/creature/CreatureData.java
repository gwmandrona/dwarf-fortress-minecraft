package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;

/** What the mod remembers about mobs, players and arrows, on top of what Minecraft saves. */
final class CreatureData {
	private static final Codec<SkillSheet> SKILL_SHEET_CODEC =
		Codec.unboundedMap(Codec.STRING, Codec.INT).xmap(CreatureData::readSkills, CreatureData::writeSkills);

	/** The civilization a mob belongs to: an entity id from the export. */
	static final AttachmentType<Integer> CIVILIZATION =
		AttachmentRegistry.createPersistent(id("civilization"), Codec.INT);

	/** Set on mobs whose role differs from their vanilla type's usual one. */
	static final AttachmentType<Role> ROLE =
		AttachmentRegistry.createPersistent(id("role"), Codec.STRING.xmap(Role::valueOf, Role::name));

	static final AttachmentType<SkillSheet> SKILLS =
		AttachmentRegistry.create(id("skills"), builder -> builder.persistent(SKILL_SHEET_CODEC).copyOnDeath());

	/** Marks arrows that already have their archer's bonus, so reloading a chunk does not add it again. */
	static final AttachmentType<Boolean> ARROW_BOOSTED =
		AttachmentRegistry.createPersistent(id("arrow_boosted"), Codec.BOOL);

	private CreatureData() {
	}

	/** Loads the class, which registers everything above. */
	static void init() {
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	private static SkillSheet readSkills(Map<String, Integer> saved) {
		Map<Skill, Integer> experience = new HashMap<>();
		for (Skill skill : Skill.values()) {
			Integer amount = saved.get(skill.name());
			if (amount != null) {
				experience.put(skill, amount);
			}
		}
		return new SkillSheet(experience);
	}

	private static Map<String, Integer> writeSkills(SkillSheet sheet) {
		Map<String, Integer> saved = new HashMap<>();
		sheet.asMap().forEach((skill, amount) -> saved.put(skill.name(), amount));
		return saved;
	}
}
