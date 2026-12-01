package com.arcadia.dungeon.player;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * Données portées par le joueur lui-même (écrites avec {@code playerdata/<uuid>.dat}, gardées à la mort, au
 * changement de dimension et au retour de l'End) : seulement ce qui ne sert qu'au joueur connecté.
 */
public final class PlayerAttachments {

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ArcadiaDungeon.MOD_ID);

    /** Point de départ d'un voyage dans la brume (dimension, position, regard) ; vide : aucun voyage en cours. */
    public static final Supplier<AttachmentType<CompoundTag>> MIST_ORIGIN = TYPES.register("mist_origin",
            () -> AttachmentType.builder(() -> new CompoundTag())
                    .serialize(CompoundTag.CODEC, tag -> !tag.isEmpty())
                    .copyOnDeath()
                    .build());

    private PlayerAttachments() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
