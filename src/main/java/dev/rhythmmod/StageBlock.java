package dev.rhythmmod;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/** The Rhythm Stage (use it to open the song menu: the band plays behind it, facing the way it faces) and the speaker, which just looks good. */
public class StageBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<StageBlock> CODEC = simpleCodec(p -> new StageBlock(p, true));
    private final boolean opens;
    public StageBlock(Properties p, boolean opens) { super(p); this.opens = opens; registerDefaultState(stateDefinition.any().setValue(FACING, net.minecraft.core.Direction.NORTH)); }
    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!opens) return InteractionResult.PASS;
        if (level.isClientSide) RhythmMod.openMenu.open(null, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
