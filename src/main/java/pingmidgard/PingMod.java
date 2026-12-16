package pingmidgard;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lógica do Ping, igual nos dois loaders. A entrada fica em PingFabric (Fabric) e PingNeoForge (NeoForge). */
public final class PingMod {
    static final Logger LOG = LoggerFactory.getLogger("pingmidgard");

    static final double ALCANCE = 200;
    /** Segurar a tecla por mais que isso abre a roda; soltar antes faz o ping padrao. */
    private static final long SEGURAR_MS = 220;
    /** Ticks com a tela livre antes de abrir as configs no login (CPM Hotkeys espera 20, Armor Glass 60). */
    private static final int ESPERA_LOGIN = 40;

    static KeyMapping tecla, teclaConfig;
    /** Atalho individual de cada ping personalizado (1..9; o indice 0 nao e usado). Sem tecla por padrao. */
    static final KeyMapping[] teclasSlot = new KeyMapping[Perfil.PINGS + 1];
    private static final Limite LIMITE = new Limite();
    private static long apertouEm;
    private static boolean esperarSoltar;
    private static boolean loginPendente;
    private static int loginLivre;
    private static int relogio;

    /** Para onde o jogador esta mirando: bloco (com a face) ou jogador. */
    record Mira(BlockPos pos, Direction face, UUID alvo, String nomeAlvo) {}

    /** Cria os atalhos (o loader registra a lista) e carrega o perfil. Chamado uma vez ao iniciar. */
    static List<KeyMapping> iniciar() {
        List<KeyMapping> todas = new ArrayList<>();
        tecla = new KeyMapping("key.pingmidgard.ping",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.pingmidgard");
        teclaConfig = new KeyMapping("key.pingmidgard.perfil",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "key.categories.pingmidgard");
        todas.add(tecla);
        todas.add(teclaConfig);
        for (int i = 1; i <= Perfil.PINGS; i++) {
            teclasSlot[i] = new KeyMapping("key.pingmidgard.slot" + i,
                    InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), "key.categories.pingmidgard");
            todas.add(teclasSlot[i]);
        }
        Perfil.carregar();
        return todas;
    }

    /** Entrou num servidor (ou mundo local). {@code remoto} = endereço da conexão. */
    static void entrou(Minecraft mc, java.net.SocketAddress remoto) {
        ServerData srv = mc.getCurrentServer();
        // singleplayer/LAN sem ServerData: sala local (so voce, util para testar)
        String endereco = srv != null ? srv.ip : "singleplayer";
        Rede.conectar(endereco, srv != null ? remoto : null,
                mc.getUser().getProfileId(), mc.getUser().getName());
        // repete a confirmacao das imagens salvas (caso o Salvar tenha sido feito sem internet)
        Perfil.confirmar();
        loginPendente = Perfil.abrirAoLogar;
        loginLivre = 0;
    }

    static void saiu() {
        Rede.desconectar();
        Marcas.limpar();
        Cegos.limpar();
        loginPendente = false;
    }

