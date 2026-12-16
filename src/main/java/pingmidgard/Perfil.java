package pingmidgard;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Personalizacao do proprio ping: cor, imagem e apelido. Fica em config/pingmidgard.json. */
final class Perfil {
    static final int MAX_BYTES = 500_000;
    private static final int LADO_MAX = 256;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** null = cor automatica (tirada do UUID). */
    static Integer cor;
    /** Legado (1.2): imagem unica do perfil. Migra para o slot 1 da roda. */
    static String img;
    /** null = nome da conta. */
    static String apelido;
    /** Chave secreta (so neste PC) que prova ao Worker quem enviou cada imagem; permite apagar a antiga. */
    private static String chave;

    /** Quantos pings personalizados a roda tem. */
    static final int PINGS = 9;
    /** Pings da roda: 0 = padrao (seta + nome), 1..PINGS = personalizados. */
    static final Slot[] SLOTS = new Slot[PINGS + 1];
    static boolean abrirAoLogar = true;
    /** Volume dos pings que este jogador ouve, 0..100 (so muda o que ele mesmo escuta). */
    static int volume = 100;
    static boolean silenciarTodos;
    /** Silencio geral temporario (ms epoch); 0 = desligado. */
    static long silenciarTodosAte;

    static boolean tudoMudo() {
        return silenciarTodos || silenciarTodosAte > System.currentTimeMillis();
    }
    /** nick (minusculo) -> ate quando fica silenciado (Long.MAX_VALUE = sempre). */
    static final Map<String, Long> MUDOS = new LinkedHashMap<>();

    static {
        for (int i = 0; i < SLOTS.length; i++) SLOTS[i] = new Slot();
    }

    /** Um ping da roda: imagem, texto e para quem aparece. */
    /** Duracao de um ping, em segundos: o padrao (e do ping padrao) e o intervalo que da para escolher. */
    static final int DUR_PADRAO = 8, DUR_MIN = 3, DUR_MAX = 30;

    static int duracao(int s) {
        return Math.max(DUR_MIN, Math.min(DUR_MAX, s));
    }

    static final class Slot {
        String img;
        String texto;
        /** Quanto tempo o ping fica na tela, em segundos (DUR_MIN..DUR_MAX). */
        int duracao = DUR_PADRAO;
        /** true = todos menos {@link #nomes}; false = so {@link #nomes}. */
        boolean exceto = true;
        final Set<String> nomes = new LinkedHashSet<>();

        boolean vazio() {
            return img == null && texto == null;
        }

        boolean ve(String nome) {
            return exceto != nomes.contains(nome.toLowerCase());
        }

        void marcar(String nome, boolean ve) {
            String n = nome.toLowerCase();
            if (ve == exceto) nomes.remove(n);
            else nomes.add(n);
        }

        void todos(boolean ve) {
            exceto = ve;
            nomes.clear();
        }

        Slot copia() {
            Slot c = new Slot();
            c.img = img;
            c.texto = texto;
            c.duracao = duracao;
            c.exceto = exceto;
            c.nomes.addAll(nomes);
            return c;
        }

        void copiarDe(Slot o) {
            img = o.img;
            texto = o.texto;
            duracao = o.duracao;
            exceto = o.exceto;
            nomes.clear();
            nomes.addAll(o.nomes);
        }

        JsonObject json() {
            JsonObject o = new JsonObject();
            o.addProperty("img", img);
            o.addProperty("texto", texto);
            o.addProperty("duracao", duracao);
            o.addProperty("exceto", exceto);
            JsonArray a = new JsonArray();
            nomes.forEach(a::add);
            o.add("nomes", a);
            return o;
        }

        void ler(JsonObject o) {
            img = o.has("img") && !o.get("img").isJsonNull() ? o.get("img").getAsString() : null;
            if (img != null && !img.matches("[0-9a-f]{64}")) img = null;
            texto = o.has("texto") && !o.get("texto").isJsonNull() ? limparApelido(o.get("texto").getAsString()) : null;
            duracao = o.has("duracao") ? duracao(o.get("duracao").getAsInt()) : DUR_PADRAO;
            exceto = !o.has("exceto") || o.get("exceto").getAsBoolean();
            nomes.clear();
            if (o.has("nomes")) for (var e : o.getAsJsonArray("nomes")) nomes.add(e.getAsString().toLowerCase());
        }
    }

