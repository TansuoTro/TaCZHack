package com.taczaudit.client.mixin;

import com.tacz.guns.client.event.CameraSetupEvent;
import com.taczaudit.client.NativeBridge;
import net.minecraftforge.client.event.ViewportEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CameraSetupEvent.class)
public abstract class MixinCameraSetupEvent {
    /**
     * TACZ 的后坐力不是纯视觉：applyCameraRecoil 会直接修改 player 的 XRot/YRot，
     * 而服务端射击方向取自 entity.getXRot()/getYRot()。取消它即可让后续子弹不随之后抬。
     */
    @Inject(method = "applyCameraRecoil", at = @At("HEAD"), cancellable = true)
    private static void taczaudit$noRecoil(ViewportEvent.ComputeCameraAngles event, CallbackInfo ci) {
        if (NativeBridge.noRecoil()) {
            ci.cancel();
        }
    }
}
