package com.pulsosensi.app.data.shizuku;

import android.content.Context;
import android.os.Process;
import android.util.Log;

import androidx.annotation.Keep;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Servicio de usuario (UserService) ejecutado por Shizuku/Sui en un proceso
 * separado con identidad Shell (UID 2000) o Root (UID 0).
 *
 * Sirve exclusivamente para:
 * 1. Ejecutar el contenido de los scripts `.sh` leídos desde `assets/booster/`
 *    enviándolos por stdin a `/system/bin/sh -s -- <pkg> <extra>` (sin escribir
 *    archivos ejecutables en almacenamiento público).
 * 2. Consultar qué paquete está en primer plano para detectar cuándo el usuario
 *    salió de Free Fire y restaurar Android automáticamente.
 */
@Keep
public class BoosterUserService extends IBoosterUserService.Stub {

    private static final String TAG = "BoosterUserService";
    private static final int MAX_OUTPUT_CHARS = 12_000;
    private static final long SCRIPT_TIMEOUT_SECONDS = 120L;
    private static final long RESTORE_SCRIPT_TIMEOUT_SECONDS = 240L;
    private static final Pattern RESUMED_PKG_PATTERN = Pattern.compile(
        "(?:topResumedActivity|mResumedActivity|ResumedActivity)[^\\n]*?([a-zA-Z0-9._]+)/"
    );

    public BoosterUserService() {
    }

    @Keep
    public BoosterUserService(Context context) {
        // Constructor soportado por Shizuku v13+.
        Log.i(TAG, "BoosterUserService iniciado con Context");
    }

    @Override
    public void destroy() {
        Log.i(TAG, "Destruyendo BoosterUserService");
        System.exit(0);
    }

    @Override
    public int getUid() {
        return Process.myUid();
    }

    @Override
    public String executeScript(String scriptContent, String targetPackage, String extraArg) {
        int uid = Process.myUid();
        if (uid != 0 && uid != 2000) {
            return "126|Bloqueado: solo se permite ejecutar scripts mediante Shizuku (UID 2000 o 0).";
        }
        if (scriptContent == null || scriptContent.trim().isEmpty()) {
            return "1|Contenido de script vacío.";
        }
        if (!isAllowedPackage(targetPackage)) {
            return "2|Paquete no autorizado: " + targetPackage;
        }

        String safeExtra = isAllowedExtra(extraArg) ? extraArg : "0.85";
        java.lang.Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/sh", "-s", "--", targetPackage, safeExtra)
                .redirectErrorStream(true)
                .start();

            try (OutputStream stdin = process.getOutputStream()) {
                stdin.write(scriptContent.getBytes(StandardCharsets.UTF_8));
                stdin.write('\n');
                stdin.flush();
            }

            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (output.length() < MAX_OUTPUT_CHARS) {
                        output.append(line).append('\n');
                    }
                }
            }

            long timeoutSeconds = isRestoreScript(scriptContent)
                ? RESTORE_SCRIPT_TIMEOUT_SECONDS
                : SCRIPT_TIMEOUT_SECONDS;
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return "124|Tiempo de espera agotado (" + timeoutSeconds + "s) al ejecutar el script.\n" + output;
            }

            int exitCode = process.exitValue();
            return exitCode + "|" + output.toString().trim();
        } catch (Throwable error) {
            if (process != null) {
                process.destroyForcibly();
            }
            return "1|Error ejecutando script en UserService: " + error.getMessage();
        }
    }

    @Override
    public String getForegroundPackage() {
        int uid = Process.myUid();
        if (uid != 0 && uid != 2000) {
            return "";
        }
        java.lang.Process process = null;
        try {
            process = new ProcessBuilder("dumpsys", "activity", "activities")
                .redirectErrorStream(true)
                .start();

            String matched = "";
            try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8)
            )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.contains("topResumedActivity") ||
                        line.contains("mResumedActivity") ||
                        line.contains("ResumedActivity")) {
                        Matcher matcher = RESUMED_PKG_PATTERN.matcher(line);
                        if (matcher.find()) {
                            matched = matcher.group(1);
                            if (line.contains("topResumedActivity")) {
                                break;
                            }
                        }
                    }
                }
            }
            process.waitFor(5L, TimeUnit.SECONDS);
            return matched != null ? matched : "";
        } catch (Throwable ignored) {
            if (process != null) {
                process.destroyForcibly();
            }
            return "";
        }
    }

    private static boolean isAllowedPackage(String pkg) {
        return "com.dts.freefireth".equals(pkg) || "com.dts.freefiremax".equals(pkg);
    }

    private static boolean isRestoreScript(String scriptContent) {
        return scriptContent.contains("# restaurar_modo_juego.sh");
    }

    private static boolean isRestoreScript(String scriptContent) {
        return scriptContent.contains("# restaurar_modo_juego.sh");
    }

    private static boolean isAllowedExtra(String value) {
        return "0.75".equals(value)
            || "0.80".equals(value)
            || "0.85".equals(value)
            || "0.90".equals(value)
            || "1.0".equals(value);
    }
}