    /** Jogador silenciado agora (o de 1 hora expira sozinho). */
    static boolean mudo(String nome) {
        Long ate = MUDOS.get(nome.toLowerCase());
        return ate != null && ate > System.currentTimeMillis();
    }

    /** Remove silencios de 1 hora vencidos; true se mudou algo. */
    static boolean vencerMudos() {
        long agora = System.currentTimeMillis();
        return MUDOS.values().removeIf(ate -> ate <= agora);
    }

    private Perfil() {}

    static Path pasta() {
        return Plataforma.config().resolve("pingmidgard");
    }

    private static Path arquivo() {
        return Plataforma.config().resolve("pingmidgard.json");
    }

    static void carregar() {
        try {
            Path f = arquivo();
            if (!Files.exists(f)) return;
            JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            cor = o.has("cor") && !o.get("cor").isJsonNull() ? o.get("cor").getAsInt() & 0xFFFFFF : null;
            img = o.has("img") && !o.get("img").isJsonNull() ? o.get("img").getAsString() : null;
            if (img != null && !img.matches("[0-9a-f]{64}")) img = null;
            apelido = o.has("apelido") && !o.get("apelido").isJsonNull() ? limparApelido(o.get("apelido").getAsString()) : null;
            chave = o.has("chave") && !o.get("chave").isJsonNull() ? o.get("chave").getAsString() : null;
            if (chave != null && !chave.matches("[0-9a-f]{64}")) chave = null;
            if (o.has("slots")) {
                var a = o.getAsJsonArray("slots");
                for (int i = 0; i < SLOTS.length && i < a.size(); i++) SLOTS[i].ler(a.get(i).getAsJsonObject());
            } else if (img != null) {
                SLOTS[1].img = img; // 1.2 -> 1.3: a imagem do perfil vira o primeiro ping da roda
            }
            img = null;
            if (o.has("abrirAoLogar")) abrirAoLogar = o.get("abrirAoLogar").getAsBoolean();
            if (o.has("volume")) volume = Math.max(0, Math.min(100, o.get("volume").getAsInt()));
            if (o.has("silenciarTodos")) silenciarTodos = o.get("silenciarTodos").getAsBoolean();
            if (o.has("silenciarTodosAte")) silenciarTodosAte = o.get("silenciarTodosAte").getAsLong();
            MUDOS.clear();
            if (o.has("mudos")) for (var e : o.getAsJsonObject("mudos").entrySet()) MUDOS.put(e.getKey().toLowerCase(), e.getValue().getAsLong());
            vencerMudos();
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] config invalida: {}", e.toString());
        }
    }

    static void salvar() {
        JsonObject o = new JsonObject();
        o.addProperty("cor", cor);
        o.addProperty("apelido", apelido);
        o.addProperty("chave", chave);
        JsonArray a = new JsonArray();
        for (Slot sl : SLOTS) a.add(sl.json());
        o.add("slots", a);
        o.addProperty("abrirAoLogar", abrirAoLogar);
        o.addProperty("volume", volume);
        o.addProperty("silenciarTodos", silenciarTodos);
        o.addProperty("silenciarTodosAte", silenciarTodosAte);
        JsonObject m = new JsonObject();
        MUDOS.forEach(m::addProperty);
        o.add("mudos", m);
        try {
            Files.writeString(arquivo(), GSON.toJson(o));
        } catch (IOException e) {
            PingMod.LOG.warn("[ping] nao salvou a config: {}", e.toString());
        }
    }

    static String limparApelido(String s) {
        if (s == null) return null;
        s = s.replaceAll("[\\p{Cntrl}§]", "").trim();
        if (s.length() > 24) s = s.substring(0, 24);
        return s.isEmpty() ? null : s;
    }

    /** Campos do perfil para as mensagens do Worker (join e perfil). */
    static void escrever(JsonObject o) {
        o.addProperty("cor", cor);
        o.addProperty("img", (String) null); // a imagem agora vai em cada ping (slot)
        o.addProperty("apelido", apelido);
    }

    /** Id que os outros veem: com apelido o Worker troca o uuid real por um derivado dele (igual a este). */
    static java.util.UUID idPublico(java.util.UUID real, String apelidoAtual) {
        if (apelidoAtual == null) return real;
        String h = sha256(("pingmidgard-anon" + (char) 10 + real).getBytes(StandardCharsets.UTF_8));
        return java.util.UUID.fromString(h.substring(0, 8) + "-" + h.substring(8, 12) + "-4" + h.substring(13, 16)
                + "-8" + h.substring(17, 20) + "-" + h.substring(20, 32));
    }

    private static synchronized String chave() {
        if (chave == null) {
            byte[] b = new byte[32];
            new java.security.SecureRandom().nextBytes(b);
            chave = HexFormat.of().formatHex(b);
            salvar();
        }
        return chave;
    }

    // ---------- imagem ----------

    static boolean ehPng(byte[] b) {
        byte[] sig = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'};
        if (b.length < sig.length) return false;
        for (int i = 0; i < sig.length; i++) if (b[i] != sig[i]) return false;
        return true;
    }

    /** Resultado de {@link #comprimir}: o png pronto e quantos pixels de fundo foram tirados (-1 = nao pedido). */
    record Comprimida(byte[] png, int fundo) { }

    static byte[] comprimir(byte[] original) throws IOException {
        return comprimir(original, false).png();
    }

    /**
     * Le a imagem (PNG, JPG, GIF = 1o quadro, BMP, TIFF), opcionalmente tira o fundo liso, corta as
     * bordas totalmente transparentes, reduz para no maximo 256 px no lado maior e grava como png.
     * Repete menor enquanto passar de 500 KB.
     */
    static Comprimida comprimir(byte[] original, boolean tirarFundo) throws IOException {
        BufferedImage img = ler(original);
        int w0 = img.getWidth(), h0 = img.getHeight();
        int[] px = img.getRGB(0, 0, w0, h0, null, 0, w0);
        img = null;
        int fundo = tirarFundo ? Fundo.remover(px, w0, h0) : -1;
        int[] r = recorte(px, w0, h0);
        if (r == null) throw new IOException("A imagem é toda transparente.");
        int w = r[2] - r[0], h = r[3] - r[1];
        int lado = LADO_MAX;
        while (true) {
            double k = Math.min(1.0, (double) lado / Math.max(w, h));
            int nw = Math.max(1, (int) Math.round(w * k)), nh = Math.max(1, (int) Math.round(h * k));
            int[] nova = reduzir(px, w0, r[0], r[1], w, h, nw, nh);
            BufferedImage saida = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
            saida.setRGB(0, 0, nw, nh, nova, 0, nw);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            if (!ImageIO.write(saida, "png", bos)) throw new IOException("Não consegui gravar o PNG.");
            byte[] png = bos.toByteArray();
            if (png.length < MAX_BYTES) return new Comprimida(png, fundo);
            lado = (int) (lado * 0.75);
            if (lado < 16) throw new IOException("Não consegui comprimir para menos de 500 KB.");
        }
    }

    /** Decodifica com o ImageIO, recusando antes de alocar imagens gigantes. */
    private static BufferedImage ler(byte[] b) throws IOException {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(b))) {
            Iterator<ImageReader> it = in == null ? null : ImageIO.getImageReaders(in);
            if (it == null || !it.hasNext()) {
                boolean webp = b.length > 12 && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
                throw new IOException(webp ? "WEBP não é suportado; salve como PNG ou JPG."
                        : "Formato não suportado (use PNG, JPG, GIF ou BMP).");
            }
            ImageReader leitor = it.next();
            try {
                leitor.setInput(in, true, false);
                long n = (long) leitor.getWidth(0) * leitor.getHeight(0);
                if (n > 25_000_000L) throw new IOException("Imagem grande demais (máx. 25 megapixels).");
                BufferedImage img = leitor.read(0);
                if (img == null) throw new IOException("Não consegui ler a imagem.");
                return img;
            } finally {
                leitor.dispose();
            }
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Não consegui ler a imagem (" + e.getClass().getSimpleName() + ").");
        }
    }

    /** {x0, y0, x1, y1} da area com algum pixel visivel; null se tudo transparente. */
    private static int[] recorte(int[] px, int iw, int ih) {
        int x0 = iw, y0 = ih, x1 = -1, y1 = -1;
        for (int y = 0; y < ih; y++) {
            for (int x = 0; x < iw; x++) {
                if ((px[y * iw + x] >>> 24) > 8) {
                    if (x < x0) x0 = x;
                    if (y < y0) y0 = y;
                    if (x > x1) x1 = x;
                    if (y > y1) y1 = y;
                }
            }
        }
        return x1 < 0 ? null : new int[]{x0, y0, x1 + 1, y1 + 1};
    }

    /** Reducao por media de area, com a cor pesada pelo alfa (sem halo escuro nas bordas). Pixels ARGB. */
    private static int[] reduzir(int[] src, int iw, int sx, int sy, int w, int h, int nw, int nh) {
        int[] dst = new int[nw * nh];
        for (int y = 0; y < nh; y++) {
            int ya = sy + y * h / nh, yb = Math.max(ya + 1, sy + (y + 1) * h / nh);
            for (int x = 0; x < nw; x++) {
                int xa = sx + x * w / nw, xb = Math.max(xa + 1, sx + (x + 1) * w / nw);
                long sa = 0, s1 = 0, s2 = 0, s3 = 0;
                int n = 0;
                for (int yy = ya; yy < yb; yy++) {
                    for (int xx = xa; xx < xb; xx++) {
                        int p = src[yy * iw + xx];
                        int a = p >>> 24;
                        sa += a;
                        s1 += (long) (p >> 16 & 255) * a;
                        s2 += (long) (p >> 8 & 255) * a;
                        s3 += (long) (p & 255) * a;
                        n++;
                    }
                }
                int a = (int) (sa / n);
                int c1 = sa == 0 ? 0 : (int) (s1 / sa), c2 = sa == 0 ? 0 : (int) (s2 / sa), c3 = sa == 0 ? 0 : (int) (s3 / sa);
                dst[y * nw + x] = a << 24 | c1 << 16 | c2 << 8 | c3;
            }
        }
        return dst;
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Envia o png ja comprimido para o Worker e devolve o hash com que ficou guardado. */
    static String enviar(byte[] png) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(Rede.baseHttp() + "/pings/img"))
                .timeout(Duration.ofSeconds(30))
                .header("content-type", "image/png")
                .header("x-dono", chave())
                .PUT(HttpRequest.BodyPublishers.ofByteArray(png)).build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonObject o;
        try {
            o = JsonParser.parseString(resp.body()).getAsJsonObject();
        } catch (Exception e) {
            throw new IOException("Resposta inesperada do servidor (" + resp.statusCode() + ").");
        }
        if (resp.statusCode() != 200 || !o.has("hash")) {
            throw new IOException(o.has("error") ? o.get("error").getAsString() : "Erro " + resp.statusCode());
        }
        String hash = o.get("hash").getAsString();
        if (!hash.equals(sha256(png))) throw new IOException("O servidor guardou um arquivo diferente.");
        return hash;
    }

    /**
     * Avisa o Worker quais imagens estao nos pings da roda. As outras que este PC enviou
     * sao apagadas de la na hora. Roda fora da thread do jogo; falha so fica no log.
     */
    static void confirmar() {
        if (chave == null) return; // nunca enviou imagem deste PC: nada para apagar
        JsonObject o = new JsonObject();
        JsonArray a = new JsonArray();
        for (Slot sl : SLOTS) if (sl.img != null) a.add(sl.img);
        o.add("hashes", a);
        HttpRequest req = HttpRequest.newBuilder(URI.create(Rede.baseHttp() + "/pings/img/usar"))
                .timeout(Duration.ofSeconds(15))
                .header("content-type", "application/json")
                .header("x-dono", chave)
                .POST(HttpRequest.BodyPublishers.ofString(o.toString())).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((r, e) -> {
            if (e != null) PingMod.LOG.warn("[ping] confirmar imagem: {}", e.toString());
            else PingMod.LOG.info("[ping] confirmar imagem: {} {}", r.statusCode(), r.body());
        });
    }

    /** Baixa um png pelo hash (confere o hash). */
    static byte[] baixar(String hash) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(Rede.baseHttp() + "/pings/img/" + hash))
                .timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<byte[]> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() != 200) throw new IOException("HTTP " + resp.statusCode());
        byte[] b = resp.body();
        if (b.length > MAX_BYTES || !ehPng(b) || !hash.equals(sha256(b))) throw new IOException("imagem invalida");
        return b;
    }
}
