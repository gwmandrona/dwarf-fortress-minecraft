package io.github.gwmandrona.dfworlds.fighting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Special moves, the masters who teach them, and enemies who know some. Keeps what each player has learned. */
public final class Fighting {
	private static final TagKey<Item> DAGGERS = tag("daggers"), GREATSWORDS = tag("greatswords"), HAMMERS = tag("war_hammers"), FLAILS = tag("flails");

	private static final Codec<Training.Pupil> PUPIL = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("lessons").forGetter(Training.Pupil::lessons),
		Codec.BOOL.optionalFieldOf("accepted", false).forGetter(Training.Pupil::accepted), Codec.INT.optionalFieldOf("done", 0).forGetter(Training.Pupil::done)).apply(i, Training.Pupil::new));
	private static final Codec<Training.Choice> CHOICE = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.optionalFieldOf("first").forGetter(c -> Optional.ofNullable(c.first()).map(Move::name)), Codec.STRING.optionalFieldOf("second").forGetter(c -> Optional.ofNullable(c.second()).map(Move::name)),
		Codec.STRING.optionalFieldOf("stance").forGetter(c -> Optional.ofNullable(c.stance()).map(Stance::name))
	).apply(i, (first, second, stance) -> new Training.Choice(first.map(n -> find(Move.values(), n)).orElse(null), second.map(n -> find(Move.values(), n)).orElse(null), stance.map(n -> find(Stance.values(), n)).orElse(null))));

	/** What is saved is read by name, so that a later version can drop something without breaking a save. */
	static final Codec<Training> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), PUPIL).optionalFieldOf("schools", Map.of()).forGetter(Training::schools),
		Codec.INT.listOf().optionalFieldOf("heard", List.of()).forGetter(t -> List.copyOf(t.heard())),
		names(Move::name).optionalFieldOf("moves", List.of()).forGetter(t -> List.copyOf(t.moves())),
		Codec.STRING.listOf().optionalFieldOf("stances", List.of()).forGetter(t -> t.stances().stream().map(Stance::name).toList()),
		counts().optionalFieldOf("uses", Map.of()).forGetter(t -> byName(t.uses())), counts().optionalFieldOf("reads", Map.of()).forGetter(t -> byName(t.reads())),
		Codec.unboundedMap(Codec.STRING, CHOICE).optionalFieldOf("choices", Map.of()).forGetter(t -> byName(t.choices()))
	).apply(i, (schools, heard, moves, stances, uses, reads, choices) -> new Training(schools, new LinkedHashSet<>(heard), new HashSet<>(moves),
		new HashSet<>(stances.stream().map(n -> find(Stance.values(), n)).filter(Objects::nonNull).toList()), known(Move.values(), uses), known(Move.values(), reads), known(Weapon.values(), choices))));

	private static final AttachmentType<Training> TRAINING = AttachmentRegistry.create(id("moves"), builder -> builder.persistent(CODEC).copyOnDeath());
	private static final Map<DfWorld, Schools> SCHOOLS = new WeakHashMap<>();

	private Fighting() {
	}

	/** Called once when the mod starts, before anything that asks for an item. */
	public static void initItems() {
		ManualItem.init();
	}

	/** Called once when the mod starts. */
	public static void init() {
		FightingPayloads.register();
		Techniques.init();
		Combatants.init();
		Foes.init();
		Duels.init();
		Masters.init();
		FightingCommands.init();
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	private static TagKey<Item> tag(String name) {
		return TagKey.create(Registries.ITEM, id(name));
	}

	private static Codec<List<Move>> names(Function<Move, String> name) {
		return Codec.STRING.listOf().xmap(all -> all.stream().map(n -> find(Move.values(), n)).filter(Objects::nonNull).toList(), all -> all.stream().map(name).toList());
	}

	private static Codec<Map<String, Integer>> counts() {
		return Codec.unboundedMap(Codec.STRING, Codec.INT);
	}

	private static <E extends Enum<E>, T> Map<String, T> byName(Map<E, T> map) {
		return map.entrySet().stream().collect(java.util.stream.Collectors.toMap(e -> e.getKey().name(), Map.Entry::getValue));
	}

	private static <E extends Enum<E>, T> Map<E, T> known(E[] values, Map<String, T> map) {
		return map.entrySet().stream().filter(e -> find(values, e.getKey()) != null).collect(java.util.stream.Collectors.toMap(e -> find(values, e.getKey()), Map.Entry::getValue));
	}

	static <E extends Enum<E>> E find(E[] values, String name) {
		return Arrays.stream(values).filter(value -> value.name().equals(name)).findFirst().orElse(null);
	}

	// --- What a player knows ---------------------------------------------------------------------------------------------

	/** A copy, so that changes only count through {@link #change}. */
	public static Training of(ServerPlayer player) {
		return peek(player).copy();
	}

	/** For looking only. */
	static Training peek(ServerPlayer player) {
		return player.getAttachedOrElse(TRAINING, NOTHING);
	}

	private static final Training NOTHING = new Training();

	public static void change(ServerPlayer player, Consumer<Training> change) {
		Training next = of(player);
		change.accept(next);
		player.setAttached(TRAINING, next);
		Combatants.of(player).untold = true;
	}

	/** For the next character. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(TRAINING);
		Combatants.of(player).untold = true;
	}

	// --- The world's styles ------------------------------------------------------------------------------------------------

	/** Always those of the export, whatever has happened since. */
	public static Schools schools(ServerLevel level) {
		return StoryModule.exportOf(Underworld.landOf(level)).map(story -> SCHOOLS.computeIfAbsent(story.world(), world -> Schools.of(story.history()))).orElse(Schools.NONE);
	}

	// --- Weapons ---------------------------------------------------------------------------------------------------------

	/** Null for things that no style is for. */
	public static Weapon weaponOf(ItemStack held) {
		if (held.isEmpty()) {
			return Weapon.FISTS;
		}
		if (held.is(DAGGERS)) {
			return Weapon.DAGGER;
		}
		if (held.is(GREATSWORDS)) {
			return Weapon.GREATSWORD;
		}
		if (Blows.isHalberd(held)) {
			return Weapon.HALBERD;
		}
		if (held.is(HAMMERS)) {
			return Weapon.HAMMER;
		}
		if (held.is(FLAILS)) {
			return Weapon.FLAIL;
		}
		if (held.is(ItemTags.SWORDS)) {
			return Weapon.SWORD;
		}
		if (held.is(ItemTags.AXES)) {
			return Weapon.AXE;
		}
		if (held.is(ItemTags.SPEARS) || held.is(Items.TRIDENT)) {
			return Weapon.SPEAR;
		}
		return held.is(Items.MACE) ? Weapon.MACE : held.is(Items.BOW) ? Weapon.BOW : held.is(Items.CROSSBOW) ? Weapon.CROSSBOW : isShield(held) ? Weapon.SHIELD : null;
	}

	/** Greatswords can block, too, but they are no shields. */
	private static boolean isShield(ItemStack held) {
		return held.has(DataComponents.BLOCKS_ATTACKS) && !held.is(GREATSWORDS);
	}

	/** What the next move is done with: the shield while it is raised, and otherwise what is in the main hand. */
	public static Weapon weaponOf(LivingEntity fighter) {
		return fighter.isUsingItem() && isShield(fighter.getUseItem()) ? Weapon.SHIELD : weaponOf(fighter.getMainHandItem());
	}

	/** Such as a sword, for showing what a style is for. */
	public static ItemStack sample(Weapon weapon) {
		return new ItemStack(switch (weapon) {
			case SWORD -> Items.IRON_SWORD;
			case DAGGER -> Metals.item("iron_dagger");
			case GREATSWORD -> Metals.item("iron_greatsword");
			case AXE -> Items.IRON_AXE;
			case HALBERD -> Metals.item("iron_halberd");
			case SPEAR -> Items.IRON_SPEAR;
			case MACE -> Items.MACE;
			case HAMMER -> Metals.item("iron_war_hammer");
			case FLAIL -> Metals.item("iron_flail");
			case FISTS -> Items.LEATHER;
			case BOW -> Items.BOW;
			case CROSSBOW -> Items.CROSSBOW;
			case SHIELD -> Items.SHIELD;
		});
	}
}