    static void tick(Minecraft mc) {
        boolean noJogo = mc.player != null && mc.level != null;
        while (tecla.consumeClick()) {
            // o estado e lido por isDown (toque = ping padrao, segurar = roda)
        }
        if (noJogo && mc.screen == null) {
            boolean baixo = tecla.isDown();
            if (esperarSoltar) {
                if (!baixo) esperarSoltar = false;
            } else if (baixo) {
                long agora = System.currentTimeMillis();
                if (apertouEm == 0) apertouEm = agora;
                else if (agora - apertouEm >= SEGURAR_MS) {
                    apertouEm = 0;
                    esperarSoltar = true;
                    mc.setScreen(new TelaRoda(mira(mc)));
                }
            } else if (apertouEm != 0) {
                apertouEm = 0;
                pingar(mc, 0, mira(mc));
            }
        } else {
            apertouEm = 0;
        }
        while (teclaConfig.consumeClick()) if (noJogo && mc.screen == null) mc.setScreen(new TelaConfig(null));
        for (int i = 1; i <= Perfil.PINGS; i++) {
            while (teclasSlot[i].consumeClick()) if (noJogo && mc.screen == null) pingarSlot(mc, i, mira(mc));
        }

        // configs no login: espera a tela ficar livre um tempo (outros mods abrem os paineis deles antes)
        if (loginPendente && noJogo) {
            if (mc.screen == null && mc.getOverlay() == null) loginLivre++;
            else loginLivre = 0;
            if (loginLivre >= ESPERA_LOGIN) {
                loginPendente = false;
                mc.setScreen(new TelaConfig(null));
            }
        }

        if (++relogio % 20 == 0 && Perfil.vencerMudos()) {
            Perfil.salvar();
            Rede.enviarSilencio();
        }
        if (DEBUG != null && noJogo) depurar(mc);
    }

    /** Jogador na mira (ate o primeiro bloco) ou o bloco com a face atingida; null se nada ao alcance. */
    static Mira mira(Minecraft mc) {
        Entity olho = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        if (olho == null) return null;
        HitResult bloco = olho.pick(ALCANCE, 1f, false);
        Vec3 de = olho.getEyePosition(1f), dir = olho.getViewVector(1f), ate = de.add(dir.scale(ALCANCE));
        double max = bloco.getType() == HitResult.Type.BLOCK ? de.distanceToSqr(bloco.getLocation()) : ALCANCE * ALCANCE;
        AABB caixa = olho.getBoundingBox().expandTowards(dir.scale(ALCANCE)).inflate(1);
        EntityHitResult ent = ProjectileUtil.getEntityHitResult(olho, de, ate, caixa,
                e -> e instanceof Player && e != mc.player && e != olho && !e.isSpectator(), max);
        if (ent != null) {
            Entity e = ent.getEntity();
            return new Mira(e.blockPosition(), Direction.UP, e.getUUID(), e.getName().getString());
        }
        if (bloco.getType() == HitResult.Type.BLOCK) {
            BlockHitResult b = (BlockHitResult) bloco;
            return new Mira(b.getBlockPos(), b.getDirection(), null, null);
        }
        return null;
    }

    /**
     * Mira do "Pingar a mim mesmo": igual a mirar num jogador, a marca segue o proprio personagem.
     * O alvo leva o uuid real, entao quem usa apelido fica ligado a conta, como quando e marcado.
     */
    static Mira miraPropria(Minecraft mc) {
        return mc.player == null ? null : new Mira(mc.player.blockPosition(), Direction.UP, mc.player.getUUID(), "você mesmo");
    }

    /** Atalho de um ping personalizado: vazio abre a configuracao dele, senao pinga. */
    static void pingarSlot(Minecraft mc, int slot, Mira mira) {
        if (Perfil.SLOTS[slot].vazio()) mc.setScreen(new TelaSlot(slot, null));
        else {
            mc.setScreen(null);
            pingar(mc, slot, mira);
        }
    }

    /** Ping personalizado (1..9) cujo atalho e a tecla/botao dado, ou -1. */
    static int slotDaTecla(int key, int scan) {
        for (int i = 1; i <= Perfil.PINGS; i++) if (!teclasSlot[i].isUnbound() && teclasSlot[i].matches(key, scan)) return i;
        return -1;
    }

    static int slotDoMouse(int botao) {
        for (int i = 1; i <= Perfil.PINGS; i++) if (!teclasSlot[i].isUnbound() && teclasSlot[i].matchesMouse(botao)) return i;
        return -1;
    }

