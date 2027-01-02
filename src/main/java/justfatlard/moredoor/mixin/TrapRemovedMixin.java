package justfatlard.moredoor.mixin;

import justfatlard.moredoor.TrapSwings;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A trapdoor gone is no longer part of its hatch, however it went: broken, blown up, or pushed by a
 * piston. Copper that weathers or is scraped becomes another block and is still the same trapdoor.
 */
@Mixin(BlockBehaviour.class)
public abstract class TrapRemovedMixin {

	@Inject(method = "affectNeighborsAfterRemoval", at = @At("HEAD"))
	private void moredoor$forgetTheTrapdoor(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston,
			CallbackInfo callback) {
		if (!(state.getBlock() instanceof TrapDoorBlock)) return;
		if (level.getBlockState(pos).getBlock() instanceof TrapDoorBlock) return;
		TrapSwings.get(level).forget(pos);
	}
}
