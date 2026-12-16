package modsplusavisos;


import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Monta a lista de avisos:
 *  - PRONTO: um jar já foi baixado (atualização ou mod obrigatório) e só vale depois de reiniciar.
 *    Os atualizadores dos Mods Plus deixam um marcador em config/modsplus/pendentes/&lt;modid&gt; com a versão.
 *  - NOVO: mod do catálogo do site que não está instalado (nem ignorado).
 */
final class Estado {
    enum Tipo { PRONTO, NOVO }
    record Aviso(Tipo tipo, String mod, String titulo, String desc, String versao, Rede.Item item) { }

    private static volatile List<Aviso> avisos = List.of();
    private static volatile Rede.Catalogo catalogo;

    private Estado() { }

    static List<Aviso> avisos() { return avisos; }

    static Rede.Catalogo catalogo() { return catalogo; }

    static Path config() { return Plataforma.config().resolve("modsplus"); }

    /** Pasta onde este mod está (a pasta de mods da versão); no ambiente de dev, gameDir/mods. */
    static Path pastaMods() {
        Path p = Plataforma.jarDoMod("modsplusavisos");
        if (p != null && Files.isRegularFile(p) && p.toString().endsWith(".jar")) return p.toAbsolutePath().getParent();
        return Plataforma.jogo().resolve("mods");
    }

    /** Busca o catálogo (rede) e recalcula. Chamado fora da thread do jogo. */
    static void atualizar() {
        try {
            catalogo = Rede.catalogo();
        } catch (Throwable e) {
            System.out.println("[Mods Plus Avisos] sem catálogo: " + e);
        }
        recalcular();
    }

    static synchronized void recalcular() {
        List<Aviso> l = new ArrayList<>();
        Rede.Catalogo c = catalogo;
        Path pend = config().resolve("pendentes");
        Set<String> comPendente = new LinkedHashSet<>();

        // 1) Coisas já baixadas que esperam reiniciar.
        if (Files.isDirectory(pend)) {
            try (DirectoryStream<Path> s = Files.newDirectoryStream(pend)) {
                for (Path f : s) {
                    String mod = f.getFileName().toString();
                    if (!Rede.ID.matcher(mod).matches()) continue;
                    String versao;
                    try { versao = Files.readString(f, StandardCharsets.UTF_8).trim(); } catch (Exception e) { continue; }
                    Optional<String> cont = Plataforma.versao(mod);
                    if (cont.isPresent() && cont.get().equals(versao)) {
                        try { Files.deleteIfExists(f); } catch (Exception ignored) { }
                        continue; // já está valendo
                    }
                    Rede.Item it = item(c, mod);
                    if (cont.isEmpty() && it != null && !Files.exists(pastaMods().resolve(it.file()))) {
                        try { Files.deleteIfExists(f); } catch (Exception ignored) { }
                        continue; // o jar sumiu: volta a aparecer como mod novo
                    }
                    String titulo = it != null ? it.titulo()
                            : Plataforma.nome(mod).orElse(mod);
                    String desc = cont.isPresent()
                            ? "Atualização para a versão " + versao + " já baixada. Reinicie o jogo para ela valer."
                            : "Já baixado. Reinicie o jogo para ele começar a funcionar.";
                    l.add(new Aviso(Tipo.PRONTO, mod, titulo, desc, versao, null));
                    comPendente.add(mod);
                }
            } catch (Exception ignored) { }
        }

        // 2) Mods novos do site que ainda não estão aqui.
        if (c != null) {
            Set<String> ignorados = ignorados();
            Path pasta = pastaMods();
            for (Rede.Item it : c.mods()) {
                if (Plataforma.carregado(it.mod()) || comPendente.contains(it.mod())) continue;
                if (ignorados.contains(it.mod())) continue;
                if (Files.exists(pasta.resolve(it.file()))) continue;
                l.add(new Aviso(Tipo.NOVO, it.mod(), it.titulo(), it.desc(), it.versao(), it));
            }
        }
        avisos = List.copyOf(l);
    }

    private static Rede.Item item(Rede.Catalogo c, String mod) {
        if (c == null) return null;
        for (Rede.Item it : c.mods()) if (it.mod().equals(mod)) return it;
        return null;
    }

    static void marcarPendente(String mod, String versao) throws Exception {
        Path f = config().resolve("pendentes").resolve(mod);
        Files.createDirectories(f.getParent());
        Files.writeString(f, versao, StandardCharsets.UTF_8);
    }

    private static Path arqIgnorados() { return config().resolve("avisos-ignorados.txt"); }

    static Set<String> ignorados() {
        Set<String> s = new LinkedHashSet<>();
        try {
            for (String linha : Files.readAllLines(arqIgnorados(), StandardCharsets.UTF_8))
                if (!linha.isBlank()) s.add(linha.trim());
        } catch (Exception ignored) { }
        return s;
    }

    static void ignorar(String mod) {
        Set<String> s = ignorados();
        s.add(mod);
        try {
            Files.createDirectories(arqIgnorados().getParent());
            Files.write(arqIgnorados(), s, StandardCharsets.UTF_8);
        } catch (Exception ignored) { }
        recalcular();
    }
}
