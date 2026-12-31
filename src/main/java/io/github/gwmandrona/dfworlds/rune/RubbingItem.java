package io.github.gwmandrona.dfworlds.rune;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.StoryModule;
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

/** Paper that somebody laid on an old inscription and rubbed with coal. Whoever reads it knows of that inscription. */
public final class RubbingItem extends Item {
	static final Codec<Clue> CLUE = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("title").forGetter(Clue::title), Codec.INT.listOf().fieldOf("signs").forGetter(Clue::signs),
		Codec.STRING.xmap(Sense::valueOf, Sense::name).listOf().fieldOf("named").forGetter(Clue::named), Codec.STRING.optionalFieldOf("words", "").forGetter(Clue::words)).apply(i, Clue::new));

	/** @param world the name of the world it is from, because the same signs mean something else elsewhere */
	public record Rubbing(String world, Clue clue) {
		static final Codec<Rubbing> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("world").forGetter(Rubbing::world), CLUE.fieldOf("clue").forGetter(Rubbing::clue)).apply(i, Rubbing::new));
	}

	public static final DataComponentType<Rubbing> TYPE = DataComponentType.<Rubbing>builder().persistent(Rubbing.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Rubbing.CODEC)).build();

	RubbingItem(Properties properties) { super(properties); }

	/** Of a stone that stands somewhere in this world, or stood there once. */
	public static ItemStack create(ServerLevel level, Random random) {
		Script script = Runes.script(level);
		Clue clue = StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).filter(story -> !story.world().sites().isEmpty()).map(story -> {
			List<Site> sites = List.copyOf(story.world().sites());
			return Inscriptions.stone(script, story.history(), sites.get(random.nextInt(sites.size())), random);
		}).orElseGet(() -> Inscriptions.lonely(script, random));
		ItemStack stack = new ItemStack(Runes.RUBBING);
		stack.set(TYPE, new Rubbing(Alchemy.worldName(level), new Clue(clue.title().replaceFirst("^The stone", "Rubbing of a stone"), clue.signs(), clue.named(), clue.words())));
		return stack;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Rubbing rubbing = stack.get(TYPE);
		if (rubbing == null) return;
		lines.accept(Carving.letters(rubbing.clue().signs()).withStyle(ChatFormatting.AQUA));
		lines.accept(Component.literal(rubbing.clue().title()).withStyle(ChatFormatting.GRAY));
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		Rubbing rubbing = player.getItemInHand(hand).get(TYPE);
		if (rubbing == null) return InteractionResult.PASS;
		if (player instanceof ServerPlayer reader) {
			level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
			if (!rubbing.world().equals(Alchemy.worldName(reader.level()))) player.sendOverlayMessage(Component.literal("These are runes of another world."));
			else Runebook.find(reader, rubbing.clue(), true);
		}
		return InteractionResult.SUCCESS;
	}
}
