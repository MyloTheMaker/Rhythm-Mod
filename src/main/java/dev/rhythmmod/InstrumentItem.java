package dev.rhythmmod;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Use it to pick a song with this instrument in your hands. */
public class InstrumentItem extends Item {
    public final String id;
    public InstrumentItem(String id, Properties p) { super(p); this.id = id; }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) RhythmMod.openMenu.open(id, null);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext c, List<Component> lines, TooltipFlag flag) { lines.add(Component.literal("Use to play a song").withStyle(ChatFormatting.GRAY)); }
}
