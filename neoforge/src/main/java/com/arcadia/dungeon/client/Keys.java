package com.arcadia.dungeon.client;

import com.arcadia.dungeon.client.fx.BossIntro;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.net.FamiliarCommand;
import com.arcadia.dungeon.net.UseSkill;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** Touches reconfigurables : J ouvre le hub, R et G lancent les compétences, V commande le familier. */
public final class Keys {

    static final String CATEGORY = "key.categories.arcadia_dungeon";
    static final KeyMapping HUB = new KeyMapping("key.arcadia_dungeon.hub", InputConstants.KEY_J, CATEGORY);
    static final KeyMapping SKILL_1 = new KeyMapping("key.arcadia_dungeon.skill_1", InputConstants.KEY_R, CATEGORY);
    static final KeyMapping SKILL_2 = new KeyMapping("key.arcadia_dungeon.skill_2", InputConstants.KEY_G, CATEGORY);
    /** Familier du Chasseur : V attaque le mob visé, accroupi + V le rappelle. */
    static final KeyMapping FAMILIAR = new KeyMapping("key.arcadia_dungeon.familiar", InputConstants.KEY_V, CATEGORY);

    private Keys() {}

    public static KeyMapping skill(int slot) {
        return slot == 0 ? SKILL_1 : SKILL_2;
    }

    static void tick(Minecraft minecraft) {
        while (HUB.consumeClick()) {
            if (minecraft.screen == null && minecraft.player != null && !BossIntro.active()) {
                minecraft.setScreen(new HubScreen());
            }
        }
        // Le serveur vérifie tout ; le client évite seulement d'envoyer hors partie.
        // Entrées gelées pendant l'intro du boss : les appuis sont jetés.
        boolean inRun = ClientState.INSTANCE.hud() != null && !BossIntro.active();
        while (SKILL_1.consumeClick()) {
            if (inRun) {
                PacketDistributor.sendToServer(new UseSkill(0));
            }
        }
        while (SKILL_2.consumeClick()) {
            if (inRun) {
                PacketDistributor.sendToServer(new UseSkill(1));
            }
        }
        while (FAMILIAR.consumeClick()) {
            if (inRun && minecraft.player != null) {
                PacketDistributor.sendToServer(new FamiliarCommand(minecraft.player.isShiftKeyDown()
                        ? FamiliarCommand.RECALL : FamiliarCommand.ATTACK));
            }
        }
    }
}
