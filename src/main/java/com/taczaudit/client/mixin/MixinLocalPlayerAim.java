package com.taczaudit.client.mixin;

import com.tacz.guns.client.gameplay.LocalPlayerAim;
import com.taczaudit.client.NativeBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LocalPlayerAim.class)
public abstract class MixinLocalPlayerAim {
    // 修改 aim(boolean) 自身的入参：非静态方法 slot 0 = this，slot 1 = 第一个参数。
    // 不能用 @ModifyArg —— 它只改“方法调用”的实参，在 HEAD 处会匹配到非 INVOKE 指令而崩溃。
    @ModifyVariable(method = "aim", at = @At("HEAD"), index = 1)
    private boolean taczaudit$forceAim(boolean isAim) {
        return NativeBridge.forceAim(isAim ? 1 : 0);
    }
}
