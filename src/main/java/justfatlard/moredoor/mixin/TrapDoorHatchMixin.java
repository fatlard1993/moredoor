package justfatlard.moredoor.mixin;

import justfatlard.moredoor.TrapBank;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A trapdoor is a square of a hatch: whatever opens one, a signal, a gust, another mod, opens the
 * hatch, and one laid against a hatch hangs the way it does. A trapdoor by itself stays vanilla's.
 */
@Mixin(TrapDoorBlock.class)
public abstract class TrapDoorHatchMixin {

	@Inject(method = "toggle", at = @At("HEAD"), cancellable = true)
	private void moredoor$turnTheWholeHatch(BlockState state, Level level, BlockPos pos, @Nullable Player player, CallbackInfo callback) {
		if (level instanceof ServerLevel server && TrapBank.toggled(server, pos, state, player)) callback.cancel();
	}

	@Inject(method = "neighborChanged", at = @At("HEAD"), cancellable = true)
	private void moredoor$signalReachesTheHatch(BlockState state, Level level, BlockPos pos, Block block,
			@Nullable Orientation orientation, boolean movedByPiston, CallbackInfo callback) {
		if (level instanceof ServerLevel server && TrapBank.powerChanged(server, pos, state)) callback.cancel();
	}

	@Inject(method = "getStateForPlacement", at = @At("RETURN"), cancellable = true)
	private void moredoor$hangLikeTheHatch(BlockPlaceContext context, CallbackInfoReturnable<BlockState> back) {
		if (back.getReturnValue() != null) back.setReturnValue(TrapBank.hungLikeNeighbours(context, back.getReturnValue()));
	}
}
