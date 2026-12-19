package com.example.slavery.client;

import com.example.slavery.SlaveryMod;
import com.example.slavery.entity.SlaveEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SlaveRenderer extends HumanoidMobRenderer<SlaveEntity, HumanoidModel<SlaveEntity>> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(SlaveryMod.MODID, "textures/entity/slave.png");

    public SlaveRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(SlaveEntity entity) {
        return TEXTURE;
    }
}
