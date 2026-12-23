package net.to0pa.npc_assembler.client.mixin;

import com.mojang.authlib.minecraft.MinecraftSessionService;
import dev.kikugie.fletching_table.mixin.MixinEnvironment;
import net.minecraft.client.Minecraft;
//? if >=1.21.9 {
/*import net.minecraft.server.Services;
*///?}
import net.to0pa.npc_assembler.client.impl.AnySkinUrls;
import org.jetbrains.annotations.ApiStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

// Gives the skin manager a session service that also loads skins from links outside textures.minecraft.net
// (see AnySkinUrls). Done here rather than in authlib, which Forge and NeoForge load where mixins can't reach.
@ApiStatus.Internal
@MixinEnvironment(type = MixinEnvironment.Env.CLIENT)
@Mixin(Minecraft.class)
abstract class MinecraftSkinUrlMixin {
    //? if >=1.21.9 {
    /*@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/SkinManager;<init>(Ljava/nio/file/Path;Lnet/minecraft/server/Services;Lnet/minecraft/client/renderer/texture/SkinTextureDownloader;Ljava/util/concurrent/Executor;)V"), index = 1)
    private Services npc_assembler$loadSkinsFromAnyLink(Services services) {
        return new Services(AnySkinUrls.wrap(services.sessionService()), services.servicesKeySet(), services.profileRepository(),
                services.nameToIdCache(), services.profileResolver());
    }
    *///?} else {
    //? if >=1.20.2 {
    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/SkinManager;<init>(Lnet/minecraft/client/renderer/texture/TextureManager;Ljava/nio/file/Path;Lcom/mojang/authlib/minecraft/MinecraftSessionService;Ljava/util/concurrent/Executor;)V"), index = 2)
    //?} else {
    /*@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/SkinManager;<init>(Lnet/minecraft/client/renderer/texture/TextureManager;Ljava/io/File;Lcom/mojang/authlib/minecraft/MinecraftSessionService;)V"), index = 2)
    *///?}
    private MinecraftSessionService npc_assembler$loadSkinsFromAnyLink(MinecraftSessionService service) {
        return AnySkinUrls.wrap(service);
    }
    //?}
}
