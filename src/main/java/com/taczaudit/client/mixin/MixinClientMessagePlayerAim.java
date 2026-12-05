package com.taczaudit.client.mixin;

import com.tacz.guns.network.message.ClientMessagePlayerAim;
import com.taczaudit.client.NativeBridge;
import net.minecraft.network.FriendlyByteBuf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientMessagePlayerAim.class)
public abstract class MixinClientMessagePlayerAim {
    /**
     * 双保险：即使上游发了 aim=false，编码时也强制写成 true，
     * 让服务端 LivingEntityAim 永远处于瞄准状态，aimingProgress 拉满。
     */
    @Inject(method = "encode", at = @At("HEAD"), cancellable = true)
    private static void taczaudit$forceAimEncode(ClientMessagePlayerAim message, FriendlyByteBuf buf, CallbackInfo ci) {
        if (NativeBridge.forceAim(0)) {
            buf.writeBoolean(true);
            ci.cancel();
        }
    }
}
