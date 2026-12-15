//? if <1.21.9 {
package net.to0pa.npc_assembler.impl.backport.mannequin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
//? if >=1.20.5 {
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.world.item.component.ResolvableProfile;
//?} else {
/*import com.mojang.serialization.Dynamic;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.nbt.NbtUtils;
*///?}
import net.minecraft.network.chat.Component;
//? if >=1.20.5 {
import net.minecraft.network.chat.ComponentSerialization;
//?} else {
/*import net.minecraft.network.chat.MutableComponent;
*///?}
//? if >=1.21.6 {
/*import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
*///?}
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.to0pa.npc_assembler.NpcAssembler;
import net.to0pa.npc_assembler.impl.backport.valueio.ProblemReporter;
import net.to0pa.npc_assembler.impl.backport.valueio.TagValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.TagValueOutput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueInput;
import net.to0pa.npc_assembler.impl.backport.valueio.ValueOutput;
import net.to0pa.npc_assembler.impl.block.ItemData;
import org.jspecify.annotations.Nullable;

// Backport of vanilla's Mannequin entity (net.to0pa.npc_assembler.impl.backport.mannequin.Mannequin) from 1.21.9+, for
// versions that don't ship it.
public class Mannequin extends LivingEntity {
    protected static final EntityDataAccessor<CompoundTag> DATA_PROFILE = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.COMPOUND_TAG);
    private static final EntityDataAccessor<Byte> DATA_MAIN_ARM = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.BYTE);
    protected static final EntityDataAccessor<Byte> DATA_PLAYER_MODE_CUSTOMISATION = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_IMMOVABLE = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<Component>> DATA_DESCRIPTION = SynchedEntityData.defineId(Mannequin.class, EntityDataSerializers.OPTIONAL_COMPONENT);
    private static final byte ALL_LAYERS = (byte) Arrays.stream(PlayerModelPart.values()).mapToInt(PlayerModelPart::getMask).reduce(0, (i, j) -> i | j);
    private static final Set<Pose> VALID_POSES = Set.of(Pose.STANDING, Pose.CROUCHING, Pose.SWIMMING, Pose.FALL_FLYING, Pose.SLEEPING);
    // Hitboxes per pose, mirroring vanilla 1.21.9+'s Avatar. SetPose -> refreshDimensions picks them up.
    //? if >=1.21 {
    private static final EntityDimensions STANDING_DIMENSIONS = EntityDimensions.scalable(0.6F, 1.8F).withEyeHeight(1.62F);
    private static final EntityDimensions CROUCHING_DIMENSIONS = EntityDimensions.scalable(0.6F, 1.5F).withEyeHeight(1.27F);
    private static final EntityDimensions SWIMMING_DIMENSIONS = EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.4F);
    private static final EntityDimensions DYING_DIMENSIONS = EntityDimensions.fixed(0.2F, 0.2F).withEyeHeight(1.62F);
    //?} else {
    /*private static final EntityDimensions STANDING_DIMENSIONS = EntityDimensions.scalable(0.6F, 1.8F);
    private static final EntityDimensions CROUCHING_DIMENSIONS = EntityDimensions.scalable(0.6F, 1.5F);
    private static final EntityDimensions SWIMMING_DIMENSIONS = EntityDimensions.scalable(0.6F, 0.6F);
    private static final EntityDimensions DYING_DIMENSIONS = EntityDimensions.fixed(0.2F, 0.2F);
    *///?}
    private static final Map<Pose, EntityDimensions> POSES = Map.of(
            Pose.STANDING, STANDING_DIMENSIONS,
            Pose.CROUCHING, CROUCHING_DIMENSIONS,
            Pose.SWIMMING, SWIMMING_DIMENSIONS,
            Pose.FALL_FLYING, SWIMMING_DIMENSIONS,
            Pose.SLEEPING, SLEEPING_DIMENSIONS,
            Pose.DYING, DYING_DIMENSIONS
    );
    // Pose.CODEC only exists from 1.21.9. Below that Pose is serialized by ordinal
    public static final Codec<Pose> POSE_CODEC = Codec.INT.xmap(i -> Pose.values()[i], Pose::ordinal)
            .comapFlatMap(pose -> VALID_POSES.contains(pose) ? DataResult.success(pose) : DataResult.error(() -> "Invalid pose: " + pose), pose -> pose);
    // PlayerModelPart.CODEC only exists from 1.21.9. Below that its id string is used
    private static final Codec<PlayerModelPart> PART_CODEC = Codec.STRING.comapFlatMap(
            id -> Arrays.stream(PlayerModelPart.values()).filter(part -> part.getId().equals(id)).findFirst()
                    .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown model part: " + id)),
            PlayerModelPart::getId);
    private static final Codec<Byte> LAYERS_CODEC = PART_CODEC.listOf()
            .xmap(
                    list -> (byte) list.stream().mapToInt(PlayerModelPart::getMask).reduce(ALL_LAYERS, (i, j) -> i & ~j),
                    layers -> Arrays.stream(PlayerModelPart.values()).filter(part -> (layers & part.getMask()) == 0).toList()
            );
    //? if >=1.21 {
    private static final Codec<HumanoidArm> MAIN_ARM_CODEC = HumanoidArm.CODEC;
    //?} else {
    /*private static final Codec<HumanoidArm> MAIN_ARM_CODEC = Codec.BYTE.xmap(arm -> arm == 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT, arm -> (byte)arm.getId());
     *///?}
    //? if >=1.20.5 {
    private static final Codec<Component> COMPONENT_CODEC = ComponentSerialization.CODEC;
    //?} else {
    /*private static final Codec<Component> COMPONENT_CODEC = Codec.STRING.comapFlatMap(
        json -> {
            MutableComponent component = Component.Serializer.fromJson(json);
            return component != null ? DataResult.success(component) : DataResult.error(() -> "Invalid component: " + json);
        },
        Component.Serializer::toJson);
    *///?}
    //? if >=1.20.5 {
    public static final ResolvableProfile DEFAULT_PROFILE = new ResolvableProfile(Optional.empty(), Optional.empty(), new PropertyMap());
    private static final Codec<ResolvableProfile> PROFILE_CODEC = ResolvableProfile.CODEC;
    //?} else {
    /*public static final GameProfile DEFAULT_PROFILE = new GameProfile(Util.NIL_UUID, "");
    private static final Codec<GameProfile> PROFILE_CODEC = Codec.PASSTHROUGH.comapFlatMap(
        dynamic -> {
            Tag tag = dynamic.convert(NbtOps.INSTANCE).getValue();
            if (!(tag instanceof CompoundTag compound) || compound.isEmpty()) {
                return DataResult.error(() -> "Invalid game profile");
            }
            // also accept the 1.21.9+ profile field names (lowercase name/id), so the same
            // summon/data commands work on every version
            CompoundTag normalized = compound.copy();
            if (!normalized.contains("Name", Tag.TAG_STRING) && normalized.contains("name", Tag.TAG_STRING)) {
                normalized.putString("Name", normalized.getString("name"));
            }
            if (!normalized.hasUUID("Id") && normalized.contains("id", Tag.TAG_STRING)) {
                try {
                    normalized.putUUID("Id", UUID.fromString(normalized.getString("id")));
                } catch (IllegalArgumentException e) {
                    return DataResult.error(() -> "Invalid profile id: " + normalized.getString("id"));
                }
            }
            return Optional.ofNullable(NbtUtils.readGameProfile(normalized))
                .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Invalid game profile"));
        },
        profile -> new Dynamic<>(NbtOps.INSTANCE, NbtUtils.writeGameProfile(new CompoundTag(), profile)));
    *///?}
    public static final HumanoidArm DEFAULT_MAIN_HAND = HumanoidArm.RIGHT;
    private static final Component DEFAULT_DESCRIPTION = Component.translatable("entity.minecraft.mannequin.label");
    protected static EntityType.EntityFactory<Mannequin> constructor = Mannequin::new;
    private Component description = DEFAULT_DESCRIPTION;
    private boolean hideDescription = false;
    //? if <1.21.6 {
    // Equipment lists kept here below 1.21.6, ArmorStand-style (LivingEntity got its own only in 1.21.6).
    private final NonNullList<ItemStack> handItems = NonNullList.withSize(2, ItemStack.EMPTY);
    private final NonNullList<ItemStack> armorItems = NonNullList.withSize(4, ItemStack.EMPTY);
    //?}

    public Mannequin(EntityType<Mannequin> type, Level level) {
        super(type, level);
        this.entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, ALL_LAYERS);
    }

    public static Mannequin create(EntityType<Mannequin> type, Level level) {
        return constructor.create(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createLivingAttributes();
    }

    //? if >=1.21 {
    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PROFILE, new CompoundTag());
        builder.define(DATA_MAIN_ARM, (byte) DEFAULT_MAIN_HAND.getId());
        builder.define(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0);
        builder.define(DATA_IMMOVABLE, false);
        builder.define(DATA_DESCRIPTION, Optional.of(DEFAULT_DESCRIPTION));
    }
    //?} else {
    /*@Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_PROFILE, new CompoundTag());
        this.entityData.define(DATA_MAIN_ARM, (byte)DEFAULT_MAIN_HAND.getId());
        this.entityData.define(DATA_PLAYER_MODE_CUSTOMISATION, (byte)0);
        this.entityData.define(DATA_IMMOVABLE, false);
        this.entityData.define(DATA_DESCRIPTION, Optional.of(DEFAULT_DESCRIPTION));
    }
    *///?}

    //? if >=1.20.5 {
    protected ResolvableProfile getProfile() {
        return PROFILE_CODEC.parse(NbtOps.INSTANCE, this.entityData.get(DATA_PROFILE)).resultOrPartial(NpcAssembler.LOGGER::warn).orElse(DEFAULT_PROFILE);
    }

    private void setProfile(ResolvableProfile profile) {
        this.entityData.set(DATA_PROFILE, encodeProfile(PROFILE_CODEC, profile));
    }
    //?} else {
    /*protected GameProfile getProfile() {
        CompoundTag tag = this.entityData.get(DATA_PROFILE);
        // the synced data starts empty, before a profile is ever set
        return tag.isEmpty() ? DEFAULT_PROFILE
            : PROFILE_CODEC.parse(NbtOps.INSTANCE, tag).resultOrPartial(NpcAssembler.LOGGER::warn).orElse(DEFAULT_PROFILE);
    }

    private void setProfile(GameProfile profile) {
        this.entityData.set(DATA_PROFILE, encodeProfile(PROFILE_CODEC, profile));
    }
    *///?}

    private static <P> CompoundTag encodeProfile(Codec<P> codec, P profile) {
        return codec.encodeStart(NbtOps.INSTANCE, profile)
                .resultOrPartial(NpcAssembler.LOGGER::warn)
                .filter(CompoundTag.class::isInstance).map(CompoundTag.class::cast)
                .orElseGet(CompoundTag::new);
    }

    @Override
    public HumanoidArm getMainArm() {
        return this.entityData.get(DATA_MAIN_ARM) == 0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
    }

    public void setMainArm(HumanoidArm arm) {
        this.entityData.set(DATA_MAIN_ARM, (byte) (arm == HumanoidArm.LEFT ? 0 : 1));
    }

    public boolean isModelPartShown(PlayerModelPart part) {
        return (this.entityData.get(DATA_PLAYER_MODE_CUSTOMISATION) & part.getMask()) == part.getMask();
    }

    private boolean getImmovable() {
        return this.entityData.get(DATA_IMMOVABLE);
    }

    private void setImmovable(boolean immovable) {
        this.entityData.set(DATA_IMMOVABLE, immovable);
    }

    @Nullable
    protected Component getDescription() {
        return this.entityData.get(DATA_DESCRIPTION).orElse(null);
    }

    private void setDescription(Component description) {
        this.description = description;
        this.updateDescription();
    }

    private void setHideDescription(boolean hideDescription) {
        this.hideDescription = hideDescription;
        this.updateDescription();
    }

    private void updateDescription() {
        this.entityData.set(DATA_DESCRIPTION, this.hideDescription ? Optional.empty() : Optional.of(this.description));
    }

    //? if >=1.21 {
    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return POSES.getOrDefault(pose, STANDING_DIMENSIONS);
    }
    //?} else {
    /*@Override
    public EntityDimensions getDimensions(Pose pose) {
        return POSES.getOrDefault(pose, STANDING_DIMENSIONS).scale(this.getScale());
    }
    *///?}

    @Override
    protected boolean isImmobile() {
        return this.getImmovable() || super.isImmobile();
    }

    @Override
    public boolean isEffectiveAi() {
        return !this.getImmovable() && super.isEffectiveAi();
    }

    @Override
    public void aiStep() {
        super.aiStep();
        this.updateSwingTime();
    }

    //? if <1.21.6 {
    @Override
    public Iterable<ItemStack> getArmorSlots() {
        return this.armorItems;
    }

    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        //? if >=1.21 {
        return switch (slot.getType()) {
            case HAND -> this.handItems.get(slot.getIndex());
            case HUMANOID_ARMOR -> this.armorItems.get(slot.getIndex());
            default -> ItemStack.EMPTY;
        };
        //?} else {
        /*return switch (slot.getType()) {
            case HAND -> this.handItems.get(slot.getIndex());
            case ARMOR -> this.armorItems.get(slot.getIndex());
            default -> ItemStack.EMPTY;
        };
        *///?}
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        this.verifyEquippedItem(stack);
        //? if >=1.21 {
        switch (slot.getType()) {
            case HAND -> this.onEquipItem(slot, this.handItems.set(slot.getIndex(), stack), stack);
            case HUMANOID_ARMOR -> this.onEquipItem(slot, this.armorItems.set(slot.getIndex(), stack), stack);
            default -> {}
        }
        //?} else {
        /*switch (slot.getType()) {
            case HAND -> this.onEquipItem(slot, this.handItems.set(slot.getIndex(), stack), stack);
            case ARMOR -> this.onEquipItem(slot, this.armorItems.set(slot.getIndex(), stack), stack);
        }
        *///?}
    }
    //?}

    //? if >=1.21.6 {
    /*@Override
    public <T> T get(DataComponentType<? extends T> type) {
        return type == DataComponents.PROFILE
            ? castComponentValue((DataComponentType<T>)type, this.getProfile())
            : super.get(type);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter getter) {
        this.applyImplicitComponentIfPresent(getter, DataComponents.PROFILE);
        super.applyImplicitComponents(getter);
    }

    @Override
    protected <T> boolean applyImplicitComponent(DataComponentType<T> type, T value) {
        if (type == DataComponents.PROFILE) {
            this.setProfile(castComponentValue(DataComponents.PROFILE, value));
            return true;
        } else {
            return super.applyImplicitComponent(type, value);
        }
    }
    *///?}

    //? if >=1.21.6 {
    /*@Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        this.save(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.load(input);
    }
    *///?} else {
    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        this.saveEquipment(tag);
        TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, this.level().registryAccess());
        this.save(output);
        tag.merge(output.buildResult());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.loadEquipment(tag);
        this.load(TagValueInput.create(ProblemReporter.DISCARDING, this.level().registryAccess(), tag));
    }
    //?}

    private void save(ValueOutput output) {
        output.store("profile", PROFILE_CODEC, this.getProfile());
        output.store("hidden_layers", LAYERS_CODEC, this.entityData.get(DATA_PLAYER_MODE_CUSTOMISATION));
        output.store("main_hand", MAIN_ARM_CODEC, this.getMainArm());
        output.store("pose", POSE_CODEC, this.getPose());
        output.putBoolean("immovable", this.getImmovable());
        Component description = this.getDescription();
        if (description != null) {
            if (!description.equals(DEFAULT_DESCRIPTION)) {
                output.store("description", COMPONENT_CODEC, description);
            }
        } else {
            output.putBoolean("hide_description", true);
        }
    }

    private void load(ValueInput input) {
        input.read("profile", PROFILE_CODEC).ifPresent(this::setProfile);
        this.entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, input.read("hidden_layers", LAYERS_CODEC).orElse(ALL_LAYERS));
        this.setMainArm(input.read("main_hand", MAIN_ARM_CODEC).orElse(DEFAULT_MAIN_HAND));
        this.setPose(input.read("pose", POSE_CODEC).orElse(Pose.STANDING));
        this.setImmovable(input.getBooleanOr("immovable", false));
        this.setHideDescription(input.getBooleanOr("hide_description", false));
        this.setDescription(input.read("description", COMPONENT_CODEC).orElse(DEFAULT_DESCRIPTION));
    }

    //? if <1.21.6 {
    private void saveEquipment(CompoundTag tag) {
        // empty stacks save as an empty compound (same as vanilla's ArmorStand), so the slot indices stay stable
        ListTag armor = new ListTag();
        for (ItemStack stack : this.armorItems) {
            armor.add(ItemData.save(stack, this.level().registryAccess()).orElseGet(CompoundTag::new));
        }
        tag.put("ArmorItems", armor);
        ListTag hands = new ListTag();
        for (ItemStack stack : this.handItems) {
            hands.add(ItemData.save(stack, this.level().registryAccess()).orElseGet(CompoundTag::new));
        }
        tag.put("HandItems", hands);
    }

    private void loadEquipment(CompoundTag tag) {
        if (tag.contains("ArmorItems", Tag.TAG_LIST)) {
            ListTag armor = tag.getList("ArmorItems", Tag.TAG_COMPOUND);
            for (int i = 0; i < this.armorItems.size(); i++) {
                this.armorItems.set(i, ItemData.load(armor.getCompound(i), this.level().registryAccess()));
            }
        }
        if (tag.contains("HandItems", Tag.TAG_LIST)) {
            ListTag hands = tag.getList("HandItems", Tag.TAG_COMPOUND);
            for (int i = 0; i < this.handItems.size(); i++) {
                this.handItems.set(i, ItemData.load(hands.getCompound(i), this.level().registryAccess()));
            }
        }
    }
    //?}
}
//?}
