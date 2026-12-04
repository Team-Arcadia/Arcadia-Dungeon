package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.dialogue.DialogueClient;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiButton;
import com.arcadia.dungeon.client.ui.UiSlider;
import com.arcadia.dungeon.client.ui.UiToggle;
import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Options : réglages des effets (fichier de config client). Appliqués aussitôt, écrits sur disque à la
 * sortie de l'onglet ou à la fermeture du hub.
 */
final class OptionsPage extends HubPage {

    private static final int PAD = 8;
    private boolean dirty;
    private int panelX;
    private int panelW;
    private int panelH;

    OptionsPage(HubScreen screen) {
        super(screen);
    }

    @Override
    void init(HubState state) {
        panelW = Math.min(w, 300);
        panelX = x + (w - panelW) / 2;
        int bx = panelX + PAD;
        int bw = panelW - PAD * 2;
        int by = y + 26;
        int step = Theme.ROW + 2;
        screen.add(new UiSlider(bx, by, bw, Theme.ROW, FxConfig.shakeIntensity(),
                value -> Component.translatable("arcadia_dungeon.options.shake", Math.round(value * 100)),
                Component.translatable("arcadia_dungeon.options.shake_tip"), value -> {
            FxConfig.setShakeIntensity((float) value);
            dirty = true;
        }));
        by += step;
        screen.add(new UiSlider(bx, by, bw, Theme.ROW, FxConfig.spellCinematics(),
                value -> Component.translatable("arcadia_dungeon.options.spell_cinematics", Math.round(value * 100)),
                Component.translatable("arcadia_dungeon.options.spell_cinematics_tip"), value -> {
            FxConfig.setSpellCinematics((float) value);
            dirty = true;
        }));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.reduced_flashes"),
                Component.translatable("arcadia_dungeon.options.reduced_flashes_tip"), FxConfig.reducedFlashes(),
                value -> {
                    FxConfig.setReducedFlashes(value);
                    dirty = true;
                }));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.post_effects"),
                Component.translatable("arcadia_dungeon.options.post_effects_tip"), FxConfig.postEffects(),
                value -> {
                    FxConfig.setPostEffects(value);
                    dirty = true;
                }));
        by += step;
        // Déformation d'écran (0 la coupe) et lueurs, côte à côte : une seule rangée de plus.
        int half = (bw - 4) / 2;
        screen.add(new UiSlider(bx, by, half, Theme.ROW, FxConfig.distortion(),
                value -> Component.translatable("arcadia_dungeon.options.distortion", Math.round(value * 100)),
                Component.translatable("arcadia_dungeon.options.distortion_tip"), value -> {
            FxConfig.setDistortion((float) value);
            dirty = true;
        }));
        screen.add(new UiSlider(bx + bw - half, by, half, Theme.ROW, FxConfig.glow(),
                value -> Component.translatable("arcadia_dungeon.options.glow", Math.round(value * 100)),
                Component.translatable("arcadia_dungeon.options.glow_tip"), value -> {
            FxConfig.setGlow((float) value);
            dirty = true;
        }));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.boss_intro"),
                Component.translatable("arcadia_dungeon.options.boss_intro_tip"), FxConfig.bossIntro(),
                value -> {
                    FxConfig.setBossIntro(value);
                    dirty = true;
                }));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.npc_voices"),
                Component.translatable("arcadia_dungeon.options.npc_voices_tip"), FxConfig.npcVoices(),
                value -> {
                    FxConfig.setNpcVoices(value);
                    dirty = true;
                }));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.dialogue.direct"),
                Component.translatable("arcadia_dungeon.dialogue.direct.hint"), DialogueClient.direct(),
                DialogueClient::direct));
        by += step;
        screen.add(new UiToggle(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.mcp"),
                Component.translatable("arcadia_dungeon.options.mcp_tip"), FxConfig.mcpEnabled(),
                value -> {
                    // Pris en compte au tick suivant (client.mcp.McpClient) ; écrit tout de suite dans la config.
                    FxConfig.setMcpEnabled(value);
                    FxConfig.save();
                }));
        by += step;
        // Le jeton reste le même d'une activation à l'autre ; ce bouton seul le remplace (l'assistant est à rebrancher).
        screen.add(new UiButton(bx, by, bw, Theme.ROW, Component.translatable("arcadia_dungeon.options.mcp_token"),
                () -> net.minecraft.client.Minecraft.getInstance().gui.getChat().addMessage(Component.translatable(
                        com.arcadia.dungeon.client.mcp.McpClient.regenerateToken()
                                ? "arcadia_dungeon.options.mcp_token_done" : "arcadia_dungeon.options.mcp_token_failed"))));
        by += step;
        panelH =Math.min(h, by - y + PAD + Theme.LINE * 2);
    }

    @Override
    void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick) {
        Font font = font();
        Draw.glass(g, panelX, y, panelW, panelH);
        g.drawString(font, Component.translatable("arcadia_dungeon.options.title"), panelX + PAD, y + PAD, Theme.WARM,
                false);
        Draw.hairline(g, panelX + PAD, y + PAD + 11, panelW - PAD * 2, Theme.COPPER_DIM);
        Draw.wrapped(g, font, Component.translatable("arcadia_dungeon.options.note"), panelX + PAD,
                y + panelH - PAD - Theme.LINE * 2 + 2, panelW - PAD * 2, Theme.TEXT_FAINT, y + panelH);
    }

    @Override
    void closed() {
        if (dirty) {
            FxConfig.save();
            dirty = false;
        }
    }
}
