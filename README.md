<p align="center">
  <img src="docs/banner.svg" alt="Clima — Pronóstico claro y consejos de vestimenta con IA" width="100%" />
</p>

<h1 align="center">Clima</h1>

<p align="center">
  <img src="https://img.shields.io/badge/version-1.0-3B6EA5?style=flat-square" alt="Version 1.0" />
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-3DDC84?style=flat-square&amp;logo=android&amp;logoColor=white" alt="Android 7.0+ (API 24+)" />
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?style=flat-square&amp;logo=kotlin&amp;logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203%20Expressive-155FA0?style=flat-square" alt="Jetpack Compose | Material 3 Expressive" />
  <img src="https://img.shields.io/badge/idiomas-es--MX-FFB020?style=flat-square" alt="Idioma es-MX" />
  <img src="https://img.shields.io/badge/license-Apache--2.0-007EC6?style=flat-square" alt="Apache-2.0 License" />
</p>

<p align="center">
  <a href="#español">Español</a> ·
  <a href="#english">English</a> ·
  <a href="#capturas--screenshots">Capturas / Screenshots</a> ·
  <a href="#compilar--build">Compilar / Build</a> ·
  <a href="#licencia--license">Licencia / License</a>
</p>

> **ES:** Aplicación Android de pronóstico del tiempo diseñada con Material You Expressive, modelos geométricos animados, perfil térmico personal y consejos de vestimenta con IA opcional. Privacidad local primero, sin anuncios ni cuentas.
>
> **EN:** Android weather app built with Material You Expressive, animated flat geometric weather models, a personal thermal profile, and optional AI outfit tips. Local-first privacy, zero ads, no accounts.

> **Nota / Note:** Esta documentación presenta la aplicación como su **versión 1.0** (primera versión pública). La versión técnica de compilación del proyecto aún no ha sido ajustada. / *This documentation presents the app as **version 1.0** (initial public release). The project build version has not been changed yet.*

---

## Español

### ¿Qué es Clima?

**Clima** ofrece una lectura clara, rápida y expresiva del estado del tiempo en **español (es-MX)** combinando datos meteorológicos abiertos de **Open-Meteo** con una interfaz inspirada en **Material You / Material 3 Expressive**.

A diferencia de las apps de clima saturadas de anuncios o menús complejos, Clima se centra en responder una pregunta práctica: *¿cómo va a estar el día y qué me conviene ponerme?* Todo tu perfil, historial de confort y configuración se guardan únicamente en tu dispositivo.

### Funciones principales (v1.0)

- **Hero expresivo y dinámico**
  - Forma orgánica que se transforma suavemente (`MaterialShapes` + `Morph`) según la condición meteorológica actual.
  - Modelos geométricos planos animados (8 condiciones base + 4 variantes WMO compuestas) construidos en `Canvas` sin imágenes ráster.
  - Fondo atmosférico por capas con nubes suaves, paralaje al hacer scroll y grano sutil.
  - Cápsula fija opaca superior que comprime la temperatura y el resumen al desplazarte.
- **Pronóstico por horas (24 h) y 10 días**
  - Tiras horizontales con cápsulas interactivas, iconos climáticos animados con reloj compartido y barra visual de rango térmico.
  - **Menú flotante anclado** de altura dinámica que se expande desde la cápsula seleccionada, permite cambiar entre horas o días sin cerrarse y se contrae al tocar fuera, deslizar o volver atrás.
- **8 widgets de detalle en dos niveles**
  - **Lluvia, Viento, Índice UV, Humedad, Presión, Visibilidad, Sensación térmica** y **Amanecer/Atardecer**.
  - En el inicio muestran únicamente datos locales, con animaciones sutiles y entrada sincronizada que se reproduce al hacerse visible (`≥ 40%`).
  - Cada widget abre un **menú flotante anclado** con botón explícito **`↗`** para ampliar a una **vista a pantalla completa interactiva** con gráficas explorables (24 h en Viento, UV, Lluvia y Sensación térmica; escalas actuales honestas en Humedad, Presión y Visibilidad; arco solar interactivo en Amanecer/Atardecer) y gesto *Predictive Back*.
