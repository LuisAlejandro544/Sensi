/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

/**
 * Vista web mínima ("Hello World") solicitada para que el entorno web
 * compile y sirva correctamente mientras el proyecto móvil nativo real
 * en Kotlin + Jetpack Compose + Gradle vive dentro de /android-app.
 */
export default function App() {
  return (
    <main className="min-h-screen w-full flex items-center justify-center bg-slate-950 text-slate-100">
      <h1 className="text-4xl font-semibold tracking-tight">Hello World</h1>
    </main>
  );
}
