//? if <1.21.9 {
package net.to0pa.npc_assembler.client.impl.backport.mannequin;

import com.mojang.authlib.GameProfile;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin;
//? if >=1.21 {
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
//?} else {
/*import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.SkinManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
*///?}

// Client counterpart of the backported Mannequin: resolves the skin profile to a player skin.
public class ClientMannequin extends Mannequin {
    //? if >=1.21 {
    private CompletableFuture<PlayerSkin> skinLookup;
    private PlayerSkin skin = new PlayerSkin(DefaultPlayerSkin.getDefaultTexture(), "", null, null, PlayerSkin.Model.WIDE, false);
    //?} else {
    /*private ResourceLocation skinTexture = DefaultPlayerSkin.getDefaultSkin();
    private boolean slim;
    *///?}

    public ClientMannequin(EntityType<Mannequin> type, Level level) {
        super(type, level);
    }

    // Called once from client init. Makes the entity factory build ClientMannequins on the client.
    public static void registerConstructorOverride() {
        constructor = (type, level) -> level instanceof ClientLevel ? new ClientMannequin(type, level) : new Mannequin(type, level);
    }

    @Override
    public void tick() {
        super.tick();
        //? if >=1.21 {
        if (this.skinLookup != null && this.skinLookup.isDone()) {
            try {
                this.skin = this.skinLookup.join();
            } catch (Exception exception) {
                NpcAssembler.LOGGER.error("Error when trying to look up skin", exception);
            }
            this.skinLookup = null;
        }
        //?}
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (accessor == DATA_PROFILE) {
            this.updateSkin();
        }
    }

    private GameProfile skinProfile() {
        //? if >=1.20.5 {
        return this.getProfile().gameProfile();
        //?} else {
        /*return this.getProfile();
         *///?}
    }

    private void updateSkin() {
        //? if >=1.21 {
        if (this.skinLookup != null) {
            this.skinLookup.cancel(false);
            this.skinLookup = null;
        }
        this.skinLookup = this.getProfile().resolve()
                .thenCompose(profile -> Minecraft.getInstance().getSkinManager().getOrLoad(profile.gameProfile()));
        //?} else {
        /*GameProfile profile = this.skinProfile();
        SkinManager skins = Minecraft.getInstance().getSkinManager();
        this.skinTexture = skins.getInsecureSkinLocation(profile);
        this.slim = profile.getId() != null && "slim".equals(DefaultPlayerSkin.getSkinModelName(profile.getId()));
        // resolve name-only profiles first. RegisterSkins NPEs on a null profile id
        SkullBlockEntity.updateGameprofile(profile, resolved -> skins.registerSkins(resolved, (type, location, texture) -> Minecraft.getInstance().execute(() -> {
            if (type == MinecraftProfileTexture.Type.SKIN) {
                this.skinTexture = location;
                this.slim = "slim".equals(texture.getMetadata("model"));
            }
        }), false));
        *///?}
    }

    //? if >=1.21 {
    public PlayerSkin getSkin() {
        return this.skin;
    }
    //?} else {
    /*public ResourceLocation getSkinTexture() {
        return this.skinTexture;
    }
    *///?}

    // Whether the resolved skin uses the slim ("Alex") model (vanilla's PlayerModelType lookup).
    public boolean isSlim() {
        //? if >=1.21 {
        return this.getSkin().model() == PlayerSkin.Model.SLIM;
        //?} else {
        /*return this.slim;
         *///?}
    }
}
//?}