    /** Nome curto do atalho do ping {@code slot}, ou null sem atalho. */
    static String nomeAtalho(int slot) {
        if (slot < 1 || slot > Perfil.PINGS || teclasSlot[slot].isUnbound()) return null;
        // botoes do mouse viram "M4", "M5"... para caber na tecla desenhada na roda
        InputConstants.Key k = Plataforma.tecla(teclasSlot[slot]);
        if (k.getType() == InputConstants.Type.MOUSE) return "M" + (k.getValue() + 1);
        return teclasSlot[slot].getTranslatedKeyMessage().getString();
    }

    /** Faz o ping {@code slot} (0 = padrao, 1..9 = personalizados da roda). */
    static void pingar(Minecraft mc, int slot, Mira mira) {
        if (mc.player == null || mc.level == null) return;
        if (Rede.calado()) {
            avisoCalado(true);
            return;
        }
        if (mira == null) {
            mc.player.displayClientMessage(Component.literal("Nada na mira (alcance de " + (int) ALCANCE + " blocos)").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        long agora = System.currentTimeMillis();
        if (LIMITE.cedo(agora)) return;
        long falta = LIMITE.falta(agora);
        if (falta > 0) {
            avisoLimite(falta);
            return;
        }
        LIMITE.usar(agora);
        Perfil.Slot sl = Perfil.SLOTS[slot];
        String dim = mc.level.dimension().location().toString();
        // a propria marca aparece como os outros a veem: apelido no lugar do nick, mesma cor
        String nome = Perfil.apelido != null ? Perfil.apelido : mc.getUser().getName();
        Marcas.adicionar(Perfil.idPublico(mc.getUser().getProfileId(), Perfil.apelido), nome, dim, mira.pos(),
                Perfil.cor, sl.img, sl.texto, mira.face(), mira.alvo(), sl.duracao);
        if (!Rede.mudo) som(mc, Perfil.idPublico(mc.getUser().getProfileId(), Perfil.apelido));
        Cegos.pingou(dim, mira.pos(), sl.duracao);
        if (!Rede.enviar(dim, mira.pos(), slot, mira.face(), mira.alvo())) {
            Cegos.definir(Cegos.perto()); // ninguem ve
            mc.player.displayClientMessage(Component.literal("Ping só para você: sem conexão com o servidor de ping")
                    .withStyle(ChatFormatting.RED), true);
        } else if (mira.nomeAlvo() != null) {
            mc.player.displayClientMessage(Component.literal("Marcou " + mira.nomeAlvo()).withStyle(ChatFormatting.GRAY), true);
        }
    }

    private static void avisoLimite(long falta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.displayClientMessage(Component.literal("Você está usando muitos pings, espere "
                + Limite.segundos(falta) + " segundos").withStyle(ChatFormatting.RED), true);
    }

    /** O Worker recusou o ultimo ping (por exemplo, o jogo reabriu no meio da janela): ninguem o viu. */
    static void limiteDoWorker(long falta) {
        Minecraft mc = Minecraft.getInstance();
        LIMITE.desfazer();
        Marcas.tirar(Perfil.idPublico(mc.getUser().getProfileId(), Perfil.apelido));
        Cegos.limpar();
        avisoLimite(falta);
    }

    /** Marca vinda de outro jogador (thread do jogo). */
    static void recebido(UUID de, String quem, String dim, BlockPos pos, Integer cor, String img,
                         String texto, Direction face, UUID alvo, int segundos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Marcas.tirar(de); // o ping anterior dele sai mesmo se este nao aparecer aqui (longe, outra dimensao)
        if (Perfil.tudoMudo() || Perfil.mudo(quem)) return;
        if (!dim.equals(mc.level.dimension().location().toString())) return;
        double d = Math.sqrt(mc.player.distanceToSqr(pos.getCenter()));
        if (d > ALCANCE) return; // longe demais: so ve quem esta a ate 200 blocos
        Marcas.adicionar(de, quem, dim, pos, cor, img, texto, face, alvo, segundos);
        if (!Rede.mudo) som(mc, de);
        int dist = (int) Math.round(d);
        String marcou = "";
        if (alvo != null) {
            // de vem como id anonimo quando quem pingou usa apelido
            if (alvo.equals(de) || Perfil.idPublico(alvo, "").equals(de)) marcou = " a si mesmo";
            else if (alvo.equals(mc.player.getUUID())) marcou = " você";
            else for (Player p : mc.level.players()) if (p.getUUID().equals(alvo)) marcou = " " + p.getName().getString();
        }
        mc.player.displayClientMessage(Component.literal(quem + (marcou.isEmpty() ? " pingou" : " marcou" + marcou)
                + (texto != null ? " (" + texto + ")" : "") + " a " + dist + " m")
                .withColor(cor != null ? cor : Marcas.cor(de)), true);
    }

    /** Aviso de que o mestre pausou (ou liberou) os pings deste jogador. */
    static void avisoCalado(boolean calado) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.displayClientMessage(calado
                ? Component.literal("O mestre pausou os pings agora (momento de RP)").withStyle(ChatFormatting.GOLD)
                : Component.literal("Pings liberados de novo").withStyle(ChatFormatting.GREEN), true);
    }

    /** Uma linha das listas de jogadores: quem tem o mod e esta conectado, ou alguem salvo que saiu. */
    record Pessoa(String nome, PlayerSkin skin, boolean online) {
        String chave() {
            return nome.toLowerCase();
        }
    }

    /** Ultima grafia vista de cada nick (as listas salvas guardam em minusculas). */
    private static final Map<String, String> GRAFIA = new HashMap<>();

    /**
     * Jogadores com o mod ping conectados agora na mesma sala (sem voce), mais os {@code salvos}
     * que nao estao, em cinza, para continuarem marcados quando voltarem. Online primeiro, por nome.
     * Com -Dpingmidgard.debugnomes=a,b inclui nomes de teste como online.
     */
    static List<Pessoa> pessoas(Collection<String> salvos) {
        Minecraft mc = Minecraft.getInstance();
        Map<String, Pessoa> m = new LinkedHashMap<>();
        for (Rede.Membro r : Rede.membros) {
            PlayerInfo info = null;
            if (mc.getConnection() != null) info = mc.getConnection().getPlayerInfo(r.conta() != null ? r.conta() : r.nome());
            PlayerSkin skin = info != null ? info.getSkin() : DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(r.id().getBytes(StandardCharsets.UTF_8)));
            m.putIfAbsent(r.nome().toLowerCase(), new Pessoa(r.nome(), skin, true));
        }
        String extra = System.getProperty("pingmidgard.debugnomes");
        if (extra != null) {
            for (String n : extra.split(",")) {
                String t = n.trim();
                if (!t.isEmpty()) m.putIfAbsent(t.toLowerCase(), new Pessoa(t, DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(t.getBytes(StandardCharsets.UTF_8))), true));
            }
        }
        m.values().forEach(p -> GRAFIA.put(p.chave(), p.nome()));
        for (String s : salvos) {
            String k = s.toLowerCase();
            if (m.containsKey(k)) continue;
            String n = GRAFIA.getOrDefault(k, s);
            m.put(k, new Pessoa(n, DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(k.getBytes(StandardCharsets.UTF_8))), false));
        }
        List<Pessoa> l = new ArrayList<>(m.values());
        l.sort(Comparator.comparing((Pessoa p) -> !p.online()).thenComparing(Pessoa::chave));
        return l;
    }

    /** So para testes: -Dpingmidgard.debug=x,y,z[,face][,dano] repete uma marca ali. */
    private static final String DEBUG = System.getProperty("pingmidgard.debug");
    private static long ultimaDebug;

    private static final String DEBUG_IMG = System.getProperty("pingmidgard.debugimg");
    private static boolean debugImgFeito, debugTelaFeita;
    private static long debugInicio;

    private static void depurar(Minecraft mc) {
        if (debugInicio == 0) debugInicio = System.currentTimeMillis();
        if (DEBUG_IMG != null && !debugImgFeito) {
            debugImgFeito = true;
            new Thread(() -> {
                try {
                    byte[] png = Perfil.comprimir(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(DEBUG_IMG)), Boolean.getBoolean("pingmidgard.debugfundo")).png();
                    String h = Perfil.enviar(png);
                    Imagens.guardar(h, png);
                    LOG.info("[ping] debugimg {} bytes -> {}", png.length, h);
                    mc.execute(() -> {
                        Perfil.SLOTS[1].img = h;
                        Perfil.SLOTS[1].texto = "Perigo";
                        Perfil.confirmar();
                    });
                } catch (Exception e) {
                    LOG.warn("[ping] debugimg falhou", e);
                }
            }).start();
        }
        String tela = System.getProperty("pingmidgard.debugtela");
        if (tela != null && !debugTelaFeita && System.currentTimeMillis() - debugInicio > 12_000) {
            debugTelaFeita = true;
            switch (tela) {
                case "roda" -> mc.setScreen(new TelaRoda(mira(mc)));
                case "slot" -> mc.setScreen(new TelaSlot(1, null));
                case "silencio" -> mc.setScreen(new TelaSilencio(null));
                case "perfil" -> mc.setScreen(new TelaPerfil(null));
                default -> mc.setScreen(new TelaConfig(null));
            }
        }
        String[] p = DEBUG.split(",");
        if (p.length < 3) return;
        long agora = System.currentTimeMillis();
        Direction face = Direction.UP;
        boolean dano = false;
        for (int i = 3; i < p.length; i++) {
            Direction f = Direction.byName(p[i].trim());
            if (f != null) face = f;
            if (p[i].trim().equals("dano")) dano = true;
        }
        if (agora - ultimaDebug > Perfil.SLOTS[1].duracao * 1000L + 300) {
            ultimaDebug = agora;
            BlockPos eu = mc.player.blockPosition(); // "~n" = relativo ao jogador
            BlockPos pos = new BlockPos(coord(p[0], eu.getX()), coord(p[1], eu.getY()), coord(p[2], eu.getZ()));
            Marcas.adicionar(UUID.fromString("00000000-0000-4000-8000-000000000001"), "Teste",
                    mc.level.dimension().location().toString(), pos, Perfil.cor, Perfil.SLOTS[1].img, Perfil.SLOTS[1].texto, face, null, Perfil.SLOTS[1].duracao);
        }
        if (dano) {
            mc.player.hurtDuration = 10;
            mc.player.hurtTime = 8;
        }
    }

    private static int coord(String v, int base) {
        v = v.trim();
        return v.startsWith("~") ? base + (v.length() > 1 ? Integer.parseInt(v.substring(1)) : 0) : Integer.parseInt(v);
    }

    private static final net.minecraft.resources.ResourceLocation SOM =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("pingmidgard", "ping");
    private static final java.util.Random SORTE = new java.util.Random();

    /**
     * Som do ping de {@code de}. Cada jogador tem um tom proprio (de -5 a +5 semitons, tirado do
     * uuid) e cada ping varia mais um pouco, para pings de pessoas diferentes nao soarem iguais.
     * O volume e o do proprio ouvinte (Perfil.volume): ninguem muda como os outros escutam.
     */
    static void som(Minecraft mc, UUID de) {
        if (Perfil.volume <= 0) return;
        int h = de != null ? de.hashCode() * 0x9E3779B9 : SORTE.nextInt() << 8;
        float semitons = Math.floorMod(h >>> 8, 11) - 5 + (SORTE.nextFloat() - 0.5f) * 0.8f;
        float tom = (float) Math.pow(2, semitons / 12.0);
        mc.getSoundManager().play(new SimpleSoundInstance(SOM, SoundSource.MASTER, Perfil.volume / 100f, tom,
                net.minecraft.util.RandomSource.create(), false, 0, net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE,
                0, 0, 0, true));
    }
}
