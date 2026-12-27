package com.pulsosensi.app.data.shizuku;

/**
 * Interfaz AIDL para el UserService oficial de Shizuku.
 * Ejecuta scripts .sh empaquetados en assets/booster/ exclusivamente bajo
 * identidad Shell (UID 2000) o Root (UID 0), sin usar `Shizuku.newProcess`.
 *
 * Nota: en AIDL todos los métodos deben numerarse explícitamente si se asigna
 * el código reservado `16777114` para `destroy()`.
 */
interface IBoosterUserService {
    void destroy() = 16777114;
    String executeScript(String scriptContent, String targetPackage, String extraArg) = 1;
    String getForegroundPackage() = 2;
    int getUid() = 3;
}
