package modsplusavisos;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conversa com o site do Mods Plus. Tudo que vem de lá é conferido pela assinatura Ed25519. */
final class Rede {
    static final String SITE = System.getProperty("modsplus.site", "http://127.0.0.1:8787");
    // Mesma chave pública dos atualizadores dos Mods Plus (site-mods-midgard/updater/pubkey.txt).
    private static final String PUBKEY = "ywQCdxXMAKVWlIlE2DR38Q7Oi+TziYFzf9s7Y3My4m4=";
    static final Pattern NOME = Pattern.compile("[A-Za-z0-9._+-]+\\.jar");
    static final Pattern ID = Pattern.compile("[a-z0-9_-]{1,64}");

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build();

    record Item(String mod, String titulo, String desc, String versao, String file, String sha256, boolean obrigatorio) { }
    record Catalogo(long seq, List<Item> mods) { }

    private Rede() { }

    /** Baixa e confere o catálogo assinado (atualizacoes/catalogo.json). */
    static Catalogo catalogo() throws Exception {
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(SITE + "/atualizacoes/catalogo" + Plataforma.SUFIXO + ".json"))
                .timeout(Duration.ofSeconds(10)).header("Cache-Control", "no-cache").build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (r.statusCode() != 200) throw new IllegalStateException("catálogo HTTP " + r.statusCode());
        String manifest = campo(r.body(), "manifest");
        if (!confere(manifest, campo(r.body(), "sig"))) throw new SecurityException("assinatura do catálogo inválida");
        long seq = Long.parseLong(numero(manifest, "seq"));
        List<Item> lista = new ArrayList<>();
        Matcher m = Pattern.compile("\\{[^{}]*\\}").matcher(manifest.substring(manifest.indexOf('[')));
        while (m.find()) {
            String o = m.group();
            Item it = new Item(campo(o, "mod"), campo(o, "titulo"), campo(o, "desc"), campo(o, "versao"),
                    campo(o, "file"), campo(o, "sha256").toLowerCase(), "sim".equals(campo(o, "obrigatorio")));
            if (ID.matcher(it.mod()).matches() && NOME.matcher(it.file()).matches()) lista.add(it);
        }
        return new Catalogo(seq, lista);
    }

    /** Baixa o jar para a pasta de mods, confere o sha256 e só então dá o nome final. */
    static void baixar(Item it, Path pasta) throws Exception {
        Path tmp = pasta.resolve(it.file() + ".parcial");
        HttpResponse<Path> d = HTTP.send(HttpRequest.newBuilder(URI.create(SITE + "/files/" + it.file()))
                .timeout(Duration.ofMinutes(3)).build(), HttpResponse.BodyHandlers.ofFile(tmp));
        if (d.statusCode() != 200) { Files.deleteIfExists(tmp); throw new IllegalStateException("download HTTP " + d.statusCode()); }
        if (!it.sha256().equals(sha256(tmp))) { Files.deleteIfExists(tmp); throw new SecurityException("arquivo baixado não confere"); }
        Files.move(tmp, pasta.resolve(it.file()), StandardCopyOption.REPLACE_EXISTING);
    }

    static boolean confere(String texto, String sigB64) throws Exception {
        byte[] prefixo = HexFormat.of().parseHex("302a300506032b6570032100");
        byte[] chave = Base64.getDecoder().decode(PUBKEY);
        byte[] der = new byte[prefixo.length + chave.length];
        System.arraycopy(prefixo, 0, der, 0, prefixo.length);
        System.arraycopy(chave, 0, der, prefixo.length, chave.length);
        PublicKey pk = KeyFactory.getInstance("Ed25519").generatePublic(new X509EncodedKeySpec(der));
        Signature v = Signature.getInstance("Ed25519");
        v.initVerify(pk);
        v.update(texto.getBytes(StandardCharsets.UTF_8));
        return v.verify(Base64.getDecoder().decode(sigB64));
    }

    static String sha256(Path p) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(p)) {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) > 0; ) md.update(b, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    // JSON mínimo: só lê os campos simples do nosso próprio formato.
    static String campo(String json, String k) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*\"((?:[^\"\\\\]++|\\\\.)*+)\"").matcher(json);
        if (!m.find()) throw new IllegalStateException("faltou " + k);
        return m.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
    }

    static String numero(String json, String k) {
        Matcher m = Pattern.compile("\"" + k + "\"\\s*:\\s*(\\d+)").matcher(json);
        if (!m.find()) throw new IllegalStateException("faltou " + k);
        return m.group(1);
    }
}
