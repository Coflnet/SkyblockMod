package com.coflnet.mixin;

import CoflCore.network.WSClientWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * {@code /cofl connect} stops the old socket and opens the new one through this method. Only
 * startConnection clears the stop request, so without this the core takes every later drop of the
 * new socket for a manual stop and never reconnects.
 */
@Mixin(value = WSClientWrapper.class, remap = false)
public class ReconnectAfterConnectMixin {
    @Shadow private volatile boolean wantToStop;

    @Inject(method = "initializeNewSocketWithFallback", at = @At("HEAD"))
    private void coflnet$clearStopRequest(String uri, String username, CallbackInfoReturnable<Boolean> cir) {
        wantToStop = false;
    }
}
