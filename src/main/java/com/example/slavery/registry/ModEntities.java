package com.example.slavery.registry;

import com.example.slavery.SlaveryMod;
import com.example.slavery.entity.SlaveEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, SlaveryMod.MODID);

    public static final RegistryObject<EntityType<SlaveEntity>> SLAVE = ENTITIES.register("slave",
            () -> EntityType.Builder.of(SlaveEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(8)
                    .build("slave"));
}
