# Jehuty XpiderMetal Player

Reproductor de música local y descargador/sincronizador avanzado de letras para **Android (Kotlin + Jetpack Compose + Material 3 + Media3)**, pensado especialmente para bibliotecas extensas de **Metal** (Black Metal, Death Metal, Heavy Metal, Thrash Metal y subgéneros), Rock, Hard Rock, Pop y Rap.

## Características principales

* **Reproductor completo (Media3 / ExoPlayer):** reproducción en segundo plano, controles en notificación y Bluetooth, **Android Auto**, *gapless playback*, cola editable, temporizador de apagado, historial, favoritos y playlists.
* **Información de la canción y de la banda:** datos del archivo y ficha del artista desde Wikipedia y Encyclopaedia Metallum (Metal Archives).
* **Audio profesional:** Ecualizador (desde Inicio) con presets de metal (*Heavy Metal*, *Classic / NWOBHM*, *Thrash / Death*, *Death*, *Black*, *Doom / Stoner*, *Power / Symphonic*, *Progressive*, *Metalcore / Djent*) y *Rock*, *Bass Boost*, *Vocals*, *Custom* + **ReplayGain** con limitador suave.
* **Biblioteca local compatible con Google Play Store:** `MediaStore` + permisos de carpetas **SAF** (`ACTION_OPEN_DOCUMENT_TREE`) para escribir `.lrc` e incrustar tags en **MP3** (`USLT` + opción `SYLT`), **FLAC** (`LYRICS`), **M4A/AAC/ALAC** (`©lyr`), **OGG** y **Opus** (`OpusTags`).
* **Motor de letras multi-fuente:**
  * Cascada gratuita: **LRCLIB**, **NetEase**, **Kugou**.
  * APIs con clave propia: **Musixmatch** y **Genius API**.
  * Scraper web *headless* por defecto: **Encyclopaedia Metallum (Metal-Archives)**, **Genius**, **DarkLyrics**, **AZLyrics** y sitios personalizados configurables.
  * **Navegador WebView integrado** con búsqueda DuckDuckGo/Google, detección automática DOM, selector visual *"Tocar bloque"* e importación desde selección nativa.
  * Descarga por canción o por álbum, preguntando siempre destino (`.lrc`, incrustar o ambos).
* **Visor karaoke y Editor de letras:** auto-scroll, resaltado palabra por palabra **Enhanced LRC (`<mm:ss.xx>`)**, tocar línea para saltar, ajuste de offset en vivo (`±100ms`, `±500ms`, `±1s`), modo **Tap-to-Sync** y editor completo línea por línea / texto crudo.
* **Autosincronización con IA:**
  * **Nube / Servidor propio:** Gemini Audio API (alineación forzada multimodal), OpenAI Whisper API y servidor propio WhisperX.
  * **On-Device (Offline):** descarga bajo demanda de modelos cuantizados ONNX (**ONNX Runtime Android**) + alineación forzada por envolvente vocal.
* **Temas personalizables:** AMOLED + colores dinámicos de carátula, Material You, Oscuro Metálico Fijo y creador de paletas personalizadas (con tokens aislados en `ui/theme/DesignTokens.kt`).

## Descargar APK compilado (GitHub Actions)

Cada push a `main` ejecuta las pruebas unitarias y compila el APK automáticamente en la pestaña **Actions → Build XpiderMetal Android APK → Artifacts → `XpiderMetal-debug-apk`**.

## Compilar localmente en Android Studio o CLI

```bash
./gradlew testDebugUnitTest assembleDebug
```

El APK generado se encuentra en `app/build/outputs/apk/debug/app-debug.apk`.
