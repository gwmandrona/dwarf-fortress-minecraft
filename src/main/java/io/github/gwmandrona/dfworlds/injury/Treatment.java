package io.github.gwmandrona.dfworlds.injury;

import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What people can do about wounds, with ordinary things from the wild or with a healer. */
public final class Treatment {
	/** What a healer asks for each wound. */
	public static final int SILVER_PER_WOUND = Prices.WOUND;
	private static final int PRACTICE = 100;

	/** The player wants to treat a wound of their own. */
	public record Request(BodyPart part, Wound.Kind kind) implements CustomPacketPayload {
		public static final Type<Request> TYPE = new Type<>(Injuries.id("treat_wound"));
		public static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of((buffer, request) -> {
			buffer.writeEnum(request.part);
			buffer.writeEnum(request.kind);
		}, buffer -> new Request(buffer.readEnum(BodyPart.class), buffer.readEnum(Wound.Kind.class)));

		@Override
		public Type<Request> type() {
			return TYPE;
		}
	}

	private record Material(Predicate<ItemStack> test, int count) {
		boolean isIn(Player player) {
			return player.getInventory().clearOrCountMatchingItems(test, true, 0, player.inventoryMenu.getCraftSlots()) >= count;
		}

		void take(Player player) {
			player.getInventory().clearOrCountMatchingItems(test, false, count, player.inventoryMenu.getCraftSlots());
			player.inventoryMenu.broadcastChanges();
		}
	}

	/** Any of these will do. */
	private static final List<Material> DRESSINGS = List.of(new Material(s -> s.is(ItemTags.WOOL), 1),
		new Material(s -> s.is(Items.STRING), 2), new Material(s -> s.is(Items.PAPER), 2));
	private static final Material SPLINT = new Material(s -> s.is(Items.STICK), 2);

	private Treatment() {
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Request.TYPE, Request.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Request.TYPE, (request, context) -> {
			ServerPlayer player = context.player();
			Injuries.of(player).untreated().stream().filter(w -> w.part() == request.part() && w.kind() == request.kind()).findFirst()
				.ifPresent(wound -> treat(player, player, wound));
		});
	}

	/** Whether the player carries what it takes. Works on the server and the client. */
	public static boolean canTreat(Player player, Wound wound) {
		return DRESSINGS.stream().anyMatch(m -> m.isIn(player)) && (wound.kind() == Wound.Kind.CUT || SPLINT.isIn(player));
	}

	/** Treats one wound with things from the player's inventory. Returns false if they lack them. */
	private static boolean treat(ServerPlayer player, LivingEntity patient, Wound wound) {
		if (!player.isAlive() || !patient.isAlive() || !canTreat(player, wound)) {
			return false;
		}
		DRESSINGS.stream().filter(m -> m.isIn(player)).findFirst().orElseThrow().take(player);
		if (wound.kind() == Wound.Kind.FRACTURE) {
			SPLINT.take(player);
		}
		Injuries.set(patient, Injuries.of(patient).dress(wound.part(), wound.kind(), PlayerSkills.of(player).bonus(Skill.WOUND_DRESSER)));
		PlayerSkills.practice(player, Skill.WOUND_DRESSER, PRACTICE);
		patient.level().playSound(null, patient.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 1.2F);
		return true;
	}

	/** Treats every wound the player has the materials for, bleeding ones first. Returns how many. */
	public static int treatAll(ServerPlayer player, LivingEntity patient) {
		int treated = 0;
		List<Wound> wounds = Injuries.of(patient).untreated().stream()
			.sorted((a, b) -> Boolean.compare(b.isBleeding(), a.isBleeding())).toList();
		for (Wound wound : wounds) {
			if (treat(player, patient, wound)) {
				treated++;
			}
		}
		return treated;
	}

	/** How many wounds of the player and the companions nearby a healer could help with. */
	public static int forHealer(ServerPlayer player) {
		return healable(Injuries.of(player)) + Injuries.company(player).stream().mapToInt(c -> healable(Injuries.of(c))).sum();
	}

	private static int healable(Wounds wounds) {
		return wounds.needHealer() ? wounds.list().size() : 0;
	}

	/** A healer sees to the player and the companions nearby. */
	public static void healerTreats(ServerPlayer player) {
		Injuries.set(player, Injuries.of(player).underHealer());
		Injuries.company(player).forEach(companion -> Injuries.set(companion, Injuries.of(companion).underHealer()));
	}
}
