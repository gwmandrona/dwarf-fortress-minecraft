package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Treatment;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.rune.Runebook;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** A player in front of the altar of a god. */
final class Shrine {
	private static final String PRAY = "pray";
	private static final String OFFER = "offer";
	private static final String ASK = "ask";
	private static final String CAST = "cast";
	private static final int FIVE_MINUTES = 6000;

	private final ServerPlayer player;
	private final BlockPos altar;
	private final HistoricalFigure god;
	private final String name;
	private final Domain domain;
	private final long day;

	Shrine(ServerPlayer player, BlockPos altar, HistoricalFigure god) {
		this.player = player;
		this.altar = altar;
		this.god = god;
		name = Names.title(god.name());
		domain = Faith.domainOf(god);
		day = Faith.day(player.level());
	}

	private Devotion devotion() {
		return Faith.of(player, god.id());
	}

	/** The player steps up to the altar. Without the mod's screens, that alone is a prayer. */
	void approach() {
		if (!ServerPlayNetworking.canSend(player, ShrinePayloads.Show.TYPE)) {
			say(pray());
			return;
		}
		Devotion devotion = devotion();
		say(devotion.isCursed(day) ? "The candles burn low as you come near. Only an offering or a prayer that is heard can end this."
			: devotion.isAngry() ? "You are not welcome here. An offering may change that."
			: devotion.favor() >= Devotion.CHOSEN ? "The air is warm. You are expected." : "It is quiet here.");
	}

	/** The id comes from the client, so nothing about it is certain. */
	void act(String id) {
		switch (id) {
			case PRAY -> say(pray());
			case OFFER -> say(offer());
			case CAST -> say(cast(player.getRandom().nextInt(20) + 1));
			case ASK -> say("Those who come here often bring " + Domain.likedBy(god.spheres()).stream().limit(8)
				.map(item -> new ItemStack(itemOf(item)).getHoverName().getString().toLowerCase(Locale.ROOT)).collect(Collectors.joining(", "))
				+ " and the like. Gold, emeralds and diamonds please every god. Hold it in your hand.");
			default -> { }
		}
	}

	String pray() {
		Progress.did(player, Milestone.PRAYED);
		Devotion.Prayer prayer = devotion().pray(day);
		Faith.set(player, god.id(), prayer.after());
		if (prayer.answer() != Devotion.Answer.SILENCE && prayer.answer() != Devotion.Answer.ANGER) Runebook.altar(player, god);
		return switch (prayer.answer()) {
			case SILENCE -> "You have prayed today. " + name + " has nothing more to say.";
			case ANGER -> "You pray, but " + name + " turns away from you.";
			case FORGIVENESS -> forgiven();
			case HEARD -> "You pray. Someone is listening. Come back tomorrow, or bring an offering.";
			case BLESSING -> blessed(false);
			case GREAT_BLESSING -> blessed(true);
		};
	}

	private String forgiven() {
		Faith.lift(player, domain);
		effects(SoundEvents.AMETHYST_BLOCK_CHIME);
		return name + " forgives you.";
	}

	private String blessed(boolean greatly) {
		Faith.bless(player, domain, greatly);
		effects(SoundEvents.BEACON_POWER_SELECT);
		return name + " blesses you" + (greatly ? " greatly, for two days. " : " for a day. ") + domain.blessingWords();
	}

	private Offering offering() {
		ItemStack held = player.getMainHandItem();
		// Things with a name of their own are keepsakes and artifacts, too easily given away by mistake.
		if (held.isEmpty() || held.has(DataComponents.CUSTOM_NAME) || held.isEnchanted()) {
			return Offering.NONE;
		}
		Identifier id = BuiltInRegistries.ITEM.getKey(held.getItem());
		return !id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? Offering.NONE
			: Offering.of(Domain.likedBy(god.spheres()), id.getPath(), held.getCount(), devotion().givenOn(day));
	}

