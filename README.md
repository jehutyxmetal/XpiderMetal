# XpiderMetal Player

Reproductor de música local y descargador/sincronizador avanzado de letras para **Android (Kotlin + Jetpack Compose + Material 3 + Media3)**, pensado especialmente para bibliotecas extensas de **Metal** (Black Metal, Death Metal, Heavy Metal, Thrash Metal y subgéneros), Rock, Hard Rock, Pop y Rap.

## Capturas

<table>
<tr><td align="center"><img src="docs/screenshots/inicio.png" width="200" alt="Inicio"><br><sub>Inicio</sub></td><td align="center"><img src="docs/screenshots/reproduciendo.png" width="200" alt="Reproductor con visualizador"><br><sub>Reproductor con visualizador</sub></td><td align="center"><img src="docs/screenshots/letras.png" width="200" alt="Letras sincronizadas"><br><sub>Letras sincronizadas</sub></td><td align="center"><img src="docs/screenshots/biblioteca.png" width="200" alt="Biblioteca"><br><sub>Biblioteca</sub></td></tr>
<tr><td align="center"><img src="docs/screenshots/metal-hero.png" width="200" alt="Metal Hero"><br><sub>Metal Hero</sub></td><td align="center"><img src="docs/screenshots/metal-hero-niveles.png" width="200" alt="Metal Hero: parte y nivel"><br><sub>Metal Hero: parte y nivel</sub></td><td align="center"><img src="docs/screenshots/puzle.png" width="200" alt="Puzle de portadas"><br><sub>Puzle de portadas</sub></td><td align="center"><img src="docs/screenshots/vis.png" width="200" alt="VIS y su perfil"><br><sub>VIS y su perfil</sub></td></tr>
<tr><td align="center"><img src="docs/screenshots/organizador.png" width="200" alt="New Music Organizer"><br><sub>New Music Organizer</sub></td><td align="center"><img src="docs/screenshots/ecualizador.png" width="200" alt="Ecualizador"><br><sub>Ecualizador</sub></td><td align="center"><img src="docs/screenshots/temporizador.png" width="200" alt="Temporizador de apagado"><br><sub>Temporizador de apagado</sub></td></tr>
</table>

Las canciones, bandas y portadas de las capturas son inventadas.

## Características principales

