package efeitosmidgard;

import cpmhotkeys.autoridade.*;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Mestre's tag over each online servo's head, above the name tag, while Visualizar servos is on:
 * "SERVO" (gold) for the ones marked as servos in the roleplay, "NÃO SERVO" (grey) for the rest. Above it (always,
 * while there is something to show) one icon per effect the servo is under with the time left, and greyed out the
 * shortcut actions still waiting to start on them.
 */
public final class Marcas {
    private static final Component SERVO = Component.literal("SERVO").withStyle(ChatFormatting.BOLD);
    private static final Component NAO_SERVO = Component.literal("NÃO SERVO").withStyle(ChatFormatting.BOLD);
    static final int COR = 0xFFE8B84A;
    private static final int COR_ATRAS = 0x80E8B84A, COR_NAO = 0xFFB0B0B0, COR_NAO_ATRAS = 0x80B0B0B0;
    private static final double ALCANCE = 64;

    private Marcas() {}

    public static void desenhar(Cena ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || Mestre.SERVOS.isEmpty()) {
            return;
        }
        Camera cam = ctx.camera();
        Vec3 c = cam.getPosition();
        float pt = ctx.pt();
        PoseStack pose = ctx.matrixStack() != null ? ctx.matrixStack() : new PoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        int fundo = (int) (mc.options.getBackgroundOpacity(0.25f) * 255) << 24;
        for (AbstractClientPlayer p : mc.level.players()) {
            UUID su = p == mc.player || p.isInvisible() ? null : Mestre.servoDe(p);
            if (su == null) {
                continue;
            }
            Vec3 pos = p.getPosition(pt);
            if (pos.distanceToSqr(c) > ALCANCE * ALCANCE) {
                continue;
            }
            Component icones = icones(su);
            if (!Mestre.verServos && icones == null) {
                continue;
            }
            pose.pushPose();
            // like a name tag: facing the camera, well clear of the name (servers stack titles and a line under it)
            pose.translate(pos.x - c.x, pos.y - c.y + p.getBbHeight() + 1.25, pos.z - c.z);
            pose.mulPose(cam.rotation());
            pose.scale(0.025f, -0.025f, 0.025f);
            Matrix4f m = pose.last().pose();
            int y = 0;
            if (Mestre.verServos) {
                boolean rp = Mestre.servoRp(su);
                Component texto = rp ? SERVO : NAO_SERVO;
                float x = -mc.font.width(texto) / 2f;
                mc.font.drawInBatch(texto, x, y, rp ? COR_ATRAS : COR_NAO_ATRAS, false, m, buf, Font.DisplayMode.SEE_THROUGH,
                        fundo, LightTexture.FULL_BRIGHT);
                mc.font.drawInBatch(texto, x, y, rp ? COR : COR_NAO, false, m, buf, Font.DisplayMode.NORMAL, 0,
                        LightTexture.FULL_BRIGHT);
                y -= 11;
            }
            if (icones != null) {
                float x = -mc.font.width(icones) / 2f;
                mc.font.drawInBatch(icones, x, y, 0x80FFFFFF, false, m, buf, Font.DisplayMode.SEE_THROUGH, fundo,
                        LightTexture.FULL_BRIGHT);
                mc.font.drawInBatch(icones, x, y, 0xFFFFFFFF, false, m, buf, Font.DisplayMode.NORMAL, 0,
                        LightTexture.FULL_BRIGHT);
            }
            pose.popPose();
        }
        buf.endBatch();
    }

    private record Item(String acao, long fim, boolean espera) {}

    /** "⬇ 25s  » 1:10  ⌛⚔ 3s" for this servo, null when nothing is on or waiting. */
    private static Component icones(UUID u) {
        List<Item> itens = new ArrayList<>();
        Mestre.Ativo a = Mestre.ATIVOS.get(u);
        if (a != null && !a.acao().equals("mover")) {
            itens.add(new Item(a.acao(), a.fim(), false));
        }
        a = Mestre.SEGUE.get(u);
        if (a != null) {
            itens.add(new Item(a.acao(), a.fim(), false));
        }
        a = Mestre.TEMOR.get(u);
        if (a != null) {
            itens.add(new Item("temor", a.fim(), false));
        }
        if (Mestre.SILENCIO.contains(u)) {
            // no end of its own: lasts until libertar
            itens.add(new Item("silenciar", Long.MAX_VALUE, false));
        }
        Map<UUID, Long> prot = Mestre.PROTECOES.get(u);
        if (prot != null && !prot.isEmpty()) {
            itens.add(new Item("proteger", prot.values().stream().mapToLong(Long::longValue).max().getAsLong(), false));
        }
        for (Mestre.Ativo pe : Perfis.pendentesDe(u)) {
            itens.add(new Item(pe.acao(), pe.fim(), true));
        }
        long agora = System.currentTimeMillis();
        MutableComponent linha = null;
        for (Item i : itens) {
            long resta = i.fim() - agora;
            if (resta <= 0) {
                continue;
            }
            int s = (int) ((resta + 999) / 1000);
            String tempo = i.fim() == Long.MAX_VALUE ? "" : s >= 60 ? s / 60 + ":" + String.format("%02d", s % 60) : s + "s";
            int cor = i.espera() ? COR_NAO : Painel.corAcao(i.acao());
            MutableComponent parte = Component.literal((i.espera() ? "⌛" : "") + icone(i.acao()))
                    .withColor(cor & 0xFFFFFF).append(Component.literal(tempo.isEmpty() ? "" : " " + tempo).withColor(i.espera() ? 0x909090 : 0xFFFFFF));
            if (linha == null) {
                linha = Component.empty().append(parte);
            } else {
                linha.append("  ").append(parte);
            }
        }
        return linha;
    }

    static String icone(String acao) {
        return switch (acao) {
            case "prostrar" -> "⬇";
            case "suspender" -> "⬆";
            case "atacar" -> "⚔";
            case "proteger" -> "⛨";
            case "aproximar" -> "»";
            case "afastar" -> "«";
            case "temor" -> "☠";
            case "silenciar" -> "⊘";
            case "solar" -> "☀";
            case "assustar" -> "!";
            case "dropar" -> "⇣";
            case "libertar" -> "✦";
            default -> "•";
        };
    }
}
