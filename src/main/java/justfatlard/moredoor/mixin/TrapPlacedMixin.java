package justfatlard.moredoor.mixin;

import justfatlard.moredoor.TrapBank;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A trapdoor set down joins the hatch beside it, and is not the one that stood there before. */
@Mixin(Block.class)
public abstract class TrapPlacedMixin {

	@Inject(method = "setPlacedBy", at = @At("HEAD"))
	private void moredoor$joinTheHatchBeside(Level level, BlockPos pos, BlockState state, LivingEntity by,
			ItemStack stack, CallbackInfo callback) {
		if (level instanceof ServerLevel server && state.getBlock() instanceof TrapDoorBlock) TrapBank.placed(server, pos, state);
	}
}
