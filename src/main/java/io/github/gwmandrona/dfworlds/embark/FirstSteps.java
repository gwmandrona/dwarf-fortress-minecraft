package io.github.gwmandrona.dfworlds.embark;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Shows newcomers around: the journal's page of first steps, and a reminder for those who have not found it. */
public final class FirstSteps {
	private static final AttachmentType<Boolean> HAS_TALKED = flag("has_talked");
	private static final AttachmentType<Boolean> WAS_INTRODUCED = flag("was_introduced");

	private FirstSteps() {
	}

	private static AttachmentType<Boolean> flag(String name) {
		return AttachmentRegistry.create(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name),
			builder -> builder.persistent(Codec.BOOL).copyOnDeath());
	}

	static void init() {
		ServerPlayNetworking.registerGlobalReceiver(EmbarkPayloads.AskIntroduction.TYPE, (ask, context) ->
			introductionFor(context.player()).ifPresent(introduction -> {
				context.player().setAttached(WAS_INTRODUCED, true);
				ServerPlayNetworking.send(context.player(), new EmbarkPayloads.Introduce(introduction));
			}));
	}

	/** Someone with a name spoke with the player. */
	public static void talked(ServerPlayer player) {
		player.setAttached(HAS_TALKED, true);
		Progress.did(player, Milestone.TALKED);
	}

	/** A new character of the same player begins without any of this. */
	static void forget(ServerPlayer player) {
		player.removeAttached(HAS_TALKED);
		player.removeAttached(WAS_INTRODUCED);
	}

	/** For characters from before there was an introduction, and those who never saw it. */
	static void remind(ServerPlayer player) {
		if (!player.hasAttached(WAS_INTRODUCED) && CreatureModule.isDfLevel(player.level())
				&& ServerPlayNetworking.canSend(player, EmbarkPayloads.Introduce.TYPE)) {
			player.sendSystemMessage(Component.translatable("journal.dfworlds.reminder", Component.keybind("key.dfworlds.journal")));
		}
	}

	/** Empty in worlds that were not made from an export. Public for tests. */
	public static Optional<Introduction> introductionFor(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			return Optional.empty();
		}
		Optional<Origins.Origin> origin = Origins.of(player);
		StoryData data = StoryData.of(player.level());
		StoryData.Journal journal = data.journal(player.getUUID());
		Set<String> promises = new HashSet<>(journal.accepted());
		promises.addAll(journal.finished());
		return Optional.of(new Narrator(story.history(), story.residents(), story.questMaker().open(data.deeds()), new Narrator.Traveler(
			origin.map(Origins.Origin::siteId).orElse(-1), origin.map(Origins.Origin::race).orElse(""), PlayerSkills.of(player),
			player.getBlockX(), player.getBlockZ(), journal.visitedSites(), promises, player.hasAttached(HAS_TALKED),
			!Companions.partyOf(player).isEmpty(), civ -> Standing.of(player, civ), data::isGone)).tell());
	}
}
