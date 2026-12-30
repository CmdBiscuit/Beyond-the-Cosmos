package com.beyondthecosmos.client.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.suit.SuitShape;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.jetbrains.annotations.Nullable;

/** The space suit as it is worn. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SpaceSuitModel {
    private static final Map<SuitShape.Piece, ModelLayerLocation> LAYERS = new EnumMap<>(SuitShape.Piece.class);
    private static final Map<SuitShape.Piece, HumanoidModel<LivingEntity>> MODELS = new EnumMap<>(SuitShape.Piece.class);
    static {
        for (var piece : SuitShape.Piece.values())
            LAYERS.put(piece, new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "space_suit"), piece.name().toLowerCase(Locale.ROOT)));
    }

    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/models/armor/space_suit_layer_1.png");
    @Nullable public static ModelPart sleeve(HumanoidArm arm) {
        var torso = MODELS.get(SuitShape.Piece.TORSO);
        return torso == null ? null : arm == HumanoidArm.RIGHT ? torso.rightArm : torso.leftArm;
    }

    private static String name(SuitShape.Part part) {
        return switch (part) {
            case HEAD -> "head";
            case BODY -> "body";
            case RIGHT_ARM -> "right_arm";
            case LEFT_ARM -> "left_arm";
            case RIGHT_LEG -> "right_leg";
            case LEFT_LEG -> "left_leg";
        };
    }
    private static LayerDefinition layer(SuitShape.Piece piece) {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (var part : SuitShape.Part.values()) {
            var cubes = CubeListBuilder.create();
            for (var box : SuitShape.BOXES) {
                if (box.piece() != piece || box.part() != part) continue;
                cubes.texOffs(box.u(), box.v()).addBox(box.x(), box.y(), box.z(), box.w(), box.h(), box.d(), new CubeDeformation(box.grow()));
            }
            float[] pivot = SuitShape.pivot(part);
            root.addOrReplaceChild(name(part), cubes, PartPose.offset(pivot[0], pivot[1], pivot[2]));
        }
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        return LayerDefinition.create(mesh, SuitShape.TEXTURE, SuitShape.TEXTURE);
    }

    @SubscribeEvent static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var piece : SuitShape.Piece.values()) event.registerLayerDefinition(LAYERS.get(piece), () -> layer(piece));
    }
    @SubscribeEvent static void baked(EntityRenderersEvent.AddLayers event) {
        for (var piece : SuitShape.Piece.values()) MODELS.put(piece, new HumanoidModel<>(event.getEntityModels().bakeLayer(LAYERS.get(piece))));
    }

    @SubscribeEvent static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override public HumanoidModel<?> getHumanoidArmorModel(LivingEntity wearer, ItemStack stack, EquipmentSlot slot, HumanoidModel<?> original) {
                var model = MODELS.get(switch (slot) {
                    case HEAD -> SuitShape.Piece.HELMET;
                    case LEGS -> SuitShape.Piece.LEGS;
                    case FEET -> SuitShape.Piece.BOOTS;
                    default -> SuitShape.Piece.TORSO;
                });
                return model == null ? original : model;
            }
        }, SuitContent.HELMET.get(), SuitContent.TORSO.get(), SuitContent.LEGS.get(), SuitContent.BOOTS.get(), SuitContent.MAGNETIC_BOOTS.get());
    }

    private SpaceSuitModel() {}
}
