package pingmidgard;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;
import journeymap.api.v2.client.JourneyMapPlugin;
import journeymap.api.v2.common.waypoint.Waypoint;
import journeymap.api.v2.common.waypoint.WaypointFactory;
import journeymap.api.v2.common.waypoint.WaypointGroup;
import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Marca temporaria no JourneyMap durante o ping. So e carregada se o JourneyMap existir. */
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class JMapa implements IClientPlugin {
    private record Item(Waypoint w, long ate) {}

    private static IClientAPI api;
    private static final Map<UUID, Item> ITENS = new HashMap<>();

    @Override public void initialize(IClientAPI a) {
        api = a;
        PingMod.LOG.info("[ping] JourneyMap conectado");
    }
    @Override public String getModId() { return "pingmidgard"; }

    static void mostrar(UUID de, String nome, String dim, BlockPos pos, int cor, long ms) {
        if (api == null) return;
        try {
            tirar(de);
            Waypoint w = WaypointFactory.createClientWaypoint("pingmidgard", pos, "Ping: " + nome, dim, false);
            w.setColor(cor & 0xFFFFFF);
            w.setEnabled(true);
            w.setPersistent(false);
            WaypointGroup g = grupo();
            if (g != null) g.addWaypoint(w);
            api.addWaypoint("pingmidgard", w);
            ITENS.put(de, new Item(w, System.currentTimeMillis() + ms));
        } catch (Throwable t) {
            // mapa e opcional: nunca derruba o ping, mas fica no log para diagnostico
            if (!avisou) { avisou = true; PingMod.LOG.warn("[ping] JourneyMap recusou o waypoint", t); }
        }
    }

    private static boolean avisou;

    /** Grupo proprio, sempre ligado: se o jogador desligou o grupo antigo no JourneyMap, o ping volta a aparecer. */
    private static WaypointGroup grupo() {
        try {
            WaypointGroup g = api.getWaypointGroupByName("pingmidgard", "Pings");
            if (g == null) {
                g = WaypointFactory.createWaypointGroup("pingmidgard", "Pings");
                g.setPersistent(false);
                api.addWaypointGroup(g);
            }
            if (!g.isEnabled()) g.setEnabled(true);
            return g;
        } catch (Throwable t) {
            return null;
        }
    }

    static void tirar(UUID de) {
        Item i = ITENS.remove(de);
        if (i != null && api != null) try { api.removeWaypoint("pingmidgard", i.w); } catch (Throwable ignored) {}
    }

    static void tick() {
        if (api == null || ITENS.isEmpty()) return;
        long agora = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Item>> it = ITENS.entrySet().iterator(); it.hasNext(); ) {
            Item i = it.next().getValue();
            if (agora > i.ate) {
                try { api.removeWaypoint("pingmidgard", i.w); } catch (Throwable ignored) {}
                it.remove();
            }
        }
    }

    static void limpar() {
        if (api != null) try { api.removeAllWaypoints("pingmidgard"); } catch (Throwable ignored) {}
        ITENS.clear();
    }
}