- **Perfil térmico rápido y *Cierre del día***
  - Configuración inicial opcional en 3 pasos (ropa habitual a 15 °C, medio de traslado y horarios).
  - Recordatorio diario configurable para registrar cómo sentiste el clima y afinar tu ajuste térmico personal localmente.
- **Consejos de vestimenta con IA (opcional)**
  - Compatible con tu **propia clave API de Gemini**, configurada y validada desde **Ajustes**.
  - Si no configuras una clave, la app funciona al 100 % sin huecos vacíos ni avisos molestos.
  - Tarjeta superior personalizada y botón bajo demanda **«Preguntar a la IA»** en menús y widgets con caché local versionada (`v2`) vinculada a cada conjunto de datos.
- **Ubicación, unidades y tema**
  - Búsqueda de ciudades con geocodificación de **Open-Meteo** y soporte de GPS (carga **Ciudad de México** por defecto si omites el permiso).
  - Unidades intercambiables (**°C / °F** y **km/h / mph**).
  - Tema adaptable **Sistema / Claro / Oscuro** con soporte de color dinámico (Android 12+).
- **Modo de pruebas oculto**
  - Se activa tocando **7 veces** la fila de versión en Ajustes e incluye una **burbuja flotante arrastrable** para simular condiciones climáticas y hora del día.

### Privacidad y permisos

Clima no requiere cuentas, no contiene anuncios y no integra rastreadores ni analíticas de terceros.

| Permiso | Uso |
| :--- | :--- |
| `INTERNET` | Consultar pronóstico y búsqueda de ciudades en Open-Meteo (y Gemini solo si añades tu clave). |
| `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` | Obtener el clima local automáticamente (opcional; puedes elegir ciudad manualmente). |
| `POST_NOTIFICATIONS` | Enviar el recordatorio diario de *Cierre del día* (solo si lo activas). |

Cuando añades tu propia clave de Gemini, únicamente se envía un resumen anónimo de tu perfil térmico junto con el pronóstico correspondiente — nunca tu nombre ni identificadores personales.

### Stack tecnológico

| Capa | Tecnología |
| :--- | :--- |
| Lenguaje | Kotlin `2.4.21` + Coroutines `1.10.2` |
| UI y animación | Jetpack Compose (`BOM 2026.06.01`), Material 3 Expressive `1.5.0`, `graphics-shapes 1.0.1` |
| Navegación | Navigation Compose `2.8.9` + `kotlinx.serialization 1.8.1` |
| Persistencia local | Room `2.7.0`, DataStore Preferences `1.1.7` |
| Red | Retrofit `2.12.0`, Moshi `1.15.2`, OkHttp `4.10.0` |
| Ubicación y tareas | Play Services Location `21.3.0`, WorkManager `2.12.0` |
| Pruebas | JUnit `4.13.2`, Robolectric `4.16.1`, Compose UI Test |

---

## English

### What is Clima?

**Clima** is a clean, expressive Android weather app (currently in **es-MX**) powered by open **Open-Meteo** forecasts and designed with **Material You / Material 3 Expressive**.

Rather than overwhelming you with clutter or ads, Clima focuses on clarity and one everyday question: *what is the weather like, and what should I wear?* Your thermal profile, comfort history, and settings stay strictly on your device.

### Key Features (v1.0)

- **Expressive Dynamic Hero**
  - Organic weather backdrop that smoothly morphs (`MaterialShapes` + `Morph`) based on current conditions.
  - Pure flat geometric animated weather models (8 base conditions + 4 composed WMO variants) drawn directly on `Canvas`.
  - Layered atmospheric sky canvas with soft clouds, scroll parallax, and subtle static grain.
  - Opaque sticky scroll capsule compressing current temperature and summary as you scroll.
- **24-Hour & 10-Day Forecasts**
  - Horizontal capsule strips with larger shared-clock animated weather icons and animated temperature range bars.
  - **Anchored floating detail menu** with dynamic wrap-content height that lets you switch between hours or days seamlessly without closing.
