# Jehuty XpiderMetal Player

Reproductor de música local y descargador/sincronizador avanzado de letras para **Android (Kotlin + Jetpack Compose + Material 3 + Media3)**, pensado especialmente para bibliotecas extensas de **Metal** (Black Metal, Death Metal, Heavy Metal, Thrash Metal y subgéneros), Rock, Hard Rock, Pop y Rap.

## Características principales

* **Reproductor completo (Media3 / ExoPlayer):** reproducción en segundo plano, controles en notificación y Bluetooth, **Android Auto**, *gapless playback*, cola editable, que se recupera al volver a abrir la app con la misma canción y en el mismo minuto, temporizador de apagado, historial, favoritos y playlists.
* **Información de la canción y de la banda:** datos del archivo y ficha del artista desde Wikipedia, TheAudioDB y Encyclopaedia Metallum (Metal Archives), con fotos (Wikimedia Commons), videos y las bandas similares que hay en la biblioteca (Metal Archives y Deezer). Cada miembro lleva su foto y el acceso a sus otras bandas y proyectos; cada álbum, su portada y una pantalla con datos, canciones y músicos.
* **Traducción en el teléfono (ML Kit):** detecta el idioma de la letra y la traduce al español (se puede apagar), y los textos de la banda en ambos sentidos. Descarga el idioma (unos 30 MB) la primera vez; el texto no sale del teléfono.
* **Estadísticas:** reproducciones, canciones y artistas más escuchados, y lo que nunca se ha reproducido. Una canción cuenta al pasar la mitad o a los 30 segundos.
* **Audio profesional:** Ecualizador (desde Inicio) con presets de metal (*Heavy Metal*, *Classic / NWOBHM*, *Thrash / Death*, *Death*, *Black*, *Doom / Stoner*, *Power / Symphonic*, *Progressive*, *Metalcore / Djent*) y *Rock*, *Bass Boost*, *Vocals*, *Custom* + **ReplayGain** con limitador suave.
* **Visualizador en la portada:** reacciona a la música, con cinco estilos, opacidad y tamaño a elegir, sin permiso de micrófono. El marco toma los colores de la portada, gira y cambia con el ritmo, y tiene siete estilos: liso, gradiente, picos, barras, onda, puntos y anillos. La barra de progreso tiene nueve, uno de ellos Nothing OS.
* **Biblioteca local compatible con Google Play Store:** `MediaStore` + permisos de carpetas **SAF** (`ACTION_OPEN_DOCUMENT_TREE`) para escribir `.lrc` e incrustar tags en **MP3** (`USLT` + opción `SYLT`), **FLAC** (`LYRICS`), **M4A/AAC/ALAC** (`©lyr`), **OGG** y **Opus** (`OpusTags`).
* **Editor de tags y archivos:** campos y portada (del teléfono o de iTunes, Deezer y Metal Archives, en una canción o todo el álbum), renombrado con tokens (`{track}. {title}`) y, en la vista de carpetas, reestructuración a `{artist}/{year} {album}`. Siempre con vista previa antes de mover o renombrar.
* **Descarga desde Jellyfin:** canciones sueltas o álbumes completos, con tags y portada, en `Music/Jellyfin/{artist}/{year} {album}/`.
* **Motor de letras multi-fuente:**
  * Cascada gratuita: **LRCLIB**, **NetEase**, **Kugou**.
  * APIs con clave propia: **Musixmatch** y **Genius API**.
  * Scraper web *headless* por defecto: **Encyclopaedia Metallum (Metal-Archives)**, **Genius**, **DarkLyrics**, **AZLyrics** y sitios personalizados configurables.
  * **Navegador WebView integrado** con búsqueda DuckDuckGo/Google y un solo botón para usar la letra de la página: la detecta, toma lo seleccionado o deja tocarla.
  * Descarga por canción o por álbum, con el destino (`.lrc`, incrustar o ambos) elegido una vez en Ajustes.
* **Visor karaoke y Editor de letras:** auto-scroll, resaltado palabra por palabra **Enhanced LRC (`<mm:ss.xx>`)**, tocar línea para saltar, ajuste del tiempo mientras suena, y un editor para sincronizar en automático o a mano, con una marca en la barra por cada línea. En el reproductor se pasa de la portada a las letras deslizando.
* **Autosincronización con IA:**
  * **Nube / Servidor propio:** Gemini Audio API (alineación forzada multimodal), OpenAI Whisper API, **Ollama** (con un modelo que acepte audio, como `gemma4:e2b`) y servidor propio WhisperX. En Ajustes se elige el modo y solo aparece lo que ese necesita.
  * **On-Device (Offline):** descarga bajo demanda de modelos cuantizados ONNX (**ONNX Runtime Android**) + alineación forzada por envolvente vocal.
* **Temas personalizables:** AMOLED + colores dinámicos de carátula, Material You, Oscuro Metálico Fijo y creador de paletas personalizadas (con tokens aislados en `ui/theme/DesignTokens.kt`).
* **Modos y herramientas**:
  * **Mix Mode**: tus canciones como un set de DJ, con fundido de 3 a 12 s y tempo ajustado cuando dos canciones se parecen.
  * **Mood Mode**: detecta el mood de tus últimas 30 canciones y crea una playlist. Puede estimarlo en el teléfono (género y sonido, sin IA generativa) o con IA: **Gemini** o tu propio servidor **Ollama**, que reciben títulos, artistas y géneros solo si lo aceptas.
  * **Unir canciones**: varias canciones en un solo archivo M4A, con fundido a compás, volumen igualado, recorte de cada canción y la opción de escuchar cada unión antes de crear el archivo.
  * **Historial con calendario**: las canciones y el mood de cada día.

## Descargar APK compilado (GitHub Actions)

Cada push a `main` ejecuta las pruebas unitarias y compila el APK automáticamente en la pestaña **Actions → Build XpiderMetal Android APK → Artifacts → `XpiderMetal-debug-apk`**.

## Compilar localmente en Android Studio o CLI

```bash
./gradlew testDebugUnitTest assembleDebug
```

El APK generado se encuentra en `app/build/outputs/apk/debug/app-debug.apk`.
