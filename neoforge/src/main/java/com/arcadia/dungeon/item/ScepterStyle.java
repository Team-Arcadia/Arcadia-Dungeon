package com.arcadia.dungeon.item;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Locale;

/**
 * Allure du sceptre de brume, gardée sur l'objet (composant {@code arcadia_dungeon:scepter_style}) : l'ancien
 * sceptre ({@link #CLASSIC}, aussi sans composant), la lanterne du palais ({@link #LANTERN}) ou la clé de la porte
 * ({@link #KEY}). Purement visuel : le serveur juge le voyage de la même façon pour les trois. Les deux nouvelles
 * coexistent le temps de choisir ; retirer l'une = retirer sa constante, ses classes {@code client.mist.*Lantern*}
 * ou {@code *Key*} et sa variante de {@code generate_scepter_variants.py}.
 */
public enum ScepterStyle implements StringRepresentable {
    CLASSIC, LANTERN, KEY;

    public static final Codec<ScepterStyle> CODEC = StringRepresentable.fromEnum(ScepterStyle::values);
    public static final StreamCodec<ByteBuf, ScepterStyle> STREAM_CODEC =
            ByteBufCodecs.idMapper(ScepterStyle::byIndex, ScepterStyle::ordinal);

    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, ArcadiaDungeon.MOD_ID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ScepterStyle>> COMPONENT =
            COMPONENTS.registerComponentType("scepter_style",
                    builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String getSerializedName() {
        return id();
    }

    /** Allure de l'objet (classique sans composant). */
    public static ScepterStyle of(ItemStack stack) {
        return stack.getOrDefault(COMPONENT.get(), CLASSIC);
    }

    public static ScepterStyle byIndex(int index) {
        ScepterStyle[] values = values();
        return index >= 0 && index < values.length ? values[index] : CLASSIC;
    }

    public static ScepterStyle byId(String id) {
        for (ScepterStyle style : values()) {
            if (style.id().equals(id)) {
                return style;
            }
        }
        return null;
    }

    /** Sceptre neuf de l'allure donnée. */
    public static ItemStack stack(ScepterStyle style) {
        ItemStack stack = new ItemStack(ModItems.MIST_SCEPTER.get());
        if (style != CLASSIC) {
            stack.set(COMPONENT.get(), style);
        }
        return stack;
    }
}
