package com.beyondthecosmos.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.mojang.serialization.Codec;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The space suit's items: its four pieces. */
public final class SuitContent {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, BeyondTheCosmos.MOD_ID);
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS = DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, BeyondTheCosmos.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> OXYGEN = COMPONENTS.register("oxygen",
            () -> DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PROPELLANT = COMPONENTS.register("propellant",
            () -> DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> TANKS = COMPONENTS.register("tanks",
            () -> DataComponentType.<Integer>builder().persistent(ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HEAT_LINER = COMPONENTS.register("heat_liner",
            () -> DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> FUSION_PACK = COMPONENTS.register("fusion_pack",
            () -> DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL).build());

    public static final Holder<ArmorMaterial> MATERIAL = MATERIALS.register("space_suit", () -> {
        var defense = new EnumMap<ArmorItem.Type, Integer>(ArmorItem.Type.class);
        defense.put(ArmorItem.Type.BOOTS, 1);
        defense.put(ArmorItem.Type.LEGGINGS, 2);
        defense.put(ArmorItem.Type.CHESTPLATE, 3);
        defense.put(ArmorItem.Type.HELMET, 1);
        defense.put(ArmorItem.Type.BODY, 3);
        return new ArmorMaterial(defense, 9, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(Items.WHITE_WOOL),
                List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "space_suit"))), 0, 0);
    });
    private static final int WEAR = 15;

    public static final DeferredItem<SpaceSuitItem> HELMET = ITEMS.register("space_suit_helmet",
            () -> new SpaceSuitItem(ArmorItem.Type.HELMET, new Item.Properties().durability(ArmorItem.Type.HELMET.getDurability(WEAR))));
    public static final DeferredItem<SpaceSuitItem> TORSO = ITEMS.register("space_suit_torso",
            () -> new SpaceSuitItem(ArmorItem.Type.CHESTPLATE, new Item.Properties().durability(ArmorItem.Type.CHESTPLATE.getDurability(WEAR))
                    .component(OXYGEN, Suit.OXYGEN_FULL).component(PROPELLANT, Suit.PROPELLANT_FULL)));
    public static final DeferredItem<SpaceSuitItem> LEGS = ITEMS.register("space_suit_legs",
            () -> new SpaceSuitItem(ArmorItem.Type.LEGGINGS, new Item.Properties().durability(ArmorItem.Type.LEGGINGS.getDurability(WEAR))));
    public static final DeferredItem<SpaceSuitItem> BOOTS = ITEMS.register("space_suit_boots",
            () -> new SpaceSuitItem(ArmorItem.Type.BOOTS, new Item.Properties().durability(ArmorItem.Type.BOOTS.getDurability(WEAR))));
    public static final DeferredItem<SpaceSuitItem> MAGNETIC_BOOTS = ITEMS.register("magnetic_boots",
            () -> new SpaceSuitItem(ArmorItem.Type.BOOTS, new Item.Properties().durability(ArmorItem.Type.BOOTS.getDurability(WEAR))));
    public static final DeferredItem<TankItem> OXYGEN_TANK = ITEMS.register("oxygen_tank",
            () -> new TankItem(new Item.Properties().stacksTo(1).component(OXYGEN, Suit.OXYGEN_FULL), true));
    public static final DeferredItem<TankItem> PROPELLANT_TANK = ITEMS.register("propellant_tank",
            () -> new TankItem(new Item.Properties().stacksTo(1).component(PROPELLANT, Suit.PROPELLANT_FULL), false));

    public static void addToTab(CreativeModeTab.Output output) {
        output.accept(HELMET.get());
        output.accept(TORSO.get());
        output.accept(LEGS.get());
        output.accept(BOOTS.get());
        output.accept(MAGNETIC_BOOTS.get());
        output.accept(OXYGEN_TANK.get());
        output.accept(PROPELLANT_TANK.get());
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        MATERIALS.register(bus);
        ITEMS.register(bus);
    }
    private SuitContent() {}
}
