package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.alchemy.Rules;
import io.github.gwmandrona.dfworlds.alchemy.Vial;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.hunt.Hunt;
import io.github.gwmandrona.dfworlds.hunt.Part;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What guilds ask for, and how somebody hands it in. */
public final class GuildWork {
	/** As many tasks as somebody can have at once, besides one for the next rank. */
	static final int MOST = 2;

	/** Who made a thing that a guild asked for, if nothing else tells. */
	static final DataComponentType<String> MADE_BY = DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();

	private GuildWork() {}

	static String heading(ServerLevel level, GuildTask task) { return task.heading(GuildModule.townName(level, task.target())); }

	static String words(ServerLevel level, GuildTask task) {
		Chapter chapter = GuildModule.chapter(level, task.guild());
		return task.words(GuildModule.townName(level, task.target()), chapter == null ? "" : GuildModule.nameOf(level, chapter.guild().rival())) + (task.pay() > 0 ? " We pay " + Coins.silverWords(task.pay()) + "." : "");
	}

	static List<Virtue> virtues(ServerLevel level) {
		Rules rules = Alchemy.rules(level);
		return IntStream.range(0, Rules.ESSENCES).mapToObj(rules::virtue).toList();
	}

	/** What a house has to offer now, without what the player took before. */
	static List<GuildTask> offers(ServerPlayer player, Chapter chapter, int site) {
		GuildData.Member member = GuildData.of(player);
		GuildRank rank = member.rank(chapter.guild().id());
		if (rank == null) return List.of();
		ServerLevel level = player.level();
		return GuildBoard.tasks(chapter, GuildModule.chapter(level, chapter.guild().rival()), site, Math.floorDiv(GuildData.today(level), GuildBoard.DAYS), rank, virtues(level), to -> GuildModule.distance(level, site, to))
			.stream().filter(task -> !member.took(task.id())).toList();
	}

	static GuildTask trial(ServerPlayer player, Guild guild, int site, GuildRank rank) { return GuildBoard.trial(guild, site, rank, virtues(player.level())); }

	/** Where the thing lies that a task asks for, or -1. */
	private static int find(ServerPlayer player, GuildTask task) {
		Predicate<ItemStack> right = switch (task.kind()) {
			case BREW -> stack -> Vial.in(stack).filter(v -> (task.what().isEmpty() || v.brew().virtue().name().equals(task.what())) && v.brew().strength() >= task.count()).isPresent();
			case FORGE -> stack -> {
				Workmanship made = Workmanship.of(stack);
				String maker = made == null ? stack.getOrDefault(MADE_BY, "") : made.maker();
				return maker.equals(Legends.nameOf(player)) && Workmanship.qualityOf(stack).ordinal() >= task.count() && isWhat(stack, task);
			};
			case LOOT -> stack -> stack.has(ValuableItem.TYPE) && stack.get(ValuableItem.TYPE).worth() >= task.count() && (task.target() < 0 || stack.get(ValuableItem.TYPE).site() == task.target());
			case LEDGER -> stack -> stack.has(LedgerItem.TYPE) && GuildModule.chapter(player.level(), task.guild()) instanceof Chapter chapter && stack.get(LedgerItem.TYPE).guild() == chapter.guild().rival();
			case PART, SUPPLY, LETTER -> stack -> false;
		};
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (right.test(player.getInventory().getItem(slot))) return slot;
		return -1;
	}

