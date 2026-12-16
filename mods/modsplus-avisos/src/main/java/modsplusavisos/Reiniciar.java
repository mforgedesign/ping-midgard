package modsplusavisos;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Reinicia o Minecraft com a mesma linha de comando que o launcher usou.
 * Um script do PowerShell lê a linha de comando deste processo, espera o jogo fechar (e os
 * atualizadores terminarem de trocar os jars) e abre o jogo de novo. O script é criado pelo WMI
 * para não morrer junto com o jogo se o launcher prender os processos filhos.
 */
final class Reiniciar {
    private Reiniciar() { }

    /** Prepara o reinício. Devolve true quando o script já guardou a linha de comando e o jogo pode fechar. */
    static boolean preparar(Path pastaMods) throws Exception {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return false;
        long pid = ProcessHandle.current().pid();
        Path dir = Files.createTempDirectory("modsplus-reiniciar-");
        Path flag = dir.resolve("pronto.txt");
        Path script = dir.resolve("reiniciar.ps1");
        String cwd = System.getProperty("user.dir");
        String ps = String.join("\n",
                "$ErrorActionPreference='Stop'",
                "$jogo=" + pid,
                "$p=Get-CimInstance Win32_Process -Filter \"ProcessId=$jogo\"",
                "if(-not $p){exit 1}",
                "$cl=$p.CommandLine; $exe=$p.ExecutablePath",
                "if(-not $cl -or -not $exe){exit 1}",
                // Só um script reinicia: o segundo a criar o arquivo desiste.
                "try{[IO.File]::Open('" + q(flag) + "','CreateNew').Close()}catch{exit 0}",
                "while(Get-Process -Id $jogo -ErrorAction SilentlyContinue){Start-Sleep -Milliseconds 500}",
                "for($i=0;$i -lt 60;$i++){if(-not (Get-ChildItem -LiteralPath '" + q(pastaMods) + "' -Filter '*.baixando' -ErrorAction SilentlyContinue)){break};Start-Sleep 1}",
                "Start-Sleep 1",
                "if($cl.StartsWith('\"')){$r=$cl.Substring($cl.IndexOf('\"',1)+1)}else{$k=$cl.IndexOf(' ');if($k -lt 0){$r=''}else{$r=$cl.Substring($k)}}",
                "$r=$r.Trim()",
                "if($r){Start-Process -FilePath $exe -ArgumentList $r -WorkingDirectory '" + q(Path.of(cwd)) + "'}",
                "else{Start-Process -FilePath $exe -WorkingDirectory '" + q(Path.of(cwd)) + "'}",
                "Remove-Item -LiteralPath '" + q(dir) + "' -Recurse -Force -ErrorAction SilentlyContinue",
                "");
        Files.writeString(script, ps, StandardCharsets.UTF_8);
        // BOM para o PowerShell 5 ler os acentos do caminho certo.
        byte[] corpo = Files.readAllBytes(script);
        byte[] comBom = new byte[corpo.length + 3];
        comBom[0] = (byte) 0xEF; comBom[1] = (byte) 0xBB; comBom[2] = (byte) 0xBF;
        System.arraycopy(corpo, 0, comBom, 3, corpo.length);
        Files.write(script, comBom);

        String cmd = "powershell.exe -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File \"" + script.toAbsolutePath() + "\"";
        // 1ª tentativa: pelo WMI (processo independente do jogo).
        String criar = "$r=Invoke-CimMethod -ClassName Win32_Process -MethodName Create -Arguments @{CommandLine='"
                + cmd.replace("'", "''") + "'}; exit $r.ReturnValue";
        Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-WindowStyle", "Hidden", "-Command", criar)
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        p.waitFor(20, TimeUnit.SECONDS);
        if (esperar(flag, 15)) return true;
        // 2ª tentativa: filho direto.
        new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden",
                "-File", script.toAbsolutePath().toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        return esperar(flag, 15);
    }

    private static boolean esperar(Path flag, int segundos) throws InterruptedException {
        for (int i = 0; i < segundos * 4; i++) {
            if (Files.exists(flag)) return true;
            Thread.sleep(250);
        }
        return false;
    }

    private static String q(Path p) { return p.toAbsolutePath().toString().replace("'", "''"); }
}
