# Jehuty XpiderMetal Player

Reproductor de música local y descargador/sincronizador avanzado de letras para **Android (Kotlin + Jetpack Compose + Material 3 + Media3)**, pensado especialmente para bibliotecas extensas de **Metal** (Black Metal, Death Metal, Heavy Metal, Thrash Metal y subgéneros), Rock, Hard Rock, Pop y Rap.

## Características principales

* **Reproductor completo (Media3 / ExoPlayer):** reproducción en segundo plano, controles en notificación y Bluetooth, **Android Auto**, *gapless playback*, cola editable, que se recupera al volver a abrir la app con la misma canción y en el mismo minuto, temporizador de apagado (por tiempo o por canciones, con historial de sueño), varios modos de aleatorio, historial, favoritos y playlists.
* **Información de la canción y de la banda:** datos del archivo y ficha del artista desde Wikipedia, TheAudioDB y Encyclopaedia Metallum (Metal Archives) y Bandcamp (con su logo y su enlace), una tarjeta por origen, con fotos (Wikimedia Commons), videos y las bandas similares que hay en la biblioteca (Metal Archives y Deezer). Cada miembro lleva su foto y el acceso a sus otras bandas y proyectos; cada álbum, su portada y una pantalla con datos, canciones y músicos. Si hay varias bandas con el mismo nombre se elige la correcta, y la app lo recuerda.
* **Traducción en el teléfono (ML Kit):** detecta el idioma de la letra y la traduce al español junto con el título de la canción (se puede apagar), y los textos de la banda en ambos sentidos. Descarga el idioma (unos 30 MB) la primera vez; el texto no sale del teléfono.
* **Estadísticas:** reproducciones, canciones y artistas más escuchados, lo que nunca se ha reproducido y un resumen de cada mes. Una canción cuenta al pasar la mitad o a los 30 segundos.
* **Audio profesional:** Ecualizador (desde Inicio) con presets de metal (*Heavy Metal*, *Classic / NWOBHM*, *Thrash / Death*, *Death*, *Black*, *Doom / Stoner*, *Power / Symphonic*, *Progressive*, *Metalcore / Djent*) y *Rock*, *Bass Boost*, *Vocals*, *Custom* + **ReplayGain** con limitador suave. El **ecualizador automático** (apagado por defecto) se adapta a cada canción por su género y cómo suena, y cada género puede tener su propio preset, con una recomendación hecha en el teléfono.
* **Visualizador en la portada:** reacciona a la música, con cinco estilos, opacidad y tamaño a elegir, sin permiso de micrófono. El marco toma los colores de la portada, gira y cambia con el ritmo, y tiene siete estilos: liso, gradiente, picos, barras, onda, puntos y anillos. La barra de progreso tiene nueve, uno de ellos Nothing OS.
* **Biblioteca local compatible con Google Play Store:** `MediaStore` + permisos de carpetas **SAF** (`ACTION_OPEN_DOCUMENT_TREE`) para escribir `.lrc` e incrustar tags en **MP3** (`USLT` + opción `SYLT`), **FLAC** (`LYRICS`), **M4A/AAC/ALAC** (`©lyr`), **OGG** y **Opus** (`OpusTags`).
* **Editor de tags y archivos:** campos y portada (del teléfono o de iTunes, Deezer y Metal Archives, en una canción o todo el álbum), renombrado con tokens (`{track}. {title}`) y, en la vista de carpetas, reestructuración a `{artist}/{year} {album}`. Siempre con vista previa antes de mover o renombrar.
* **Imágenes de la canción:** ver todas las que lleva dentro el archivo y poner una como portada de todo el álbum, sin perder las anteriores. Con Gemini activo, crea una imagen a partir de la letra, que se descarga o se agrega a la canción. Siempre pregunta antes: Google recibe el título, el artista y la letra, y cobra cada imagen.
* **Tareas en segundo plano:** las descargas de letras (con hasta 3 intentos), videos, audio y canciones, la sincronización con Jellyfin y los demás trabajos largos siguen mientras usas la app o la dejas. **Ajustes → Tareas en segundo plano** muestra su avance y permite detenerlos o reintentarlos; un contador en Ajustes dice cuántos hay activos y una notificación avisa al terminar cada uno.
* **YouTube:** busca los videos de una banda, los reproduce dentro de la app y descarga el video o el audio con **yt-dlp** en la carpeta que elijas. Descarga solo lo que es tuyo o para lo que tienes permiso.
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
  * **Uso de tokens de Gemini:** entrada, salida y total de cada petición, y un acumulado en Ajustes. El crédito restante solo se ve en Google AI Studio, que se abre dentro de la app.
  * **On-Device (Offline):** descarga bajo demanda de modelos cuantizados ONNX (**ONNX Runtime Android**) + alineación forzada por envolvente vocal.
* **Temas personalizables:** AMOLED + colores dinámicos de carátula, Material You, Oscuro Metálico Fijo y creador de paletas personalizadas (con tokens aislados en `ui/theme/DesignTokens.kt`).
* **Modos y herramientas**:
  * **Mix Mode**: tus canciones como un set de DJ, con fundido de 3 a 12 s y tempo ajustado cuando dos canciones se parecen.
  * **Mood Mode**: detecta el mood de tus últimas 30 canciones y crea una playlist. Puede estimarlo en el teléfono (género y sonido, sin IA generativa) o con la IA elegida en Ajustes: **Gemini**, **OpenAI** o tu propio servidor **Ollama**, que reciben títulos, artistas y géneros solo si lo aceptas. Trabaja en segundo plano y avisa al terminar.
  * **Unir canciones**: varias canciones en un solo archivo M4A, con fundido a compás, volumen igualado, recorte de cada canción y la opción de escuchar cada unión antes de crear el archivo.
  * **Respaldo y restauración**: ajustes, historial y, si quieres, las claves de IA, en un archivo cifrado con tu contraseña. Sin ella no se puede abrir.
  * **Historial con calendario**: las canciones y el mood de cada día.

## Descargar APK compilado (GitHub Actions)

Cada push a `main` ejecuta las pruebas unitarias y compila el APK automáticamente en la pestaña **Actions → Build XpiderMetal Android APK → Artifacts → `XpiderMetal-debug-apk`**.

## Compilar localmente en Android Studio o CLI

```bash
./gradlew testDebugUnitTest assembleDebug
```

El APK generado se encuentra en `app/build/outputs/apk/debug/app-debug.apk`.

## Licencias de terceros

Las descargas de YouTube usan [youtubedl-android](https://github.com/yausername/youtubedl-android), con licencia **GPL-3.0**: tenlo en cuenta si distribuyes la app. Las demás están en **Ajustes → Acerca de**.
