package pingmidgard;

import java.util.ArrayDeque;

/**
 * Ritmo dos pings do proprio jogador: intervalo minimo entre dois pings e no maximo {@link #MAX}
 * dentro de uma janela movel. So conta ping que saiu de verdade. O Worker confere o mesmo limite,
 * com uma folga pequena para a latencia nao recusar quem esta dentro da regra.
 */
final class Limite {
    static final long INTERVALO_MS = 300, JANELA_MS = 30_000;
    static final int MAX = 3;

    private final ArrayDeque<Long> usos = new ArrayDeque<>();

    /** Ainda dentro do intervalo minimo desde o ultimo ping. */
    boolean cedo(long agora) {
        return !usos.isEmpty() && agora - usos.peekLast() < INTERVALO_MS;
    }

    /** Milissegundos ate liberar outro ping na janela; 0 se ja pode. */
    long falta(long agora) {
        while (!usos.isEmpty() && agora - usos.peekFirst() >= JANELA_MS) usos.pollFirst();
        return usos.size() < MAX ? 0 : usos.peekFirst() + JANELA_MS - agora;
    }

    void usar(long agora) {
        usos.addLast(agora);
    }

    /** O Worker recusou o ultimo ping: ele nao conta. */
    void desfazer() {
        usos.pollLast();
    }

    /** Segundos para mostrar ao jogador, arredondados para cima. */
    static long segundos(long ms) {
        return Math.max(1, (ms + 999) / 1000);
    }
}
