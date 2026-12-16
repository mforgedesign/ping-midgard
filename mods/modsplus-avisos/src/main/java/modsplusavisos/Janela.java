package modsplusavisos;

import net.minecraft.client.Minecraft;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * O jogo abre do jeito que fechou: janela (mesmo tamanho e lugar), maximizado ou tela cheia.
 * Tela cheia o próprio Minecraft já guarda no options.txt; aqui fica o resto.
 */
final class Janela {
    private Janela() { }

    private static Path arquivo() { return Estado.config().resolve("janela.txt"); }

    /** Ao fechar o jogo (chamado pela entrada do loader). */
    static void salvar(Minecraft mc) {
        try {
            long h = mc.getWindow().getWindow();
            String s;
            if (mc.getWindow().isFullscreen()) s = "tela-cheia";
            else if (GLFW.glfwGetWindowAttrib(h, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE) s = "maximizada";
            else {
                int[] x = new int[1], y = new int[1], w = new int[1], a = new int[1];
                GLFW.glfwGetWindowPos(h, x, y);
                GLFW.glfwGetWindowSize(h, w, a);
                s = "janela " + x[0] + " " + y[0] + " " + w[0] + " " + a[0];
            }
            Files.createDirectories(arquivo().getParent());
            Files.writeString(arquivo(), s, StandardCharsets.UTF_8);
        } catch (Throwable e) {
            System.out.println("[Mods Plus Avisos] não guardou a janela: " + e);
        }
    }

    /** Quando o client termina de abrir (chamado pela entrada do loader). */
    static void restaurar(Minecraft mc) {
        try {
            if (!Files.exists(arquivo()) || mc.getWindow().isFullscreen()) return;
            String[] p = Files.readString(arquivo()).trim().split(" ");
            long h = mc.getWindow().getWindow();
            if (p[0].equals("maximizada")) {
                GLFW.glfwMaximizeWindow(h);
            } else if (p[0].equals("janela") && p.length == 5) {
                int x = Integer.parseInt(p[1]), y = Integer.parseInt(p[2]);
                int w = Integer.parseInt(p[3]), a = Integer.parseInt(p[4]);
                if (w < 320 || a < 240) return;
                GLFW.glfwSetWindowSize(h, w, a);
                if (visivel(x, y, w)) GLFW.glfwSetWindowPos(h, x, y);
            }
        } catch (Throwable e) {
            System.out.println("[Mods Plus Avisos] não restaurou a janela: " + e);
        }
    }

    /** A barra de título cai em algum monitor ligado? (Evita abrir fora da tela se tiraram um monitor.) */
    private static boolean visivel(int x, int y, int w) {
        PointerBuffer ms = GLFW.glfwGetMonitors();
        if (ms == null) return false;
        for (int i = 0; i < ms.limit(); i++) {
            long m = ms.get(i);
            GLFWVidMode v = GLFW.glfwGetVideoMode(m);
            if (v == null) continue;
            int[] mx = new int[1], my = new int[1];
            GLFW.glfwGetMonitorPos(m, mx, my);
            int cx = x + Math.min(w / 2, 100);
            if (cx >= mx[0] && cx < mx[0] + v.width() && y + 10 >= my[0] && y + 10 < my[0] + v.height()) return true;
        }
        return false;
    }
}