* **Bienvenida y dos modos:** la primera vez eliges idioma, tema, perfil y modo; después, unas pocas pantallas explican lo principal, dónde se usa la IA y para qué es cada permiso. El modo **simple** muestra lo esencial, también en la bienvenida y en el menú lateral, y el **avanzado**, todo; se cambia cuando quieras en **Ajustes → Modo simple o avanzado**.
* **Tu perfil:** foto, nombre y cumpleaños, todo opcional. La foto abre el menú lateral (sin ella, el logo de la app) y se guarda en tus respaldos.
* **VIS (Very Important Songs):** las canciones que significan algo para ti, por encima de las favoritas. Se marcan con el diamante de *Reproduciendo* o de la notificación del reproductor, admiten un comentario escrito o dictado, y tienen su lugar en Inicio y en la biblioteca. Con tres o más se dibuja un perfil animado a partir de su género, sonido, años y lo que dicen tus comentarios. Se hace en el teléfono, sin IA, y es un juego, no una evaluación psicológica.
* **Inicio a tu gusto:** ordena los botones y ordena u oculta las secciones. Con tu fecha de nacimiento (opcional), *Surprise me!* señala tu generación y el día de tu cumpleaños hay una selección de canciones.
* **Reproductor completo (Media3 / ExoPlayer):** reproducción en segundo plano, controles en notificación y Bluetooth, **Android Auto**, *gapless playback*, cola editable, que se recupera al volver a abrir la app con la misma canción y en el mismo minuto, temporizador de apagado (por tiempo o por canciones, con historial de sueño y un volumen propio, que al terminar vuelve al de antes y cierra la app; una notificación fija muestra el modo y lo que falta, con botones para detenerlo y reiniciarlo, y al volver a la app un aviso lleva a su pantalla), varios modos de aleatorio, historial, favoritos y playlists.
* **Información de la canción y de la banda:** datos del archivo y ficha del artista desde Wikipedia, TheAudioDB y Encyclopaedia Metallum (Metal Archives) y Bandcamp (con su logo, su enlace y los datos, canciones y precio de cada disco; su icono sale también en la reproducción si la banda está ahí), una tarjeta por origen, con fotos (Wikimedia Commons), videos y las bandas similares que hay en la biblioteca (Metal Archives y Deezer). Cada miembro lleva su foto y el acceso a sus otras bandas y proyectos; cada álbum, su portada y una pantalla con datos, canciones y músicos. Si hay varias bandas con el mismo nombre se elige la correcta, y la app lo recuerda.
* **Radio y podcasts** (en su propia pestaña): una sección aparte de tu música, con su propio historial. La radio sale del directorio comunitario [Radio Browser](https://www.radio-browser.info): primero las emisoras de tu país y luego las más populares del mundo, por género (rock, metal y sus derivados al principio, y todos los demás), país, idioma y calidad; muestra la canción que suena y la busca en tu biblioteca, se reconecta sola y admite emisoras propias por su dirección. Los podcasts se buscan en el directorio de Apple o se agregan por su RSS; muestra el episodio más reciente de los que sigues, recuerda dónde dejaste cada uno, cambia la velocidad y descarga episodios. La pestaña «En español» reúne, por género, las emisoras y los podcasts de rock y metal en español. Al volver a tu música, la cola sigue donde estaba. Traduce las descripciones en el teléfono, y tus emisoras y podcasts se exportan e importan en un archivo OPML, que otras apps de podcasts también entienden; además van en el respaldo.
* **Actualizaciones** (*Ajustes → Acerca de*): busca versiones nuevas en los releases de GitHub, una vez al día o cuando se lo pidas, te avisa con una notificación, y las descarga, comprueba e instala con tu permiso.
* **Menú lateral** (toca tu foto o el logo): todos los módulos de la app en un solo lugar, por grupos, o una lista corta en el modo simple.
* **Metal Hero** (*Ajustes → XpiderGames*): toca tus propias canciones. Las que juegas se guardan solas en la playlist *Xpider Metal Hero*, que no se puede borrar, aunque sí quitarle canciones. La app encuentra las notas en el teléfono, siguiendo el pulso y el tono de cada canción. Tiene tres niveles, notas largas, combos y Furia, y se puede tocar la canción completa o solo una parte. No cambia lo que suena en el reproductor. Si tienes instalado [Xpider Metal Trve Hero](https://github.com/jehutyxmetal/XpiderMetalTrveHero), *Jugar en Metal Hero*, en el menú del reproductor, abre la canción en ese juego. También hay un **Puzle de portadas** con las de tus discos.
* **New Music Organizer** (*Ajustes → Tools*): ordena la música nueva antes de llevarla a la biblioteca. Muestra las carpetas en cuadrícula, edita sus etiquetas y portadas, descomprime archivos, renombra canciones y carpetas con ejemplos a la vista, y mueve o borra lo que elijas.
* **Traducción en el teléfono (ML Kit):** detecta el idioma de la letra y la traduce al español junto con el título de la canción (se puede apagar), y los textos de la banda en ambos sentidos. Descarga el idioma (unos 30 MB) la primera vez; el texto no sale del teléfono.
* **Canciones saltadas:** cuenta cuántas veces pasas a la siguiente durante los primeros 30 segundos de una canción. Tras 5 saltos seguidos sin escucharla (se puede cambiar) aparece en su sección: en Inicio y en Ajustes → Herramientas eliges, una por una o varias a la vez, si las mantienes o borras sus archivos (solo los del teléfono).
* **Estadísticas:** reproducciones, canciones y artistas más escuchados, lo que nunca se ha reproducido y un resumen de cada mes. Una canción cuenta al pasar la mitad o a los 30 segundos.
* **Audio profesional:** Ecualizador (desde Inicio) con presets de metal (*Heavy Metal*, *Classic / NWOBHM*, *Thrash / Death*, *Death*, *Black*, *Doom / Stoner*, *Power / Symphonic*, *Progressive*, *Metalcore / Djent*) y *Rock*, *Bass Boost*, *Vocals*, *Custom* + **ReplayGain** con limitador suave. El **ecualizador automático** (apagado por defecto) se adapta a cada canción por su género y cómo suena, y cada género puede tener su propio preset, con una recomendación hecha en el teléfono.
* **Visualizador en la portada:** reacciona a la música, con diez estilos, opacidad y tamaño a elegir, sin permiso de micrófono. El marco toma los colores de la portada, gira y cambia con el ritmo, y tiene once estilos, entre ellos picos, alambre de púas, diamantes y neón. La barra de progreso tiene catorce, uno de ellos Nothing OS.
* **Biblioteca local compatible con Google Play Store:** `MediaStore` + permisos de carpetas **SAF** (`ACTION_OPEN_DOCUMENT_TREE`) para escribir `.lrc` e incrustar tags en **MP3** (`USLT` + opción `SYLT`), **FLAC** (`LYRICS`), **M4A/AAC/ALAC** (`©lyr`), **OGG** y **Opus** (`OpusTags`).
* **Editor de tags y archivos:** campos y portada (del teléfono o de iTunes, Deezer y Metal Archives, en una canción o todo el álbum), renombrado con tokens (`{track}. {title}`) y, en la vista de carpetas, reestructuración a `{artist}/{year} {album}`. Siempre con vista previa antes de mover o renombrar. Autocompleta con los artistas, álbumes y géneros de tu biblioteca, busca en internet los tags que faltan y cambia las mayúsculas de todos los textos.
* **Ventana flotante (Picture-in-Picture):** al salir de la app con música sonando queda una ventana pequeña con la portada y los controles. Se apaga en *Ajustes → Ventana flotante*.
* **Letras en un ZIP** (*Ajustes → Herramientas*): reúne en un archivo las letras guardadas en el teléfono, para guardarlo o compartirlo. Se eligen las canciones, cada una indica si su letra está sincronizada (`.lrc`) o es texto plano (`.txt`), y se puede buscar y filtrar.
* **Canciones con información incompleta** (*Ajustes → Herramientas*): localiza las de las carpetas de tu biblioteca que no tienen etiquetas o portada y busca lo que falta en Deezer e iTunes. Muestra lo encontrado antes de guardarlo, no toca lo que el archivo ya tiene y deja sin seleccionar las coincidencias dudosas.
* **Editor avanzado:** disco, compositor, autor de la letra, sello, pulsaciones y comentario, y varias imágenes por canción.
* **Imágenes de la canción:** ver todas las que lleva dentro el archivo y poner una como portada de todo el álbum, sin perder las anteriores. Crea una a partir de la letra, que se descarga o se agrega a la canción, con:
  * **Una IA local:** el servidor de **LLM Hub Desktop** (puerto 8642) o de **Stable Diffusion WebUI** (`--api`), en tu red.
  * **LLM Hub en el teléfono:** no permite que otras apps le pidan imágenes, así que la app copia el prompt, lo abre y luego toma la imagen de la galería.
  * **Gemini:** siempre pregunta antes. Google recibe el título, el artista y la letra, y cobra cada imagen.
* **Tareas en segundo plano:** las descargas de letras, videos, audio y canciones, la sincronización con Jellyfin y los demás trabajos largos siguen mientras usas la app o la dejas. **Ajustes → Tareas en segundo plano** muestra su avance y permite detenerlos o reintentarlos; un contador en Ajustes dice cuántos hay activos y una notificación avisa al terminar cada uno, con un botón para reintentar los que fallan.
* **YouTube:** busca los videos de una banda, los reproduce dentro de la app y descarga el video o el audio con **yt-dlp** en la carpeta que elijas y con la calidad que elijas (video de 360p a 1080p, audio de 48 o 128 kbps). Un historial guarda cada descarga con su calidad, tamaño y fecha. Descarga solo lo que es tuyo o para lo que tienes permiso.
* **Descarga desde Jellyfin:** canciones sueltas o álbumes completos, con tags y portada, en `Music/Jellyfin/{artist}/{year} {album}/`.
* **Motor de letras multi-fuente:**
  * Cascada gratuita: **LRCLIB**, **NetEase**, **Kugou**.
  * APIs con clave propia: **Musixmatch** y **Genius API**.
  * Scraper web *headless* por defecto: **Encyclopaedia Metallum (Metal-Archives)**, **Genius**, **DarkLyrics**, **AZLyrics** y sitios personalizados configurables.
  * **Navegador WebView integrado** con búsqueda DuckDuckGo/Google y un solo botón para usar la letra de la página: la detecta, toma lo seleccionado o deja tocarla.
  * Las letras sincronizadas van primero. Si hay varias que coinciden, pregunta si quieres verlas y elegir (se apaga en Ajustes).
  * Descarga por canción o por álbum, con el destino (`.lrc`, incrustar o ambos) elegido una vez en Ajustes.
* **Visor karaoke y Editor de letras:** auto-scroll, resaltado palabra por palabra **Enhanced LRC (`<mm:ss.xx>`)**, tocar línea para saltar, ajuste del tiempo mientras suena, y un editor para sincronizar en automático o a mano, con una marca en la barra por cada línea. Las letras se comparten y se cargan como archivos `.lrc`. En el reproductor se pasa de la portada a las letras deslizando.
* **Autosincronización con IA:**
  * **Nube / Servidor propio:** Gemini Audio API (alineación forzada multimodal), OpenAI Whisper API, **Ollama** (con un modelo que acepte audio, como `gemma4:e2b`) y servidor propio WhisperX. En Ajustes se elige el modo y solo aparece lo que ese necesita.
  * **Uso de tokens de Gemini:** entrada, salida y total de cada petición, y un acumulado en Ajustes. El crédito restante solo se ve en Google AI Studio, que se abre dentro de la app.
  * **On-Device (Offline):** descarga bajo demanda de modelos cuantizados ONNX (**ONNX Runtime Android**). **TinyASR** reconoce palabras sueltas en inglés, español, italiano o portugués y coloca con ellas la letra; si reconoce muy pocas, como suele pasar con guturales, alineación forzada por envolvente vocal.
* **Temas personalizables:** AMOLED + colores dinámicos de carátula, Material You, Oscuro Metálico Fijo, Huichol (Wixárika) con fondo, letras y controles propios, y creador de paletas personalizadas (con tokens aislados en `ui/theme/DesignTokens.kt`).
* **Modos y herramientas**:
  * **Mix Mode**: tus canciones como un set de DJ, con fundido de 3 a 12 s y tempo ajustado cuando dos canciones se parecen.
  * **Mood Mode**: detecta el mood de tus últimas 30 canciones y crea una playlist. Puede estimarlo en el teléfono (género y sonido, sin IA generativa) o con la IA elegida en Ajustes: **Gemini**, **OpenAI** o una IA local (**Ollama**, **PocketPal AI**, **llama.cpp** en Termux u otra compatible con OpenAI), que reciben títulos, artistas y géneros solo si lo aceptas. Trabaja en segundo plano y avisa al terminar.
  * **Unir canciones**: varias canciones en un solo archivo M4A, con fundido a compás, volumen igualado, recorte de cada canción y la opción de escuchar cada unión antes de crear el archivo.
  * **Respaldo y restauración**: ajustes, historial, VIS, canciones saltadas, favoritos (canciones, álbumes y artistas), listas de reproducción y, si quieres, las claves de IA, en un archivo cifrado con tu contraseña. Sin ella no se puede abrir. Al restaurar, cada dato vuelve a su canción aunque esta haya cambiado de carpeta, de nombre de archivo o de etiquetas. También se guarda y se restaura en **Google Drive**, con el selector de archivos de Android y sin dar a la app acceso a tu cuenta.
  * **Historial con calendario**: las canciones y el mood de cada día.

## Instalar y actualizar

El APK de cada versión está en [Releases](https://github.com/jehutyxmetal/XpiderMetal/releases/latest). Con [Obtainium](https://github.com/ImranR98/Obtainium) se instala y se actualiza agregando la dirección `https://github.com/jehutyxmetal/XpiderMetal`.

## Descargar APK compilado (GitHub Actions)

Cada push a `main` ejecuta las pruebas unitarias y compila el APK automáticamente en la pestaña **Actions → Build XpiderMetal Android APK → Artifacts → `XpiderMetal-debug-apk`**.

## Compilar localmente en Android Studio o CLI

```bash
./gradlew testDebugUnitTest assembleDebug
```

El APK generado se encuentra en `app/build/outputs/apk/debug/app-debug.apk`.

## Licencias de terceros

Las descargas de YouTube usan [youtubedl-android](https://github.com/yausername/youtubedl-android), con licencia **GPL-3.0**: tenlo en cuenta si distribuyes la app. Las demás están en **Ajustes → Acerca de**.
