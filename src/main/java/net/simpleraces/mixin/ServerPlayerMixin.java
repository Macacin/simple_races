package net.simpleraces.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.simpleraces.network.SimpleracesModVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
    @ModifyConstant(
            method = {"checkMovementStatistics(DDD)V", "m_36378_(DDD)V"},
            constant = @Constant(floatValue = 0.1F),
            require = 1,
            remap = false
    )
    private float simpleraces$skipHumanSprintExhaustion(float multiplier) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        return SimpleracesModVariables.getPlayerVariables(player).human ? 0.0F : multiplier;
    }
}
