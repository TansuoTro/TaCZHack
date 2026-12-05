package com.taczaudit.client.mixin;

import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.gameplay.LocalPlayerDraw;
import com.taczaudit.client.NativeBridge;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 快速换枪：QUICKDRAW 开启时把客户端拔枪/收枪动画时长压到 0。
 *
 * 只改客户端视觉动画时长（getDrawTime），不碰服务端 drawTimestamp，
 * 因此不会像旧版"狂发 draw 包"那样把服务端 draw cooldown 推到未来导致永久 IS_DRAWING。
 */
@Mixin(LocalPlayerDraw.class)
public abstract class MixinLocalPlayerDraw {
    @Inject(method = "getDrawTime", at = @At("HEAD"), cancellable = true)
    private void taczaudit$fastDraw(ItemStack stack, IGun gun, long delta,
                                    CallbackInfoReturnable<Long> cir) {
        if (NativeBridge.quickDraw()) {
            cir.setReturnValue(0L);
        }
    }
}