	private static boolean isWhat(ItemStack stack, GuildTask task) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		return task.what().startsWith("*") ? id.endsWith(task.what().substring(1)) : id.equals(task.what());
	}

	/** Somebody forged a thing. Ordinary work does not tell who made it, so what a guild waits for gets a note. */
	public static void made(ServerPlayer smith, ItemStack thing) {
		if (Workmanship.of(thing) == null && GuildData.of(smith).tasks().stream().anyMatch(t -> t.kind() == GuildTask.Kind.FORGE && isWhat(thing, t))) thing.set(MADE_BY, Legends.nameOf(smith));
	}

	private static Item thing(GuildTask task) { return task.kind() == GuildTask.Kind.PART ? Hunt.item(Part.valueOf(task.what())) : Purse.item(task.what()); }

	static boolean isReady(ServerPlayer player, GuildTask task) {
		return switch (task.kind()) {
			case LETTER -> true;
			case PART, SUPPLY -> Purse.count(player, thing(task)) >= task.count();
			default -> find(player, task) >= 0;
		};
	}

	/** Takes what was asked for, and pays. Null if the player does not have it. @return what the guild says */
	static String finish(ServerPlayer player, Chapter chapter, GuildTask task) {
		if (!isReady(player, task)) return null;
		String extra = "";
		if (task.kind() == GuildTask.Kind.PART || task.kind() == GuildTask.Kind.SUPPLY) {
			Purse.take(player, thing(task), task.count());
		} else if (task.kind() != GuildTask.Kind.LETTER) {
			ItemStack stack = player.getInventory().getItem(find(player, task));
			// A masterpiece stays with whoever made it.
			if (task.isTrial() && task.kind() == GuildTask.Kind.FORGE) extra = " Keep it, and wear it with pride.";
			else stack.shrink(1);
		}
		GuildData.change(player, m -> {
			m.finish(task);
			return null;
		});
		if (task.isTrial()) return rise(player, chapter, task.rank()) + extra;
		Money.give(player, Coins.silver(task.pay()));
		int id = chapter.guild().id();
		int honor = GuildData.change(player, m -> {
			GuildData.Place place = m.place(id).orElseThrow();
			m.put(new GuildData.Place(id, place.rank(), place.honor() + task.honor()));
			return place.honor() + task.honor();
		});
		Progress.did(player, Milestone.GUILD_WORK);
		if (task.kind() == GuildTask.Kind.LEDGER) extra = raid(player, chapter);
		GuildRank next = GuildData.of(player).rank(id).next();
		if (extra.isEmpty() && next != null && honor >= next.honor(chapter.guild().temper()) && honor - task.honor() < next.honor(chapter.guild().temper())) extra = " By the way, it is time that you rise. Ask me about it.";
		return "Well done. Here are " + Coins.silverWords(task.pay()) + ", and the masters will hear of it." + extra;
	}

	/** The rival's book is here. What it says is not theirs alone any more, and they will not forget who took it. */
	private static String raid(ServerPlayer player, Chapter chapter) {
		Chapter rival = GuildModule.chapter(player.level(), chapter.guild().rival());
		if (rival == null) return "";
		GuildData.change(player, m -> {
			m.ban(rival.guild().id());
			return null;
		});
		StoryModule.order(player, GuildOrder.of(GuildOrder.Kind.BLOW, chapter.guild().id())).forEach(line -> GuildModule.tell(player, line));
		Secret secret = rival.guild().secrets().stream().filter(s -> !GuildData.of(player).secrets().contains(s) && !chapter.guild().secrets().contains(s)).findFirst().orElse(null);
		if (secret != null) GuildModule.teach(player, secret, rival.guild());
		return " So that is how they do it!" + (secret == null ? "" : " Read this page before we lock it away.") + " But do not show yourself in their house again.";
	}

	/** Somebody has passed the trial for a rank. */
	private static String rise(ServerPlayer player, Chapter chapter, GuildRank rank) {
		Guild guild = chapter.guild();
		GuildData.change(player, m -> {
			m.put(new GuildData.Place(guild.id(), rank, m.place(guild.id()).map(GuildData.Place::honor).orElse(0)));
			return null;
		});
		if (rank == GuildRank.PRENTICE) {
			GuildModule.tell(player, "You are a prentice of " + guild.name() + " now.");
			Progress.did(player, Milestone.IN_GUILD);
			return "That will do. Welcome to " + guild.name() + ". Do our work, and we will teach you what others would give a lot to know.";
		}
		GuildModule.tell(player, "You are a " + rank.title() + " of " + guild.name() + " now.");
		Progress.did(player, Milestone.ROSE_IN_GUILD);
		List<Secret> secrets = guild.secrets();
		if (rank.secrets() <= secrets.size()) GuildModule.teach(player, secrets.get(rank.secrets() - 1), guild);
		return switch (rank) {
			case FELLOW -> "From today on you are a fellow. You have a voice in the council, and there is something that I have to show you.";
			case WARDEN -> "I have seen masters do worse. You are a warden now, and your voice counts for three. Come closer, this is not for everybody.";
			default -> "There is nothing left that we could teach you, except for this. You are a master, and could lead this guild.";
		};
	}
}
