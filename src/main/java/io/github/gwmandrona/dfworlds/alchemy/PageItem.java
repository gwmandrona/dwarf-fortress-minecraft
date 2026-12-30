package io.github.gwmandrona.dfworlds.alchemy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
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

/** A page out of the notes of somebody who knew what they did. Whoever reads it knows this recipe, and what it says about its parts. */
public final class PageItem extends Item {
	/** @param title what the recipe makes */
	public record Page(List<String> parts, Form form, String title, String author) {
		static final Codec<Page> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.listOf().fieldOf("parts").forGetter(Page::parts),
			Codec.STRING.xmap(Form::valueOf, Form::name).fieldOf("form").forGetter(Page::form),
			Codec.STRING.fieldOf("title").forGetter(Page::title),
			Codec.STRING.fieldOf("author").forGetter(Page::author)
		).apply(i, Page::new));
	}

	public static final DataComponentType<Page> TYPE = DataComponentType.<Page>builder().persistent(Page.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Page.CODEC)).build();
	private static final int GROWN_UP = 25, TRIES = 60;

	PageItem(Item.Properties properties) { super(properties); }

	/** A page with a good recipe of this world. */
	public static ItemStack create(ServerLevel level, RandomGenerator random) {
		Rules rules = Alchemy.rules(level);
		Recipes.Recipe recipe = Recipes.of(rules, new java.util.Random(random.nextLong()));
		ItemStack page = new ItemStack(Alchemy.PAGE);
		page.set(TYPE, new Page(recipe.parts().stream().map(Substance::item).toList(), recipe.form(), rules.brew(recipe.outcome(), recipe.form(), Grade.PLAIN).title(), author(level, random)));
		return page;
	}

	/** Someone history remembers, and best somebody who is long dead. */
	private static String author(ServerLevel level, RandomGenerator random) {
		StoryLevel story = StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).orElse(null);
		if (story == null || story.world().figures().isEmpty()) return "";
		List<HistoricalFigure> all = List.copyOf(story.world().figures());
		for (int i = 0; i < TRIES; i++) {
			HistoricalFigure one = all.get(random.nextInt(all.size()));
			if (one.name().isBlank() || one.deity() || one.force() || one.deathYear() < 0 || one.deathYear() - one.birthYear() < GROWN_UP) continue;
			return Names.title(one.name()) + ", who died in the year " + one.deathYear();
		}
		return "";
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Page page = stack.get(TYPE);
		if (page == null) return;
		List<Component> all = new ArrayList<>();
		BrewItem.wrap(page.title(), ChatFormatting.GOLD, all);
		for (int i = 0; i < page.parts().size(); i++) all.add(Component.literal((i == 0 ? "First " : "Then ") + Alchemy.stackOf(page.parts().get(i)).getHoverName().getString()).withStyle(ChatFormatting.GRAY));
		all.add(Component.literal("In " + Alchemy.stackOf(page.form().bases().getFirst()).getHoverName().getString()).withStyle(ChatFormatting.GRAY));
		if (!page.author().isEmpty()) BrewItem.wrap("By " + page.author(), ChatFormatting.DARK_GRAY, all);
		all.forEach(lines);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		Page page = player.getItemInHand(hand).get(TYPE);
		if (page == null) return InteractionResult.PASS;
		if (player instanceof ServerPlayer reader) {
			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
			Workbench.tellLearned(reader, read(reader, page), "You know all of this already.");
			AlchemyPayloads.showNotes(reader);
		}
		return InteractionResult.SUCCESS;
	}

	static List<Notes.Fact> read(ServerPlayer player, Page page) {
		Rules rules = Alchemy.rules(player.level());
		List<Substance> parts = page.parts().stream().map(Substance::of).filter(Objects::nonNull).toList();
		// A page from another world is of no use here.
		if (parts.size() < Rules.LEAST || parts.size() != page.parts().size()) return List.of();
		Outcome outcome = rules.mix(parts);
		if (outcome.kind() != Outcome.Kind.BREW || !rules.brew(outcome, page.form(), Grade.PLAIN).title().equals(page.title())) return List.of();
		List<Notes.Fact> learned = new ArrayList<>(Notebook.teach(player, parts.stream().map(Notes.Fact::of).toList()));
		learned.addAll(Notebook.observe(player, new Trial(page.parts(), page.form(), outcome, true)));
		return learned;
	}
}
