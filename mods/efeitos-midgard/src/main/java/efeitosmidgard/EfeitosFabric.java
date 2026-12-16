package efeitosmidgard;


import java.io.InputStream;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonObject;
import cpmhotkeys.autoridade.Cena;
import cpmhotkeys.autoridade.api.Ganchos;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.world.entity.player.Input;

/** Client initializer da C: liga os ganchos da Autoridade do Mar às classes de efeito daqui. */
public final class EfeitosFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Posar.init();
        Ganchos.visuais = new Ganchos.Visuais() {
            @Override public Input socoEntrada() { return Soco.entrada(); }
            @Override public boolean socoTick(LocalPlayer p) { return Soco.tick(p); }
            @Override public void socoIniciar(LocalPlayer p, UUID mestre) { Soco.iniciar(p, mestre); }

            @Override public void temorRenovar(long fim) { Temor.renovar(fim); }
            @Override public void temorOrdem(String id, JsonObject o, UUID alvo, long fim, boolean teste) {
                Temor.ordem(id, o, alvo, fim, teste);
            }
            @Override public void temorSoltar(String motivo) { Temor.soltar(motivo); }
            @Override public boolean temorAtivo() { return Temor.ativo(); }
            @Override public void temorTick(Minecraft mc) { Temor.tick(mc); }
            @Override public void temorLegenda(GuiGraphics g) { Temor.legenda(g); }

            @Override public void sustoIniciar() { Susto.iniciar(); }
            @Override public void sustoParar() { Susto.parar(); }
            @Override public void sustoTick(Minecraft mc) { Susto.tick(mc); }
            @Override public void sustoRender(GuiGraphics g, DeltaTracker d) { Susto.render(g, d); }

            @Override public void areaReceber(JsonObject o) { Area.receber(o); }
            @Override public void areaTick(Minecraft mc) { Area.tick(mc); }
            @Override public void areaEnviar(LocalPlayer eu, int raio, int cor) { Area.enviar(eu, raio, cor); }

            @Override public void corteReceber(JsonObject o) { Corte.receber(o); }
            @Override public void corteAplicar() { Corte.aplicar(); }
            @Override public void corteManterMira() { Corte.manterMira(); }
            @Override public void corteTick(Minecraft mc) { Corte.tick(mc); }
            @Override public void corteDesenhar(Cena c) { Corte.desenhar(c); }

            @Override public void solarReceber(JsonObject o) { Solar.receber(o); }
            @Override public void solarAplicar() { Solar.aplicar(); }

            @Override public void tentaculosReceber(JsonObject o) { Tentaculos.receber(o); }
            @Override public void tentaculosAplicar() { Tentaculos.aplicar(); }
            @Override public void tentaculosAplicarSob() { Tentaculos.aplicarSob(); }
            @Override public void tentaculosAplicarOnda() { Tentaculos.aplicarOnda(); }
            @Override public void tentaculosTick(Minecraft mc) { Tentaculos.tick(mc); }
            @Override public void tentaculosDesenhar(Cena c) { Tentaculos.desenhar(c); }

            @Override public void marcasDesenhar(Cena c) { Marcas.desenhar(c); }
            @Override public void auraTick(Minecraft mc) { Aura.tick(mc); }
            @Override public void auraRender(GuiGraphics g) { Aura.render(g); }
            @Override public RenderLayer<PlayerRenderState, PlayerModel> camadaJogador(PlayerRenderer p) {
                return new AuraPunhos(p);
            }

            @Override public void corteTesteTick(Minecraft mc) { CorteTeste.tick(mc); }
            @Override public void miraTesteTick(Minecraft mc) { MiraTeste.tick(mc); }
            @Override public void hudTesteTick(Minecraft mc) { HudTeste.tick(mc); }

            @Override public boolean animTocando(Object jogador) { return CombateAnim.tocando(jogador); }
            @Override public boolean animMaoTrocada(Object jogador) { return CombateAnim.maoTrocada(jogador); }
            @Override public void animTick(Minecraft mc) { CombateAnim.tick(mc); }
            @Override public boolean animTocandoAlguem() { return CombateAnim.tocandoAlguem(); }
            @Override public boolean animLivre() { return CombateAnim.livre(); }
            @Override public void animApressar() { CombateAnim.apressar(); }
            @Override public boolean animExiste(String nome) { return CombateAnim.existe(nome); }
            @Override public boolean animTocar(AbstractClientPlayer p, String nome, boolean seguido) {
                return CombateAnim.tocar(p, nome, seguido);
            }
            @Override public List<String> animGolpesDe(String... pools) { return CombateAnim.golpesDe(pools); }
            @Override public char animPrimeiroMembro(String nome) { return CombateAnim.primeiroMembro(nome); }
            @Override public char animUltimoMembro(String nome) { return CombateAnim.ultimoMembro(nome); }
            @Override public boolean animFora(String nome) { return CombateAnim.FORA.contains(nome); }

            @Override public InputStream emoteArquivo(String arquivo) {
                return EfeitosFabric.class.getResourceAsStream("/assets/efeitosmidgard/emotes/" + arquivo);
            }
        };
    }
}
