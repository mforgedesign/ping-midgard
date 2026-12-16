package modsplusavisos;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Atualização com o jogo aberto, para bastar um reinício:
 *  - a cada {@link #INTERVALO} pergunta ao site pelo catálogo assinado; se um Mods Plus instalado
 *    tem versão nova, chama o atualizador dele ({@code <pacote>.Atualizador.agora()}), que baixa na
 *    hora e deixa a troca do jar para quando o jogo fechar;
 *  - mostra um aviso no canto, no estilo de conquista, enquanto baixa ("não feche o jogo") e outro
 *    quando fica pronto ("reinicie para instalar").
 * Os atualizadores marcam o progresso em config/modsplus/baixando/&lt;mod&gt; e pendentes/&lt;mod&gt;.
 */
final class Notas {
    static final Duration INTERVALO = Duration.ofMinutes(Long.getLong("modsplus.intervaloMin", 5));
    /** Marcador de download mais velho que isto é sobra de um jogo que fechou no meio. */
    private static final long BAIXANDO_MAX = Duration.ofMinutes(15).toMillis();

    /** mod → versão sendo baixada agora (lido do disco a cada segundo). */
    static final Map<String, String> baixando = new ConcurrentHashMap<>();
    private static final Set<String> avisadosBaixando = ConcurrentHashMap.newKeySet();
    private static final Set<String> avisadosProntos = ConcurrentHashMap.newKeySet();
    private static final Set<String> chamados = ConcurrentHashMap.newKeySet();

    private Notas() { }

    static void iniciar() {
        // Marcadores de download de uma sessão que fechou no meio não valem mais.
        limparBaixando();
        Thread vigia = new Thread(Notas::vigiar, "ModsPlus-Avisos-Vigia");
        vigia.setDaemon(true);
        vigia.start();
        Thread site = new Thread(Notas::perguntar, "ModsPlus-Avisos-Site");
        site.setDaemon(true);
        site.start();
    }

    // ---------- site ----------

    private static void perguntar() {
        while (true) {
            try { Thread.sleep(INTERVALO.toMillis()); } catch (InterruptedException e) { return; }
            try {
                Estado.atualizar();
                Rede.Catalogo c = Estado.catalogo();
                if (c != null) chamarAtualizadores(c);
            } catch (Throwable e) {
                System.out.println("[Mods Plus Avisos] não conferiu atualizações: " + e);
            }
        }
    }

    /** Para cada mod instalado com versão diferente da do site, aciona o atualizador dele. */
    private static void chamarAtualizadores(Rede.Catalogo c) {
        Map<String, Class<?>> atualizadores = Plataforma.atualizadores();
        Path pend = Estado.config().resolve("pendentes");
        for (Rede.Item it : c.mods()) {
            Optional<String> cont = Plataforma.versao(it.mod());
            if (cont.isEmpty()) continue;
            if (cont.get().equals(it.versao())) continue;
            if (Files.exists(pend.resolve(it.mod()))) continue; // já baixado, só falta reiniciar
            Class<?> k = atualizadores.get(it.mod());
            if (k == null) continue; // mod sem o atualizador do Mods Plus
            String chave = it.mod() + "@" + it.versao();
            if (!chamados.add(chave)) continue;
            try {
                k.getMethod("agora").invoke(null);
                System.out.println("[Mods Plus Avisos] " + it.titulo() + " " + it.versao() + " saiu: baixando já.");
            } catch (NoSuchMethodException velho) {
                // atualizador de antes desta versão: atualiza sozinho na próxima abertura do jogo
            } catch (Throwable e) {
                System.out.println("[Mods Plus Avisos] não acionou o atualizador de " + it.mod() + ": " + e);
            }
        }
    }

    // ---------- disco → avisos ----------

    private static void vigiar() {
        while (true) {
            try {
                ler();
                Estado.recalcular();
                Minecraft mc = Minecraft.getInstance();
                if (mc != null) mc.execute(Notas::mostrar);
            } catch (Throwable ignored) { }
            try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
        }
    }

    private static void ler() {
        Path dir = Estado.config().resolve("baixando");
        Set<String> vistos = new HashSet<>();
        if (Files.isDirectory(dir)) {
            long agora = System.currentTimeMillis();
            try (DirectoryStream<Path> s = Files.newDirectoryStream(dir)) {
                for (Path f : s) {
                    String mod = f.getFileName().toString();
                    if (!Rede.ID.matcher(mod).matches()) continue;
                    try {
                        if (agora - Files.getLastModifiedTime(f).toMillis() > BAIXANDO_MAX) continue;
                        baixando.put(mod, Files.readString(f, StandardCharsets.UTF_8).trim());
                        vistos.add(mod);
                    } catch (Exception ignored) { }
                }
            } catch (Exception ignored) { }
        }
        baixando.keySet().retainAll(vistos);
    }

    private static void limparBaixando() {
        Path dir = Estado.config().resolve("baixando");
        if (!Files.isDirectory(dir)) return;
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir)) {
            for (Path f : s) try { Files.deleteIfExists(f); } catch (Exception ignored) { }
        } catch (Exception ignored) { }
    }

    /** Thread do jogo: cria os avisos novos. */
    private static void mostrar() {
        Minecraft mc = Minecraft.getInstance();
        // durante a tela de carregamento o aviso correria escondido
        if (mc.getToastManager() == null || mc.getOverlay() != null || mc.screen == null && mc.level == null) return;
        for (Map.Entry<String, String> e : baixando.entrySet()) {
            if (avisadosBaixando.add(e.getKey() + "@" + e.getValue()))
                mc.getToastManager().addToast(new Aviso(e.getKey(), e.getValue(), true));
        }
        for (Estado.Aviso a : Estado.avisos()) {
            if (a.tipo() != Estado.Tipo.PRONTO) continue;
            if (avisadosProntos.add(a.mod() + "@" + a.versao()))
                mc.getToastManager().addToast(new Aviso(a.mod(), a.versao(), false));
        }
    }

    static String titulo(String mod) {
        Rede.Catalogo c = Estado.catalogo();
        if (c != null) for (Rede.Item it : c.mods()) if (it.mod().equals(mod)) return it.titulo();
        return Plataforma.nome(mod).orElse(mod);
    }

    // ---------- o aviso ----------

    /** Aviso no canto da tela com a moldura das conquistas. */
    static final class Aviso implements Toast {
        private static final ResourceLocation FUNDO = ResourceLocation.withDefaultNamespace("toast/advancement");
        private static final int LARG = 160, TEXTO = LARG - 30 - 6;
        private static final long PRONTO_MS = 10_000, BAIXANDO_MIN_MS = 2_500;

        private final String mod, versao;
        private final boolean doDownload;
        private final ItemStack icone;
        private List<FormattedCharSequence> linhas;
        private Component titulo;
        private Visibility vis = Visibility.SHOW;

        Aviso(String mod, String versao, boolean doDownload) {
            this.mod = mod;
            this.versao = versao;
            this.doDownload = doDownload;
            this.icone = new ItemStack(doDownload ? Items.CLOCK : Items.NETHER_STAR);
        }

        private void montar(Font font) {
            if (linhas != null) return;
            boolean instalado = Plataforma.carregado(mod);
            String nome = titulo(mod);
            String corpo;
            if (doDownload) {
                titulo = Component.literal("Baixando atualização...");
                corpo = nome + " " + versao + ". Não feche o jogo ainda.";
            } else if (instalado) {
                titulo = Component.literal("Atualização encontrada!");
                corpo = "Uma atualização do " + nome + " foi encontrada. Reinicie para instalar automaticamente.";
            } else {
                titulo = Component.literal("Mod baixado!");
                corpo = nome + " foi baixado. Reinicie para ele começar a funcionar.";
            }
            linhas = font.split(Component.literal(corpo), TEXTO);
        }

        @Override
        public Visibility getWantedVisibility() { return vis; }

        @Override
        public void update(ToastManager manager, long tempo) {
            long dur = (long) ((doDownload ? BAIXANDO_MIN_MS : PRONTO_MS) * manager.getNotificationDisplayTimeMultiplier());
            boolean acabou = doDownload ? !versao.equals(baixando.get(mod)) : true;
            vis = acabou && tempo >= dur ? Visibility.HIDE : Visibility.SHOW;
        }

        @Override
        public int width() { return LARG; }

        @Override
        public int height() {
            int n = linhas == null ? 2 : linhas.size();
            return Math.max(32, 18 + n * 9 + 5);
        }

        @Override
        public void render(GuiGraphics g, Font font, long tempo) {
            montar(font);
            int h = height();
            // moldura de conquista (160x32) esticada pelo meio, que é liso
            g.blitSprite(RenderType::guiTextured, FUNDO, LARG, 32, 0, 0, 0, 0, LARG, 14);
            for (int y = 14; y < h - 14; y += 4)
                g.blitSprite(RenderType::guiTextured, FUNDO, LARG, 32, 0, 14, 0, y, LARG, Math.min(4, h - 14 - y));
            g.blitSprite(RenderType::guiTextured, FUNDO, LARG, 32, 0, 18, 0, h - 14, LARG, 14);
            g.renderFakeItem(icone, 8, (h - 16) / 2);
            String pontos = doDownload ? ".".repeat((int) (tempo / 400 % 3) + 1) : "";
            Component t = doDownload ? Component.literal("Baixando atualização" + pontos) : titulo;
            g.drawString(font, t, 30, 7, doDownload ? 0xFFFFFF55 : 0xFFFFFF00, false);
            for (int i = 0; i < linhas.size(); i++) g.drawString(font, linhas.get(i), 30, 18 + i * 9, 0xFFFFFFFF, false);
        }
    }
}