- **Two-Tier Detail Widgets (8 Metrics)**
  - **Rain, Wind, UV Index, Humidity, Pressure, Visibility, Apparent Temp**, and **Sunrise/Sunset**.
  - Home cards show local data only with subtle ambient motion and viewport-gated entrance replay (`≥ 40%` visible).
  - Tapping a widget opens an **anchored floating menu** with an explicit **`↗`** button to expand into a **full-screen interactive view** featuring scrubbable 24 h charts (Wind, UV, Rain, Apparent Temp), honest current-data scales (Humidity, Pressure, Visibility), interactive sun arc, and *Predictive Back* support.
- **Quick Thermal Profile & Evening Check-In**
  - Optional 3-step onboarding (clothing preference at 15 °C, commute mode, and daily schedule).
  - Optional daily reminder to log how comfortable you felt and gradually calibrate your personal thermal offset locally.
- **Optional AI Outfit Advice**
  - Bring your **own Gemini API key** directly in **Settings**.
  - Works 100% locally with zero empty placeholders when no key is configured.
  - Personalized hero advice card plus on-demand **"Preguntar a la IA"** button in menus and widgets backed by a versioned local cache (`v2`).
- **Location, Units & Theme**
  - City search via Open-Meteo geocoding plus GPS support (defaults to **Mexico City** if location permission is skipped).
  - Switchable units (**°C / °F**, **km/h / mph**) and theme (**System / Light / Dark**) with dynamic color on Android 12+.
- **Hidden Test Mode**
  - Unlocked with **7 taps** on the version row in Settings, featuring a **draggable floating bubble** to preview weather conditions and time of day.

### Privacy & Permissions

No user accounts, no ads, and no third-party analytics or trackers.

| Permission | Purpose |
| :--- | :--- |
| `INTERNET` | Fetch weather and city search results from Open-Meteo (and Gemini only if you provide a key). |
| `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION` | Optional automatic local weather lookup. |
| `POST_NOTIFICATIONS` | Optional daily evening check-in reminder. |

---

## Capturas / Screenshots

<div align="center">
  <table>
    <thead>
      <tr>
        <th align="center">Inicio / Home</th>
        <th align="center">Pronóstico / Forecast</th>
        <th align="center">Detalles / Details</th>
        <th align="center">Perfil térmico / Profile</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td align="center">
          <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" alt="Inicio / Home" width="210" />
        </td>
        <td align="center">
          <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" alt="Pronóstico y menú flotante / Forecast &amp; floating menu" width="210" />
        </td>
        <td align="center">
          <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" alt="Widgets de detalle / Detail widgets" width="210" />
        </td>
        <td align="center">
          <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" alt="Perfil térmico rápido / Quick thermal profile" width="210" />
        </td>
      </tr>
    </tbody>
  </table>
</div>

> *Nota / Note:* Las capturas se leen directamente de `fastlane/metadata/android/en-US/images/phoneScreenshots/` (`1.png`–`4.png`). Si agregas o quitas imágenes (por ejemplo `5.png`), ajusta las columnas correspondientes en esta tabla. / *Screenshots are served directly from `fastlane/metadata/android/en-US/images/phoneScreenshots/` (`1.png`–`4.png`). If you add or remove images (e.g., `5.png`), update the columns in this table accordingly.*

---

## Compilar / Build

### Requisitos / Requirements
- **Android Studio** reciente con soporte para AGP `9.1.1`
- **JDK 11** o superior
- **Android SDK 37** (`minSdk 24`)

### Comandos / Commands

```bash
# Compilar APK de depuración / Build debug APK
./gradlew :app:assembleDebug

# Ejecutar pruebas unitarias / Run unit tests
./gradlew :app:testDebugUnitTest
```

> **Clave de Gemini / Gemini API Key:** No es necesaria para compilar ni para usar el pronóstico. Si deseas habilitar los consejos de IA, puedes ingresar tu propia clave directamente dentro de la app en **Ajustes → Clave de Gemini**.

---

## Créditos y licencia / Credits & License

- Datos meteorológicos y geocodificación por **[Open-Meteo](https://open-meteo.com/)**.
- Distribuido bajo la licencia **Apache License 2.0** (`Apache-2.0`). Consulta el texto completo en [apache.org/licenses/LICENSE-2.0](https://www.apache.org/licenses/LICENSE-2.0).

```text
Copyright 2026 Clima Contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
