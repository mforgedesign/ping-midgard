package pingmidgard;

import java.util.HashMap;
import java.util.Map;

/**
 * Removedor de fundo leve: acha a cor que domina a borda da imagem e "pinta de transparente" a
 * partir da borda tudo o que é parecido com ela (flood fill), sem entrar no desenho. Feito para
 * fundos lisos (branco, cor sólida, JPG com ruído); não mexe em buracos fechados por dentro do desenho.
 * Pixels em ARGB não pré-multiplicado.
 */
final class Fundo {
    /** Distância de cor (RGB, euclidiana) até onde ainda conta como fundo. */
    private static final int TOL = 44;
    /** Passo entre vizinhos que ainda segue um degradê suave do fundo. */
    private static final int PASSO = 10;

    private Fundo() { }

    /**
     * Tira o fundo de {@code px} no lugar. Devolve quantos pixels viraram transparentes, ou 0 se a
     * imagem já tem transparência na borda ou não tem um fundo liso reconhecível (nada é alterado).
     */
    static int remover(int[] px, int w, int h) {
        if (w < 3 || h < 3) return 0;
        int[] borda = borda(w, h);
        // cor dominante da borda, em baldes de 16 tons por canal
        Map<Integer, long[]> baldes = new HashMap<>();
        int transp = 0;
        for (int i : borda) {
            int p = px[i];
            if ((p >>> 24) < 128) { transp++; continue; }
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            long[] s = baldes.computeIfAbsent((r >> 4) << 8 | (g >> 4) << 4 | b >> 4, k -> new long[4]);
            s[0]++; s[1] += r; s[2] += g; s[3] += b;
        }
        if (transp * 4 > borda.length) return 0; // já vem com fundo transparente
        long[] top = null;
        for (long[] s : baldes.values()) if (top == null || s[0] > top[0]) top = s;
        if (top == null || top[0] * 10 < borda.length * 3L) return 0; // borda colorida demais: sem fundo liso
        int fr = (int) (top[1] / top[0]), fg = (int) (top[2] / top[0]), fb = (int) (top[3] / top[0]);

        // flood fill a partir da borda
        byte[] fundo = new byte[w * h];
        int[] fila = new int[w * h];
        int ini = 0, fim = 0;
        for (int i : borda) {
            if (fundo[i] == 0 && opaco(px[i]) && dist(px[i], fr, fg, fb) < TOL) { fundo[i] = 1; fila[fim++] = i; }
        }
        while (ini < fim) {
            int i = fila[ini++], x = i % w, y = i / w;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                int j = ny * w + nx;
                if (fundo[j] != 0) continue;
                int q = px[j];
                if (!opaco(q)) continue;
                double d = dist(q, fr, fg, fb);
                if (d < TOL || d < TOL * 1.6 && dist(q, px[i] >> 16 & 255, px[i] >> 8 & 255, px[i] & 255) < PASSO) {
                    fundo[j] = 1;
                    fila[fim++] = j;
                }
            }
        }
        if (fim == 0 || fim > (long) w * h * 97 / 100) return 0; // nada achado, ou "tudo é fundo"

        // borda suave: pixels do desenho encostados no fundo ficam meio transparentes conforme a
        // semelhança com a cor do fundo, e perdem a "mistura" com ela (sem auréola branca)
        for (int i = 0; i < px.length; i++) {
            if (fundo[i] != 0) continue;
            int x = i % w, y = i / w;
            boolean encosta = x > 0 && fundo[i - 1] != 0 || x < w - 1 && fundo[i + 1] != 0
                    || y > 0 && fundo[i - w] != 0 || y < h - 1 && fundo[i + w] != 0;
            if (!encosta) continue;
            int p = px[i];
            double d = dist(p, fr, fg, fb);
            if (d >= TOL * 2) continue;
            double f = Math.max(0.2, (d - TOL) / TOL);
            int a = (int) Math.round((p >>> 24) * f);
            int r = solta(p >> 16 & 255, fr, f), g = solta(p >> 8 & 255, fg, f), b = solta(p & 255, fb, f);
            px[i] = a << 24 | r << 16 | g << 8 | b;
        }
        for (int i = 0; i < px.length; i++) if (fundo[i] != 0) px[i] = 0;
        return fim;
    }

    private static boolean opaco(int p) {
        return (p >>> 24) >= 128;
    }

    private static double dist(int p, int r, int g, int b) {
        int dr = (p >> 16 & 255) - r, dg = (p >> 8 & 255) - g, db = (p & 255) - b;
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }

    /** Desfaz a mistura c = f*desenho + (1-f)*fundo. */
    private static int solta(int c, int fundo, double f) {
        return Math.max(0, Math.min(255, (int) Math.round((c - (1 - f) * fundo) / f)));
    }

    private static int[] borda(int w, int h) {
        int[] b = new int[2 * w + 2 * (h - 2)];
        int n = 0;
        for (int x = 0; x < w; x++) { b[n++] = x; b[n++] = (h - 1) * w + x; }
        for (int y = 1; y < h - 1; y++) { b[n++] = y * w; b[n++] = y * w + w - 1; }
        return b;
    }
}
