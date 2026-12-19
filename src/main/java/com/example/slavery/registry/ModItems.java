package com.example.slavery.registry;

import com.example.slavery.SlaveryMod;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModItems {
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, SlaveryMod.MODID);

    /** Кандалы: ПКМ по ослабленному жителю / illager'у / страннику превращает его в раба. */
    public static final RegistryObject<Item> SHACKLES = ITEMS.register("shackles",
            () -> new Item(new Item.Properties().stacksTo(16)));

    /** Ключ: освобождает раба (он снова становится жителем). */
    public static final RegistryObject<Item> KEY = ITEMS.register("key",
            () -> new Item(new Item.Properties().stacksTo(16)));

    /** Плеть: принуждение. Рабочий ритм выше, но лояльность падает. */
    public static final RegistryObject<Item> WHIP = ITEMS.register("whip",
            () -> new Item(new Item.Properties().durability(128)));

    public static final RegistryObject<Item> SLAVE_SPAWN_EGG = ITEMS.register("slave_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.SLAVE, 0x8B7355, 0x3A3A3A, new Item.Properties()));
}
