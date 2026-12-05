package com.taczaudit.client.mixin;

import com.tacz.guns.api.entity.ShootResult;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.gameplay.LocalPlayerDataHolder;
import com.tacz.guns.client.gameplay.LocalPlayerShoot;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.taczaudit.client.NativeBridge;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayerShoot.class)
public abstract class MixinLocalPlayerShoot {
    @Inject(method = "shoot", at = @At("HEAD"), cancellable = true)
    private void taczaudit$onShootHead(CallbackInfoReturnable<ShootResult> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        LocalPlayerDataHolder data =
                IClientPlayerGunOperator.fromLocalPlayer(mc.player).getDataHolder();
        long base = data == null ? -1L : data.clientBaseTimestamp;
        ItemStack stack = mc.player.getMainHandItem();
        boolean hasGun = stack.getItem() instanceof IGun;
        byte[] ctx = NativeBridge.packCtx(System.currentTimeMillis(),
                mc.player.isDeadOrDying(), mc.player.isSprinting(), 0f,
                mc.player.getX(), mc.player.getY(), mc.player.getZ(),
                -1, hasGun, -1, base,
                mc.player.getYRot(), mc.player.getXRot(), mc.player.getHealth());
        if (NativeBridge.localTick(ctx) != 0) {
            cir.setReturnValue(ShootResult.SUCCESS);
            cir.cancel();
        }
    }
}
