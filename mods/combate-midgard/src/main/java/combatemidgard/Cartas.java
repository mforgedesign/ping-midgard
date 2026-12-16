package combatemidgard;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cpmhotkeys.autoridade.Identidade;
import cpmhotkeys.autoridade.Mestre;
import cpmhotkeys.autoridade.Rede;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Cards (DESENHO, "Carta"): who may fight with the Combate and who may teach. The Worker keeps the newest card per
 * uuid and checks each one; this client checks them again as they arrive and keeps only those that add up. The
 * mestre has no card: he always may.
 */
public final class Cartas {
    public enum Papel {
        ALUNO("aluno"), PROFESSOR("professor"), NENHUM("nenhum");

        final String chave;

        Papel(String chave) {
            this.chave = chave;
        }

        static Papel de(String s) {
            for (Papel p : values()) {
                if (p.chave.equals(s)) {
                    return p;
                }
            }
            return null;
        }
    }

    /** An accepted card: the signed text, its signature, and the fields read from the text. */
    public record Carta(String c, String sig, JsonObject campos) {
        public UUID uuid() {
            return UUID.fromString(texto(campos, "uuid"));
        }

        public String pub() {
            return texto(campos, "pub");
        }

        public Papel papel() {
            return Papel.de(texto(campos, "papel"));
        }

        public String emissor() {
            return texto(campos, "emissor");
        }

        public long ts() {
            return campos.get("ts").getAsLong();
        }

        public List<String> condicoes() {
            return lista(campos, "condicoes");
        }

        public List<String> armas() {
            return lista(campos, "armas");
        }
    }

    /** A player the Worker reports in the room; pub is null for a mod that predates the key. */
    public record Pessoa(UUID uuid, String nome, String pub) {}

    private static final Map<UUID, Carta> CARTAS = new HashMap<>();
    private static final List<Consumer<List<Pessoa>>> ESPERANDO_QUEM = new ArrayList<>();
    /** When this client last sent a card: a refusal soon after is about it. */
    private static long ultimoEnvio;

    private Cartas() {}

    /** Called once by Combate: the Worker's messages about cards, the room, and refusals. */
    public static void iniciar() {
        Rede.aoReceber("cartas", m -> {
            CARTAS.clear(); // the list holds every card that counts now: one that is not in it no longer does
            for (JsonElement e : arranjo(m, "lista")) {
                if (e.isJsonObject()) {
                    aceitar(e.getAsJsonObject());
                }
            }
        });
        Rede.aoReceber("carta", Cartas::aceitar);
        Rede.aoReceber("quem", Cartas::receberQuem);
        Rede.aoReceber("error", Cartas::recusado);
    }

    /**
     * This player's own card when it lets him fight (aluno or professor); null otherwise. The card is matched by uuid
     * only: a reinstalled mod has a new key, and the student keeps his permission.
     */
    public static Carta minha() {
        Carta c = CARTAS.get(meuUuid());
        return c != null && (c.papel() == Papel.ALUNO || c.papel() == Papel.PROFESSOR) ? c : null;
    }

    /** The mestre, or a student or professor with his own card: the Combate key and the screen's switches work. */
    public static boolean podeLutar() {
        return Rede.MESTRE || minha() != null;
    }

    /** The mestre, or a professor whose card is for this key: the Ensinar screen works. */
    public static boolean podeEnsinar() {
        if (Rede.MESTRE) {
            return true;
        }
        Carta c = minha();
        return c != null && c.papel() == Papel.PROFESSOR && Objects.equals(c.pub(), Identidade.pub());
    }

    /**
     * A professor whose card is for another key (the mod was reinstalled): he may still fight, but cannot teach until
     * the mestre makes him professor again.
     */
    public static boolean chaveMudou() {
        Carta c = Rede.MESTRE ? null : minha();
        return c != null && c.papel() == Papel.PROFESSOR && !Objects.equals(c.pub(), Identidade.pub());
    }

    /** The newest accepted card of a player, or null. */
    public static Carta de(UUID u) {
        return CARTAS.get(u);
    }

    /**
     * Checks a card and keeps it when it is the newest for its uuid. Refused cards are kept out: a card that breaks a
     * rule, is older than the one kept, or is not signed by the one who says so.
     */
    public static boolean aceitar(JsonObject o) {
        String c = texto(o, "c"), sig = texto(o, "sig");
        if (c == null || sig == null) {
            return false;
        }
        Carta nova;
        try {
            nova = validar(c, sig);
        } catch (RuntimeException e) {
            return false;
        }
        if (nova == null) {
            return false;
        }
        Carta atual = CARTAS.get(nova.uuid());
        if (atual != null && nova.ts() <= atual.ts()) {
            return false;
        }
        CARTAS.put(nova.uuid(), nova);
        return true;
    }

