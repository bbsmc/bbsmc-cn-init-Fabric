package net.bbsmc.cninit.mixin.client;

import net.bbsmc.cninit.client.BbsmcCnInitClient;
import net.minecraft.resource.ResourcePackManager;
import net.minecraft.resource.ResourcePackProfile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.List;

/**
 * 在资源加载之前就把汉化包排到最高优先级，免得进了标题界面再整套重载一遍。
 * 有些模组的包是强制启用、固定插在最上面的，只改 options 里的顺序压不过它们。
 * 不注入 buildEnabledProfiles：有的模组会在那里提前返回，后面的注入就不执行了。
 */
@Mixin(value = ResourcePackManager.class, priority = 2000)
public class PackRepositoryMixin {

    @Shadow
    private List<ResourcePackProfile> enabled;

    @Inject(method = "scanPacks", at = @At("TAIL"))
    private void bbsmcPromoteOnReload(CallbackInfo ci) {
        this.enabled = BbsmcCnInitClient.promoteLanguagePacks(this.enabled);
    }

    @Inject(method = "setEnabledProfiles", at = @At("TAIL"))
    private void bbsmcPromoteOnSetSelected(Collection<String> ids, CallbackInfo ci) {
        this.enabled = BbsmcCnInitClient.promoteLanguagePacks(this.enabled);
    }
}
