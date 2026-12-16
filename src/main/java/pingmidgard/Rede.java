package pingmidgard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/** Conexao com o Worker da Cloudflare (rota /pings), uma sala por servidor de Minecraft. */
final class Rede {
    /** Mesmo Worker do Autoridade do Mar. Para testar: -Dpingmidgard.worker=ws://127.0.0.1:8787 */
    private static final String BASE = System.getProperty("pingmidgard.worker",
            "ws://127.0.0.1:8787");

    private static final ScheduledExecutorService EXEC = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "PingMidgard-Rede");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    // estado tocado so na thread EXEC
    private static String sala;
    private static UUID uuid;
    private static String nome;
    private static int geracao;
    private static long espera = 2_000;
    private static volatile WebSocket ws;
    private static volatile long ultimaMsg;

    /** Quem mais esta na sala agora (com o mod e conectado). id = uuid, ou um id anonimo se usa apelido. */
    record Membro(String id, String nome, String conta) {}

    static volatile List<Membro> membros = List.of();
    /** O Worker aceitou a assinatura do mestre (config/autoridade/mestre.key) nesta conexao. */
    static volatile boolean mestre;
    /** Pausa do mestre: todos e/ou alguns nicks (minusculos) sem poder pingar ate {@code calarAte}. */
    static volatile boolean calarTodos;
    static volatile Set<String> calarNomes = Set.of();
    static volatile long calarAte;

    /** A mesma chave do mod autoridade: quem tem esse arquivo e o mestre. */
    private static final Path CHAVE_MESTRE = Plataforma.config()
            .resolve("autoridade").resolve("mestre.key");

    static boolean temChaveMestre() {
        return Files.isRegularFile(CHAVE_MESTRE);
    }

    /** Este jogador esta pausado pelo mestre agora (o mestre nunca fica). */
    static boolean calado() {
        if (mestre || calarAte < System.currentTimeMillis()) return false;
        if (calarTodos) return true;
        String a = Perfil.apelido != null ? Perfil.apelido.toLowerCase() : null;
        return nome != null && calarNomes.contains(nome.toLowerCase()) || a != null && calarNomes.contains(a);
    }

    /** Mestre: pausa os pings de todos e/ou destes nicks (vazio e false = libera todo mundo). */
    static void enviarCalar(boolean todos, java.util.Collection<String> nomes) {
        if (!mestre) return;
        JsonObject o = new JsonObject();
        o.addProperty("t", "calar");
        o.addProperty("todos", todos);
        JsonArray a = new JsonArray();
        nomes.forEach(n -> a.add(n.toLowerCase()));
        o.add("nomes", a);
        EXEC.execute(() -> {
            WebSocket w = ws;
            if (w != null) w.sendText(o.toString(), true);
        });
    }

    private static void provarMestre(WebSocket w, String nonce) {
        if (nonce == null || !temChaveMestre()) return;
        try {
            byte[] pkcs8 = Base64.getDecoder().decode(Files.readString(CHAVE_MESTRE).trim());
            Signature sig = Signature.getInstance("Ed25519");
            sig.initSign(KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(pkcs8)));
            sig.update(("pingmestre\n" + nonce).getBytes(StandardCharsets.UTF_8));
            JsonObject o = new JsonObject();
            o.addProperty("t", "mestre");
            o.addProperty("sig", Base64.getEncoder().encodeToString(sig.sign()));
            w.sendText(o.toString(), true);
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] chave do mestre ilegivel: {}", e.toString());
        }
    }

    private static void limparSala() {
        membros = List.of();
        mestre = false;
        calarTodos = false;
        calarNomes = Set.of();
        calarAte = 0;
    }

    static {
        EXEC.scheduleAtFixedRate(Rede::manter, 15, 15, TimeUnit.SECONDS);
    }

    private Rede() {}

    /** Hash do endereco do servidor: quem esta no mesmo servidor cai na mesma sala. */
    /** Mesmo Worker em http(s), para as imagens. */
    static String baseHttp() {
        String b = BASE.replaceAll("/+$", "");
        if (b.startsWith("wss://")) return "https://" + b.substring(6);
        if (b.startsWith("ws://")) return "http://" + b.substring(5);
        return b;
    }

    /** Avisa o Worker que o perfil (cor, imagem, apelido) mudou. */
    static void enviarPerfil() {
        JsonObject o = new JsonObject();
        o.addProperty("t", "perfil");
        Perfil.escrever(o);
        EXEC.execute(() -> {
            WebSocket w = ws;
            if (w != null) w.sendText(o.toString(), true);
        });
    }

    /** Manda ao Worker os nicks silenciados agora (ele deixa de repassar os pings deles). */
    static void enviarSilencio() {
        JsonObject o = new JsonObject();
        o.addProperty("t", "silencio");
        JsonArray a = new JsonArray();
        long agora = System.currentTimeMillis();
        Perfil.MUDOS.forEach((n, ate) -> {
            if (ate > agora) a.add(n);
        });
        o.add("nomes", a);
        // silenciar todos tambem vai, para quem pinga saber que voce nao viu (-1 = para sempre)
        o.addProperty("todosAte", Perfil.silenciarTodos ? -1L : Perfil.silenciarTodosAte > agora ? Perfil.silenciarTodosAte : 0L);
        EXEC.execute(() -> {
            WebSocket w = ws;
            if (w != null) w.sendText(o.toString(), true);
        });
    }

    static String salaDe(String endereco) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256")
                    .digest(("pingmidgard\n" + endereco.trim().toLowerCase()).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 16);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Endereco do servidor de Midgard por tras do SRV de midgardrp.net. */
    private static final String MIDGARD = "midgardrp.net", PROXY_MIDGARD = "proxy.midgardrp.net";

    /** Sala do Cinema Acer: pelo tunel do Playit ou, na maquina do dono, por localhost. */
    static final String CINEMA = "cinema-acer";
    private static final Set<String> CINEMA_ENDERECOS =
            Set.of("cheerleader-graduating.tun.ply.gg", "localhost", "127.0.0.1");

    /** Na sala do cinema o ping e so visual: sem som. */
    static volatile boolean mudo;

    /**
     * Mesmo servidor, mesma sala, seja qual for o endereco digitado: "midgardrp.net", "Midgardrp.net:25565",
     * "proxy.midgardrp.net" ou o IP dele caem todos em "midgardrp.net" (a sala de sempre). Fora de Midgard so tira
     * a porta padrao e o ponto final. Faz DNS: chamar fora da thread de render.
     */
    static String enderecoCanonico(String digitado, java.net.SocketAddress remoto) {
        String h = digitado.trim().toLowerCase();
        if (h.endsWith(":25565")) h = h.substring(0, h.length() - 6);
        while (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        if (h.equals(MIDGARD) || h.endsWith("." + MIDGARD)) return MIDGARD;
        String semPorta = h.indexOf(':') == h.lastIndexOf(':') && h.indexOf(':') > 0 ? h.substring(0, h.indexOf(':')) : h;
        if (CINEMA_ENDERECOS.contains(semPorta)) return CINEMA;
        try {
            Set<String> ips = new HashSet<>();
            for (java.net.InetAddress a : java.net.InetAddress.getAllByName(PROXY_MIDGARD)) ips.add(a.getHostAddress());
            String hostSemPorta = h.indexOf(':') == h.lastIndexOf(':') && h.indexOf(':') > 0 ? h.substring(0, h.indexOf(':')) : h;
            if (ips.contains(hostSemPorta)) return MIDGARD;
            if (remoto instanceof java.net.InetSocketAddress r && r.getAddress() != null
                    && ips.contains(r.getAddress().getHostAddress())) return MIDGARD;
        } catch (Exception e) {
            PingMod.LOG.warn("[ping] nao resolveu {}: {}", PROXY_MIDGARD, e.toString());
        }
        return h;
    }

    /** Entra na sala do servidor {@code endereco} (como digitado); {@code remoto} e o socket da conexao. */
    static void conectar(String endereco, java.net.SocketAddress remoto, UUID jogador, String nomeJogador) {
        EXEC.execute(() -> {
            fechar();
            String canonico = enderecoCanonico(endereco, remoto);
            mudo = CINEMA.equals(canonico);
            // So funciona em Midgard (hoje pausado pelo mestre no Worker) e no cinema; o resto fica sem sala.
            if (!canonico.equals(MIDGARD) && !mudo && !canonico.equals("singleplayer")) {
                PingMod.LOG.info("[ping] desligado em {}", canonico);
                sala = null;
                return;
            }
            PingMod.LOG.info("[ping] sala de {}", canonico);
            sala = salaDe(canonico);
            uuid = jogador;
            nome = nomeJogador;
            espera = 2_000;
            abrir(++geracao);
        });
    }

    static void desconectar() {
        EXEC.execute(() -> {
            sala = null;
            geracao++;
            fechar();
        });
    }

    /** Envia a marca do ping {@code slot} da roda; false se nao ha conexao no momento. */
    static boolean enviar(String dim, BlockPos pos, int slot, Direction face, UUID alvo) {
        WebSocket w = ws;
        if (w == null) return false;
        Perfil.Slot sl = Perfil.SLOTS[slot];
        JsonObject o = new JsonObject();
        o.addProperty("t", "marca");
        o.addProperty("dim", dim);
        o.addProperty("x", pos.getX());
        o.addProperty("y", pos.getY());
        o.addProperty("z", pos.getZ());
        o.addProperty("slot", slot);
        o.addProperty("img", sl.img);
        o.addProperty("texto", sl.texto);
        o.addProperty("face", face.getSerializedName());
        o.addProperty("dur", sl.duracao);
        if (alvo != null) o.addProperty("alvo", alvo.toString());
        if (!(sl.exceto && sl.nomes.isEmpty())) {
            JsonArray a = new JsonArray();
            sl.nomes.forEach(a::add);
            o.add(sl.exceto ? "exceto" : "para", a);
        }
        // quem eu vejo por perto: o Worker responde "cegos" com os que nao vao ver este ping
        JsonArray perto = new JsonArray();
        Cegos.perto().forEach(perto::add);
        o.add("perto", perto);
        EXEC.execute(() -> {
            if (ws == w) w.sendText(o.toString(), true);
        });
        return true;
    }

    private static void abrir(int g) {
        if (sala == null || g != geracao) return;
        String url = BASE.replaceAll("/+$", "") + "/pings?sala=" + URLEncoder.encode(sala, StandardCharsets.UTF_8);
        HTTP.newWebSocketBuilder().buildAsync(URI.create(url), new Ouvinte(g)).whenComplete((w, erro) -> EXEC.execute(() -> {
            if (erro != null) {
                PingMod.LOG.warn("[ping] sem conexao com o Worker: {}", erro.toString());
                reagendar(g);
                return;
            }
            if (g != geracao) {
                w.abort();
                return;
            }
            ws = w;
            ultimaMsg = System.currentTimeMillis();
            JsonObject join = new JsonObject();
            join.addProperty("t", "join");
            join.addProperty("uuid", uuid.toString());
            join.addProperty("name", nome);
            Perfil.escrever(join);
            w.sendText(join.toString(), true);
            if (!Perfil.MUDOS.isEmpty() || Perfil.tudoMudo()) enviarSilencio();
        }));
    }

    private static void reagendar(int g) {
        if (sala == null || g != geracao) return;
        long ms = espera;
        espera = Math.min(espera * 2, 60_000);
        EXEC.schedule(() -> abrir(g), ms, TimeUnit.MILLISECONDS);
    }

    private static void fechar() {
        WebSocket w = ws;
        ws = null;
        limparSala();
        if (w != null) {
            try {
                w.sendClose(WebSocket.NORMAL_CLOSURE, "tchau");
            } catch (Exception ignored) {
            }
            w.abort();
        }
    }

    /** Keepalive (o Worker responde "pong" sem acordar o Durable Object) e deteccao de conexao morta. */
    private static void manter() {
        WebSocket w = ws;
        if (w == null) return;
        if (System.currentTimeMillis() - ultimaMsg > 45_000) {
            PingMod.LOG.warn("[ping] conexao parada, reconectando");
            int g = geracao;
            fechar();
            reagendar(g);
            return;
        }
        w.sendText("ping", true);
    }

    private static void receber(String texto) {
        ultimaMsg = System.currentTimeMillis();
        if (texto.equals("pong")) return;
        JsonObject m;
        try {
            m = JsonParser.parseString(texto).getAsJsonObject();
        } catch (Exception e) {
            return;
        }
        String t = m.has("t") ? m.get("t").getAsString() : "";
        switch (t) {
            case "ok" -> {
                espera = 2_000;
                if (m.has("nonce") && !m.get("nonce").isJsonNull()) {
                    WebSocket w = ws;
                    if (w != null) provarMestre(w, m.get("nonce").getAsString());
                }
            }
            case "membros" -> {
                List<Membro> l = new ArrayList<>();
                try {
                    for (var e : m.getAsJsonArray("lista")) {
                        JsonObject o = e.getAsJsonObject();
                        String n = Perfil.limparApelido(o.get("name").getAsString());
                        if (n == null) continue;
                        String conta = o.has("conta") && !o.get("conta").isJsonNull() ? o.get("conta").getAsString() : null;
                        l.add(new Membro(o.get("id").getAsString(), n, conta));
                    }
                } catch (Exception e) {
                    PingMod.LOG.warn("[ping] lista de membros invalida");
                }
                membros = List.copyOf(l);
            }
            case "mestre" -> {
                mestre = m.has("ok") && m.get("ok").getAsBoolean();
                if (mestre) PingMod.LOG.info("[ping] controle mestre ativo");
                else PingMod.LOG.warn("[ping] o Worker recusou a chave do mestre");
            }
            case "calar" -> {
                Set<String> n = new HashSet<>();
                if (m.has("nomes")) for (var e : m.getAsJsonArray("nomes")) n.add(e.getAsString().toLowerCase());
                boolean antes = calado();
                calarTodos = m.has("todos") && m.get("todos").getAsBoolean();
                calarNomes = Set.copyOf(n);
                calarAte = m.has("ate") ? m.get("ate").getAsLong() : 0;
                boolean agora = calado();
                if (antes != agora) Minecraft.getInstance().execute(() -> PingMod.avisoCalado(agora));
            }
            case "calado" -> Minecraft.getInstance().execute(() -> PingMod.avisoCalado(true));
            case "marca" -> {
                try {
                    UUID de = UUID.fromString(m.get("uuid").getAsString());
                    String quem = m.get("name").getAsString();
                    String dim = m.get("dim").getAsString();
                    BlockPos pos = new BlockPos(m.get("x").getAsInt(), m.get("y").getAsInt(), m.get("z").getAsInt());
                    Integer cor = m.has("cor") && !m.get("cor").isJsonNull() ? m.get("cor").getAsInt() & 0xFFFFFF : null;
                    String img = m.has("img") && !m.get("img").isJsonNull() ? m.get("img").getAsString() : null;
                    if (!Imagens.hashValido(img)) img = null;
                    String imagem = img;
                    String nomeVisto = Perfil.limparApelido(quem);
                    if (nomeVisto == null) nomeVisto = "?";
                    String visto = nomeVisto;
                    String rotulo = m.has("texto") && !m.get("texto").isJsonNull() ? Perfil.limparApelido(m.get("texto").getAsString()) : null;
                    Direction face = m.has("face") && !m.get("face").isJsonNull() ? Direction.byName(m.get("face").getAsString()) : null;
                    if (face == null) face = Direction.UP;
                    UUID alvo = null;
                    try {
                        if (m.has("alvo") && !m.get("alvo").isJsonNull()) alvo = UUID.fromString(m.get("alvo").getAsString());
                    } catch (Exception ignored) {
                    }
                    int dur = m.has("dur") && !m.get("dur").isJsonNull() ? Perfil.duracao(m.get("dur").getAsInt()) : Perfil.DUR_PADRAO;
                    Direction f2 = face;
                    UUID a2 = alvo;
                    Minecraft.getInstance().execute(() -> PingMod.recebido(de, visto, dim, pos, cor, imagem, rotulo, f2, a2, dur));
                } catch (Exception e) {
                    PingMod.LOG.warn("[ping] marca invalida: {}", texto);
                }
            }
            case "cegos" -> {
                List<String> l = new ArrayList<>();
                try {
                    for (var e : m.getAsJsonArray("nomes")) l.add(e.getAsString());
                } catch (Exception e) {
                    PingMod.LOG.warn("[ping] cegos invalido: {}", texto);
                }
                Minecraft.getInstance().execute(() -> Cegos.definir(l));
            }
            case "tirar" -> {
                try {
                    UUID de = UUID.fromString(m.get("uuid").getAsString());
                    Minecraft.getInstance().execute(() -> Marcas.tirar(de));
                } catch (Exception e) {
                    PingMod.LOG.warn("[ping] tirar invalido: {}", texto);
                }
            }
            case "limite" -> {
                long falta = m.has("falta") ? m.get("falta").getAsLong() : Limite.JANELA_MS;
                Minecraft.getInstance().execute(() -> PingMod.limiteDoWorker(falta));
            }
            case "error" -> PingMod.LOG.warn("[ping] Worker: {}", m.get("error"));
            default -> {}
        }
    }

    private static final class Ouvinte implements WebSocket.Listener {
        private final int g;
        private final StringBuilder parcial = new StringBuilder();

        Ouvinte(int g) {
            this.g = g;
        }

        @Override
        public CompletionStage<?> onText(WebSocket w, CharSequence dados, boolean ultimo) {
            parcial.append(dados);
            if (ultimo) {
                String s = parcial.toString();
                parcial.setLength(0);
                EXEC.execute(() -> {
                    if (g == geracao) receber(s);
                });
            }
            w.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket w, int codigo, String motivo) {
            EXEC.execute(() -> perdeu(w, "fechou " + codigo + " " + motivo));
            return null;
        }

        @Override
        public void onError(WebSocket w, Throwable erro) {
            EXEC.execute(() -> perdeu(w, erro.toString()));
        }

        private void perdeu(WebSocket w, String porque) {
            if (g != geracao || ws != w) return;
            PingMod.LOG.warn("[ping] conexao caiu ({}), reconectando", porque);
            ws = null;
            limparSala();
            reagendar(g);
        }
    }
}
