package com.example.slavery;

import com.example.slavery.entity.SlaveEntity;
import com.example.slavery.registry.ModEntities;
import com.example.slavery.registry.ModItems;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(SlaveryMod.MODID)
public class SlaveryMod {
    public static final String MODID = "slavery";

    public SlaveryMod() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModEntities.ENTITIES.register(modBus);
        ModItems.ITEMS.register(modBus);

        modBus.addListener(this::registerAttributes);
        modBus.addListener(this::buildCreativeTabs);
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.SLAVE.get(), SlaveEntity.createAttributes().build());
    }

    private void buildCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ModItems.SHACKLES);
            event.accept(ModItems.KEY);
            event.accept(ModItems.WHIP);
        }
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(ModItems.SLAVE_SPAWN_EGG);
        }
    }
}