    /** The card's own rules (the mestre's signature; or the professor's card with his signature). Null when broken. */
    private static Carta validar(String c, String sig) {
        JsonObject x = ler(c);
        if (x == null || !x.has("v") || x.get("v").getAsInt() != 1 || !x.has("ts")) {
            return null;
        }
        String uuid = texto(x, "uuid"), emissor = texto(x, "emissor");
        Papel papel = Papel.de(texto(x, "papel"));
        // pub is the professor's key: required for a professor, ignored on a student or nenhum card
        if (uuid == null || emissor == null || papel == null || papel == Papel.PROFESSOR && texto(x, "pub") == null) {
            return null;
        }
        if (emissor.equals("mestre")) {
            if (x.has("prof") || !Identidade.verificar(Identidade.MESTRE_PUB, "carta\n" + c, sig)) {
                return null;
            }
        } else {
            JsonObject prof = x.has("prof") && x.get("prof").isJsonObject() ? x.getAsJsonObject("prof") : null;
            String pc = texto(prof, "c"), ps = texto(prof, "sig");
            JsonObject p = pc == null ? null : ler(pc);
            if (uuid.equals(emissor) || papel == Papel.PROFESSOR || p == null
                    || !Identidade.verificar(Identidade.MESTRE_PUB, "carta\n" + pc, ps)
                    || Papel.de(texto(p, "papel")) != Papel.PROFESSOR || !emissor.equals(texto(p, "uuid"))
                    || !"mestre".equals(texto(p, "emissor"))
                    || texto(p, "pub") == null || !Identidade.verificar(texto(p, "pub"), "carta\n" + c, sig)
                    || !armasCabem(lista(x, "armas"), lista(p, "armas"))) {
                return null;
            }
            // a professor only takes back a student he taught himself
            Carta atual = CARTAS.get(UUID.fromString(uuid));
            if (papel == Papel.NENHUM && (atual == null || !emissor.equals(atual.emissor()))) {
                return null;
            }
        }
        return new Carta(c, sig, x);
    }

    /** Gives, or takes back, a card. The mestre signs with his key; a professor with his own, carrying his card along. */
    public static boolean emitir(Pessoa alvo, Papel papel, List<String> condicoes) {
        boolean mestre = Rede.MESTRE;
        if (!mestre && (!podeEnsinar() || papel == Papel.PROFESSOR)) {
            return false; // a professor, with his key, gives students and takes them back: never a professor
        }
        if (papel == Papel.PROFESSOR && alvo.pub() == null) {
            return false; // a professor card carries his key
        }
        Carta meu = mestre ? null : minha();
        JsonObject c = new JsonObject();
        c.addProperty("v", 1);
        c.addProperty("uuid", alvo.uuid().toString());
        c.addProperty("nome", alvo.nome());
        if (papel == Papel.PROFESSOR) {
            c.addProperty("pub", alvo.pub());
        }
        c.addProperty("papel", papel.chave);
        JsonArray armas = new JsonArray();
        for (String a : mestre ? List.of("*") : meu.armas()) {
            armas.add(a);
        }
        c.add("armas", armas);
        JsonArray cs = new JsonArray();
        for (String id : condicoes) {
            cs.add(id);
        }
        c.add("condicoes", cs);
        c.addProperty("emissor", mestre ? "mestre" : meuUuid().toString());
        c.addProperty("ts", Rede.agora());
        if (!mestre) {
            JsonObject prof = new JsonObject();
            prof.addProperty("c", meu.c());
            prof.addProperty("sig", meu.sig());
            c.add("prof", prof);
        }
        String texto = c.toString();
        String sig = mestre ? Identidade.mestreAssinar("carta\n" + texto) : Identidade.assinar("carta\n" + texto);
        if (sig == null) {
            return false;
        }
        JsonObject m = new JsonObject();
        m.addProperty("t", "carta");
        m.addProperty("c", texto);
        m.addProperty("sig", sig);
        ultimoEnvio = System.currentTimeMillis();
        Rede.enviar(m);
        return true;
    }

    /** Asks the Worker who is in the room; {@code quando} gets the list once it arrives. */
    public static void pedirQuem(Consumer<List<Pessoa>> quando) {
        ESPERANDO_QUEM.add(quando);
        JsonObject m = new JsonObject();
        m.addProperty("t", "quem");
        Rede.enviar(m);
    }

    private static void receberQuem(JsonObject m) {
        List<Pessoa> lista = new ArrayList<>();
        for (JsonElement e : arranjo(m, "lista")) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject o = e.getAsJsonObject();
            try {
                lista.add(new Pessoa(UUID.fromString(texto(o, "uuid")), texto(o, "name"), texto(o, "pub")));
            } catch (RuntimeException ignorado) {
                // a line that is not a player is left out
            }
        }
        List<Consumer<List<Pessoa>>> quandos = new ArrayList<>(ESPERANDO_QUEM);
        ESPERANDO_QUEM.clear();
        quandos.forEach(q -> q.accept(lista));
    }

    /** The Worker refused something: shown when it answers a card this client just sent. */
    private static void recusado(JsonObject m) {
        if (System.currentTimeMillis() - ultimoEnvio > 5000) {
            return;
        }
        Mestre.mensagem(Component.translatable("message.combatemidgard.recusado", texto(m, "error")));
    }

    private static UUID meuUuid() {
        return Minecraft.getInstance().getUser().getProfileId();
    }

    /** Armas of a new card must be among the teacher's; "*" covers all. */
    private static boolean armasCabem(List<String> novas, List<String> do_professor) {
        if (do_professor.contains("*")) {
            return true;
        }
        for (String a : novas) {
            if (!do_professor.contains(a)) {
                return false;
            }
        }
        return true;
    }

    private static String texto(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static JsonArray arranjo(JsonObject o, String k) {
        return o != null && o.has(k) && o.get(k).isJsonArray() ? o.getAsJsonArray(k) : new JsonArray();
    }

    private static List<String> lista(JsonObject o, String k) {
        List<String> l = new ArrayList<>();
        for (JsonElement e : arranjo(o, k)) {
            if (e.isJsonPrimitive()) {
                l.add(e.getAsString());
            }
        }
        return l;
    }

    private static JsonObject ler(String texto) {
        try {
            JsonElement e = JsonParser.parseString(texto);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