	String offer() {
		Offering offering = offering();
		if (offering.favor() == 0) {
			return devotion().givenOn(day) >= Offering.DAILY ? name + " will take no more today." : name + " has no use for that.";
		}
		boolean angry = devotion().isAngry() || devotion().isCursed(day);
		player.getMainHandItem().shrink(offering.count());
		Devotion after = devotion().offer(offering.favor(), day);
		Faith.set(player, god.id(), after);
		if (angry && !after.isAngry()) {
			return forgiven();
		}
		effects(SoundEvents.AMETHYST_BLOCK_CHIME);
		return after.isAngry() ? "It is gone from the altar. " + name + " is still angry, but less than before."
			: "It is gone from the altar. " + name + " is pleased.";
	}

	/** @param roll from 1 to 20 */
	String cast(int roll) {
		Devotion.Cast cast = devotion().cast(roll, day);
		Faith.set(player, god.id(), cast.after());
		return switch (cast.fortune()) {
			case REFUSED -> "The die lands on its edge. " + name + " will not answer you.";
			case WARNING -> "You feel watched. You have asked " + name + " this week already. Do not ask again.";
			case CURSED -> "You were warned. " + Faith.curseNews(player, god);
			case DOOM -> "The worst face of the die. " + Faith.curseNews(player, god);
			case MISFORTUNE -> {
				Faith.trouble(player, domain, FIVE_MINUTES);
				yield "A bad throw. " + domain.curseWords() + " It will pass.";
			}
			case OMEN -> "The die shows a sign you cannot read. Nothing happens.";
			case BLESSING -> "A good throw. " + blessed(false);
			case GIFT -> {
				ItemStack gift = new ItemStack(itemOf(domain.gift()), domain.giftCount());
				String what = describe(gift);
				if (!player.addItem(gift)) {
					player.spawnAtLocation(player.level(), gift);
				}
				effects(SoundEvents.AMETHYST_BLOCK_CHIME);
				yield "A good throw. When you look up, there is a gift on the altar: " + what + ".";
			}
			case MIRACLE -> {
				player.setHealth(player.getMaxHealth());
				if (Injuries.isOn(player)) {
					Treatment.healerTreats(player);
				}
				yield "The best face of the die. Your hurts are gone. " + blessed(true);
			}
		};
	}

	private static Item itemOf(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id));
	}

	private static String describe(ItemStack stack) {
		return stack.getCount() + " x " + stack.getHoverName().getString();
	}

	private void effects(SoundEvent sound) {
		player.level().playSound(null, altar, sound, SoundSource.BLOCKS, 0.8F, 1.1F);
		player.level().sendParticles(ParticleTypes.ENCHANT, altar.getX() + 0.5, altar.getY() + 1.6, altar.getZ() + 0.5, 40, 0.5, 0.5, 0.5, 0.3);
	}

	private List<TalkView.Reply> replies() {
		Devotion devotion = devotion();
		List<TalkView.Reply> replies = new ArrayList<>();
		replies.add(new TalkView.Reply(PRAY, devotion.prayed() == day ? "Pray. (done for today)" : "Pray."));
		Offering offering = offering();
		if (offering.favor() > 0) {
			replies.add(new TalkView.Reply(OFFER, "Offer " + describe(player.getMainHandItem().copyWithCount(offering.count())) + "."));
		}
		replies.add(new TalkView.Reply(ASK, "What would be a good offering?"));
		replies.add(new TalkView.Reply(CAST, devotion.isTooSoon(day) ? "Cast the die again. (too soon)" : "Cast the die and ask for your fortune."));
		replies.add(new TalkView.Reply(TalkView.FAREWELL, "Leave."));
		return replies;
	}

	private void say(String words) {
		if (!ServerPlayNetworking.canSend(player, ShrinePayloads.Show.TYPE)) {
			player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.ITALIC));
			return;
		}
		Devotion devotion = devotion();
		ServerPlayNetworking.send(player, new ShrinePayloads.Show(new ShrineView(altar.getX(), altar.getY(), altar.getZ(), name, Gods.title(god),
			domain.gift(), devotion.favor(), devotion.describe(day), words, replies())));
	}
}
