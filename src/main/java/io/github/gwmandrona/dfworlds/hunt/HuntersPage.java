package io.github.gwmandrona.dfworlds.hunt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A page of a hunter who lived long enough to write something down. Whoever reads it knows two things more about one kind of beast. */
public final class HuntersPage extends Item {
	/** @param world the name of the world it is about, because beasts elsewhere are different */
	public record Page(String world, String species, String sketch, List<Fact> facts, String title) {
		static final Codec<Page> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("world").forGetter(Page::world), Codec.STRING.fieldOf("species").forGetter(Page::species), Codec.STRING.optionalFieldOf("sketch", "").forGetter(Page::sketch),
			Codec.STRING.xmap(Fact::valueOf, Fact::name).listOf().fieldOf("facts").forGetter(Page::facts), Codec.STRING.fieldOf("title").forGetter(Page::title)).apply(i, Page::new));

		Species about() { return sketch.isEmpty() ? Species.of(species) : Species.fromSketch(sketch); }
	}

	public static final DataComponentType<Page> TYPE = DataComponentType.<Page>builder().persistent(Page.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Page.CODEC)).build();
	private static final int FACTS = 2, LONE = 4;
	/** What is worth writing down. */
	private static final List<Fact> SECRETS = List.of(Fact.OPENING, Fact.FRAILTY, Fact.BANE, Fact.PARTS, Fact.HIDE);

	HuntersPage(Properties properties) { super(properties); }

	/** About some beast of this world. One in four is about one that there is only once. */
	public static ItemStack create(ServerLevel level, Random random) {
		List<Species> lone = random.nextInt(LONE) == 0 ? alone(level) : List.of();
		List<Species> from = lone.isEmpty() ? Species.ALL.stream().filter(s -> s.clan() != Clan.GAME).toList() : lone;
		return about(level, from.get(random.nextInt(from.size())), random);
	}

	static ItemStack about(ServerLevel level, Species species, Random random) {
		List<Fact> facts = new ArrayList<>(SECRETS);
		facts.retainAll(species.facts());
		Collections.shuffle(facts, random);
		ItemStack page = new ItemStack(Hunt.PAGE);
		page.set(TYPE, new Page(io.github.gwmandrona.dfworlds.alchemy.Alchemy.worldName(level), species.id(), species.sketch(), List.copyOf(facts.subList(0, FACTS)), Names.sentences(species.many())));
		return page;
	}

	/** Great beasts that still live, and that have a body only this world knows. */
	static List<Species> alone(ServerLevel level) {
		return StoryModule.storyOf(level).map(story -> {
			List<Species> all = new ArrayList<>();
			for (HistoricalFigure figure : story.world().figures()) {
				if (figure.race() == null || figure.deathYear() >= 0 || figure.name().isBlank() || !Forms.isUnique(figure.race())) continue;
				Form form = Forms.of(story.world(), figure).orElse(null);
				if (form != null) all.add(Quarries.of(story.world(), figure, form));
			}
			return all;
		}).orElse(List.of());
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Page page = stack.get(TYPE);
		if (page == null) return;
		lines.accept(Component.literal(page.title()).withStyle(ChatFormatting.GOLD));
		for (Fact fact : page.facts()) lines.accept(Component.literal(" " + fact.title()).withStyle(ChatFormatting.GRAY));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		Page page = player.getItemInHand(hand).get(TYPE);
		if (page == null) return InteractionResult.PASS;
		if (player instanceof ServerPlayer reader) {
			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
			String answer = read(reader, page);
			if (!answer.isEmpty()) player.sendOverlayMessage(Component.literal(answer));
		}
		return InteractionResult.SUCCESS;
	}

	/** @return why it taught nothing, or an empty text */
	static String read(ServerPlayer player, Page page) {
		Species species = page.about();
		if (species == null || !page.world().equals(io.github.gwmandrona.dfworlds.alchemy.Alchemy.worldName(player.level()))) return "This is about beasts of another world.";
		boolean any = HuntersBook.change(player, book -> HuntersBook.news(player, species, page.facts().stream().filter(fact -> book.learn(species, fact)).toList()));
		return any ? "" : "You know all of this already.";
	}
}
