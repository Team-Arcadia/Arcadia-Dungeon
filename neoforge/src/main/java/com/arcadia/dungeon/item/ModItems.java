package com.arcadia.dungeon.item;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Unbreakable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.List;

/**
 * Les armes de classe. Aucune recette : on ne les obtient que par le kit d'une classe, à l'entrée du
 * donjon (l'inventaire du joueur est rendu à la sortie, et les jeter est bloqué en partie).
 * Les compétences restent sur R et G : ces objets sont l'arme de base et l'image de la classe.
 */
public final class ModItems {

    public static final int GUARDIAN_COLOR = 0xF2B544;
    public static final int MAGE_COLOR = 0x6FA8FF;
    public static final int ENGINEER_COLOR = 0x5CF2B0;
    public static final int HUNTER_COLOR = 0xFF7A6B;

    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ArcadiaDungeon.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ArcadiaDungeon.MOD_ID);

    /** Marteau du Gardien : lent et lourd (6 dégâts, 0,9 coup/s). */
    public static final DeferredItem<ClassItem> GUARDIAN_HAMMER = ITEMS.register("guardian_hammer",
            () -> new ClassItem(weapon(5, -3.1), GUARDIAN_COLOR));
    /** Rempart du Gardien, en main secondaire : bloque comme un bouclier. */
    public static final DeferredItem<BulwarkItem> GUARDIAN_BULWARK = ITEMS.register("guardian_bulwark",
            () -> new BulwarkItem(base(), GUARDIAN_COLOR));
    /** Bâton à cristal du Mage : missile arcanique au clic droit ; corps à corps faible (4 dégâts, 1,6 coup/s). */
    public static final DeferredItem<StaffItem> MAGE_STAFF = ITEMS.register("mage_staff",
            () -> new StaffItem(weapon(3, -2.4), MAGE_COLOR));
    /** Clé de l'Ingénieur : outil mécanique (5 dégâts, 1,2 coup/s). */
    public static final DeferredItem<ClassItem> ENGINEER_WRENCH = ITEMS.register("engineer_wrench",
            () -> new ClassItem(weapon(4, -2.8), ENGINEER_COLOR));
    /** Arc du Chasseur : flèche au relâchement, tir chargé en le tendant ; corps à corps faible (3 dégâts). */
    public static final DeferredItem<HunterBowItem> HUNTER_BOW = ITEMS.register("hunter_bow",
            () -> new HunterBowItem(weapon(2, -2.4), HUNTER_COLOR));

    /**
     * Icônes des pièces d'équipement de donjon (écrans d'équipement et de résultat) : jamais données, hors de l'onglet
     * créatif. Les pièces elles-mêmes vivent dans l'équipement du joueur, pas dans son inventaire.
     */
    public static final DeferredItem<Item> GEAR_COAT = ITEMS.register("gear_coat",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> GEAR_TALISMAN = ITEMS.register("gear_talisman",
            () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> GEAR_RING = ITEMS.register("gear_ring",
            () -> new Item(new Item.Properties().stacksTo(1)));

    /** Sceptre de brume (opérateurs) : jamais fabriqué, hors de l'onglet créatif, donné par {@code /arcadia_dungeon mist give}. */
    public static final DeferredItem<MistScepterItem> MIST_SCEPTER = ITEMS.register("mist_scepter",
            () -> new MistScepterItem(new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));

    public static final List<DeferredItem<? extends Item>> ALL =
            List.of(GUARDIAN_HAMMER, GUARDIAN_BULWARK, MAGE_STAFF, ENGINEER_WRENCH, HUNTER_BOW);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.arcadia_dungeon"))
                    .icon(() -> new ItemStack(MAGE_STAFF.get()))
                    .displayItems((parameters, output) -> ALL.forEach(item -> output.accept(item.get())))
                    .build());

    private ModItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        TABS.register(modBus);
        ScepterStyle.register(modBus);
    }

    private static Item.Properties base() {
        return new Item.Properties()
                .stacksTo(1)
                .rarity(Rarity.RARE)
                .fireResistant()
                .component(DataComponents.UNBREAKABLE, new Unbreakable(false));
    }

    /** Dégâts ajoutés au point de base du joueur (1), vitesse ajoutée à sa base (4). */
    private static Item.Properties weapon(double damage, double speed) {
        return base().attributes(ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed,
                        AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .build());
    }
}
