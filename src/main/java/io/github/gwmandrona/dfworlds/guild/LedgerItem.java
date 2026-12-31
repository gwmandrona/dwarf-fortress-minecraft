package io.github.gwmandrona.dfworlds.guild;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A guild's book of secrets, written so that only people of a guild can make sense of it. */
public final class LedgerItem extends Item {
	public record Owner(int guild, String name) {
		static final Codec<Owner> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("guild").forGetter(Owner::guild), Codec.STRING.fieldOf("name").forGetter(Owner::name)).apply(i, Owner::new));
	}

	public static final DataComponentType<Owner> TYPE = DataComponentType.<Owner>builder().persistent(Owner.CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Owner.CODEC)).build();

	LedgerItem(Properties properties) { super(properties); }

	static ItemStack of(Guild guild) {
		ItemStack stack = new ItemStack(GuildModule.LEDGER);
		stack.set(TYPE, new Owner(guild.id(), guild.name()));
		return stack;
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
		Owner owner = stack.get(TYPE);
		if (owner != null) lines.accept(Component.literal("Belongs to " + owner.name()).withStyle(ChatFormatting.GRAY));
	}
}
