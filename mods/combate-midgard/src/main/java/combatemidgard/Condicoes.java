package combatemidgard;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/**
 * Conditions a student's card can require before his blows animate (DESENHO, "condicoes"). The mestre ignores them.
 * Other mods add conditions with {@link #registrar} and set marks with {@link #marcar}. An unknown id is never true.
 */
public final class Condicoes {
    /** What a condition looks at: the local player and what his aim is on (null when nothing). */
    public record Contexto(AbstractClientPlayer jogador, Entity alvo) {
        public ItemStack mao() {
            return jogador.getMainHandItem();
        }
    }

    public record Condicao(String id, Component nome, Predicate<Contexto> regra) {}

    private static final Map<String, Condicao> REGISTRO = new LinkedHashMap<>();
    /** Marks per holder: each stays on until its time (System.currentTimeMillis) passes. */
    private static final Map<UUID, Map<String, Long>> MARCAS = new HashMap<>();

    static {
        registrar("sempre", c -> true);
        registrar("berserk", c -> marcada(eu(), "berserk"));
        registrar("alvo_enfraquecido", c -> c.alvo() != null && marcada(c.alvo().getUUID(), "enfraquecer"));
        registrar("arma_nomeada", c -> !c.mao().isEmpty() && c.mao().has(DataComponents.CUSTOM_NAME));
    }

    private Condicoes() {}

    /** Adds a condition under {@code id}; its name is the lang key condicao.combatemidgard.[id] unless given. */
    public static void registrar(String id, Predicate<Contexto> regra) {
        registrar(id, Component.translatable("condicao.combatemidgard." + id), regra);
    }

    public static void registrar(String id, Component nome, Predicate<Contexto> regra) {
        REGISTRO.put(id, new Condicao(id, nome, regra));
    }

    /** Every registered condition, in the order they were added (for the screen). */
    public static List<Condicao> todas() {
        return List.copyOf(REGISTRO.values());
    }

    /** True when every id in {@code ids} is registered and holds now. An empty list holds. */
    public static boolean valem(List<String> ids, Contexto c) {
        for (String id : ids) {
            Condicao k = REGISTRO.get(id);
            if (k == null || !k.regra().test(c)) {
                return false;
            }
        }
        return true;
    }

    /** Puts a mark on {@code quem} until {@code ateMs} (a System.currentTimeMillis value). */
    public static void marcar(UUID quem, String marca, long ateMs) {
        MARCAS.computeIfAbsent(quem, k -> new HashMap<>()).put(marca, ateMs);
    }

    /** Puts a mark on the local player. */
    public static void marcar(String marca, long ateMs) {
        marcar(eu(), marca, ateMs);
    }

    public static boolean marcada(UUID quem, String marca) {
        Map<String, Long> m = MARCAS.get(quem);
        Long ate = m == null ? null : m.get(marca);
        return ate != null && System.currentTimeMillis() < ate;
    }

    private static UUID eu() {
        return Minecraft.getInstance().getUser().getProfileId();
    }
}
