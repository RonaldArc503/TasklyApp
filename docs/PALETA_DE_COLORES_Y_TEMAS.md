# Paleta de colores y temas de TasklyApp

Referencia de la interfaz Android revisada el 26 de noviembre de 2026. Los valores se tomaron del código local. `#RRGGBB` indica un color opaco y `#AARRGGBB` incluye la opacidad al principio. El color que se ve en pantalla puede variar cuando se combina con un degradado, una portada o una capa translúcida.

## Qué determina el tema de cada pantalla

| Área | Qué controla su apariencia |
| --- | --- |
| Inicio de sesión, Inicio, Tareas, Avisos, Perfil, Configuración, Guardados, Portapapeles y Convertidor | **Perfil → Configuración → Apariencia → Tema** permite elegir **Oscuro** o **Claro**. Oscuro es el valor inicial. La elección se guarda en el dispositivo bajo `taskly_settings/dark_theme`. Algunos componentes aplican colores propios. |
| Chat | Las rutas de conversaciones, hilos, búsqueda y ficha del chat reciben un esquema oscuro con acento cian, incluso con el tema general en Claro. |
| Música | Inicio, Mis listas, Mi biblioteca, detalle de lista y reproductor usan variantes según el modo claro u oscuro de Android. Descubrir tiene un fondo oscuro fijo. El color de la pista cambia los acentos del reproductor. |
| Alarma a pantalla completa | La actividad de alarma tiene un degradado oscuro fijo. |

Fuentes de la selección de tema y su persistencia. [MainActivity.kt](../app/src/main/java/com/ronaldcolocho/taskly/MainActivity.kt), [SettingsScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/settings/SettingsScreen.kt), [SettingsRepositoryImpl.kt](../app/src/main/java/com/ronaldcolocho/taskly/data/repository/SettingsRepositoryImpl.kt), [AppNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/navigation/AppNavigation.kt).

## Tema general de Compose

Índigo, esmeralda, ámbar y rojo conservan el mismo valor en ambos modos. El cambio de tema afecta principalmente al fondo, las superficies, el texto y los bordes.

| Rol de Material 3 | Oscuro | Claro | Dónde aparece |
| --- | --- | --- | --- |
| Principal `primary` | `#4F46E5` | `#4F46E5` | Acciones principales y selección. Por ejemplo, crear una tarea y acciones del Portapapeles. |
| Secundario `secondary` | `#10B981` | `#10B981` | Acento esmeralda. En Inicio identifica una tarea completada en el resumen. |
| Terciario `tertiary` | `#FBBF24` | `#FBBF24` | Acento ámbar en el degradado de Inicio y en el aviso sin conexión. |
| Error `error` | `#DC2626` | `#DC2626` | Errores de autenticación y acciones para eliminar tareas. |
| Fondo `background` | `#020617` | `#F8FAFC` | Fondo general de pantallas como Convertidor. La navegación usa el fondo del esquema activo para las barras de Android. |
| Superficie `surface` | `#0F172A` | `#FFFFFF` | Tarjetas y paneles que usan la superficie del tema. |
| Texto sobre fondo y superficie `onBackground` / `onSurface` | `#F8FAFC` | `#0F172A` | Texto e iconos sobre superficies neutras. |
| Contenido sobre principal y secundario `onPrimary` / `onSecondary` | `#FFFFFF` | `#FFFFFF` | Texto o iconos sobre índigo o esmeralda cuando el componente usa estos roles. |
| Contenido sobre terciario `onTertiary` | `#0F172A` | `#0F172A` | Texto o iconos sobre el ámbar. |
| Borde suave `outlineVariant` | `#1E293B` | `#E2E8F0` | Bordes de baja intensidad, por ejemplo en las tarjetas del Convertidor. |

Roles como `primaryContainer`, `secondaryContainer`, `tertiaryContainer` y `surfaceVariant` conservan los valores que aporta Material 3 en cada esquema. Inicio usa esos contenedores en las tarjetas del resumen. [Color.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/theme/Color.kt), [Theme.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/theme/Theme.kt), [HomeScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/home/HomeScreen.kt).

### Colores propios de pantallas generales

| Pantalla | Aplicación |
| --- | --- |
| **Tareas** | En tarjetas y pestañas, **Por hacer** usa ámbar `#FBBF24`, **En progreso** índigo `#4F46E5` y **Completada** esmeralda `#10B981`. El resumen de **Inicio** muestra **Por hacer** en rojo `#DC2626`. El resaltado de la tarjeta enfocada usa borde `#F59E0B` en oscuro o `#D97706` en claro, según Android. [TaskCard.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/tasks/TaskCard.kt), [TasksScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/tasks/TasksScreen.kt), [HomeScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/home/HomeScreen.kt). |
| **Avisos** | Las tarjetas vencidas o con hasta 3 días para vencer usan borde rojo `#F87171`, las de 4 a 7 días naranja `#FB923C` y las de más de 7 días verde `#34D399`. Los fondos en claro son `#FEF2F2`, `#FFF7ED` y `#ECFDF5`, respectivamente. En oscuro se aplican tintes translúcidos `#1AEF4444`, `#1AF97316` y `#1A10B981`, según el modo de Android. La etiqueta **Pospuesto** usa fondo `#FEF3C7` y texto `#B45309`. [RemindersScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/reminders/RemindersScreen.kt). |
| **Alarma** | La pantalla que se abre al sonar usa el degradado `#111827` → `#312E81` → `#0F172A`. [ReminderAlarmActivity.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/reminders/ReminderAlarmActivity.kt). |
| **Guardados** | Los iconos de enlaces usan fondo turquesa `#CCFBF1` e icono `#0D9488`. Los demás usan `#E0E7FF` e índigo `#4F46E5`. Los fijados llevan borde `#FCD34D` y el pin usa fondo `#FEF3C7` e icono `#D97706`. El fondo de la tarjeta usa la superficie del tema general. [SavedScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/saved/SavedScreen.kt). |
| **Perfil** | El avatar selecciona un color estable a partir del identificador, correo o nombre. La paleta es `#2563EB`, `#059669`, `#7C3AED`, `#EA580C`, `#DC2626` y `#0F9E9A`. Se aplica al fondo, borde, inicial cuando falta la foto y botón para editarla. [ProfileScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/profile/ProfileScreen.kt). |
| **Convertidor** | Los avisos usan fondo `#FFFBEB` y texto `#B45309`. Los errores usan fondo `#FEF2F2` y texto `#DC2626`. [ConverterScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/converter/ConverterScreen.kt). |

## Chat

El carbón y el gris azulado forman el fondo, las tarjetas y las burbujas. El cian destaca acciones y selecciones. El esquema se aplica al listado, la conversación, los hilos, la búsqueda y la ficha del chat mediante las rutas `chat…`. [AppNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/navigation/AppNavigation.kt), [ChatColors.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/theme/ChatColors.kt).

| Color | Uso |
| --- | --- |
| `#0E1217` | Fondo del directorio y de las conversaciones. El directorio añade una luz suave `#1A1D34`. |
| `#141A22` / `#1A212B` | Superficie de chat y superficie elevada. La primera se usa al 96 % en barras del chat. La segunda es el fondo de los mensajes recibidos. |
| `#252D3A` / `#222A36` | Divisores, borde de burbujas recibidas y borde de barras. |
| `#182C39` / `#253F51` | Fondo y borde de los mensajes propios. |
| `#EEF2F8` / `#8F9BB0` | Texto principal y secundario, respectivamente. |
| `#3DD6F5` / `#123845` | Acento cian y contenedor para selección. El degradado cian a `#6EA8FF` aparece en acciones como crear chat y enviar adjuntos. |
| `#2BAC76` / `#F2C744` / `#F97066` | Verde para presencia y rol secundario, amarillo para rol terciario y coral para errores o eliminación. |

El **visor de fotos y videos** añade un fondo casi negro `#090B0E`. La **ficha del chat** define sus propios tonos de fondo `#14181E`, panel `#161B23`, tarjeta `#1B212B`, borde `#2B3444` y acento `#38D0EE`. El **panel de adjuntos** usa fondo `#171C25`, lila `#BAA8FF` para archivos y amarillo `#FFC64A` para audios. Los avatares del directorio también varían según el tipo de conversación, con degradados verdes para la conversación propia, azul turquesa para grupos y violeta para chats individuales. [MediaViewerChrome.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chat/MediaViewerChrome.kt), [ChatInfoScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chatinfo/ChatInfoScreen.kt), [ChatAttachmentSheet.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chat/ChatAttachmentSheet.kt), [ChatDirectoryStyle.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chat/ChatDirectoryStyle.kt), [MessageBubble.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chat/MessageBubble.kt).

## Música y reproductor

La base **Marea** se usa en el reproductor, el panel de efectos, Mi biblioteca, Mis listas y elementos de navegación de Música. Los cuatro colores base cambian con la apariencia de Android. [Color.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/theme/Color.kt), [MusicScreens.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicScreens.kt), [MusicNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicNavigation.kt), [PlayerVisualEffectsSheet.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/PlayerVisualEffectsSheet.kt).

| Rol | Marea oscuro | Marea claro |
| --- | --- | --- |
| Fondo | `#0F2233` | `#EAF1F6` |
| Superficie | `#183149` | `#FFFFFF` |
| Texto principal | `#F3EFE8` | `#10233A` |
| Texto secundario | `#8FA3B5` | `#5D7286` |

| Sección | Colores propios y aplicación |
| --- | --- |
| **Inicio de Música** | En oscuro, fondo `#0B1726`, superficie `#13283C` y borde de navegación `#24415A`. La selección usa verde menta `#8CD6B5` en oscuro y `#28634F` en claro. La tarjeta para continuar escuchando usa degradado `#466779` → `#13283C` → `#07121F` y menta `#8CD6B5` para el botón y la barra de avance. [MusicHomeComponents.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicHomeComponents.kt), [MusicNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicNavigation.kt). |
| **Mis listas y Mi biblioteca** | Usan la base Marea, con acentos de interfaz lila apagado `#8E80BA`, terracota `#D49B85` y verde `#70A896`. [MusicScreens.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicScreens.kt). |
| **Detalle de lista** | En oscuro, fondo `#0C1928`, superficie `#13283C`, borde `#25435E` y durazno `#E9A78A`. En claro, usa fondo y superficie Marea y acento terracota `#8B482D`. El minirreproductor de esta vista usa el durazno `#E9A78A`. [MareaPlaylistScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MareaPlaylistScreen.kt), [MusicNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicNavigation.kt). |
| **Descubrir** | Fondo fijo `#0C0F1D`, controles `#16192E`, filtros `#1E2238`, texto secundario `#9EA3BA` y rosa `#E91E63` en búsqueda, selección y pista activa. Las tarjetas destacadas usan degradados naranja a rosa, azul a celeste, verde a turquesa, azul a cian y violeta. [MusicDiscoverScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicDiscoverScreen.kt). |

### Paletas por canción

El reproductor completo mezcla el color primario y secundario de la pista con el fondo Marea. El primario también se aplica a controles y avance, el terciario al indicador de posición y los cuatro tonos alimentan las animaciones y sus brillos. En modo de letras, la interfaz ajusta el acento para conservar la legibilidad. La barra de audio de Chat comparte el primario y el minirreproductor de Música usa el primario y el terciario fuera del detalle de lista. [MusicPlayerScreen.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicPlayerScreen.kt), [AudioPlayerBar.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/chat/AudioPlayerBar.kt), [MusicNavigation.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/MusicNavigation.kt).

- **Automático variado** es el modo inicial. Elige una familia y después una paleta. Da prioridad a familias y paletas poco recientes y a tonos separados al menos 45° en el círculo cromático. Relaja los filtros si se queda sin opciones.
- **Original** asigna una paleta estable a partir del ID de la canción.
- **Cambiar color** selecciona otro color para la pista actual y activa **Automático variado**. Elegir una muestra predefinida también activa el modo automático para las siguientes pistas.

El catálogo contiene **60 paletas** de cuatro colores en ocho familias (rojo, naranja, dorado, verde, turquesa, azul, morado y rosa). Las seis muestras del panel muestran el primario de sus respectivas paletas. Al elegir una, el reproductor aplica sus cuatro colores. [PlayerPaletteCatalog.kt](../app/src/main/java/com/ronaldcolocho/taskly/audio/PlayerPaletteCatalog.kt), [PlayerColorPolicy.kt](../app/src/main/java/com/ronaldcolocho/taskly/audio/PlayerColorPolicy.kt), [PlayerColorsController.kt](../app/src/main/java/com/ronaldcolocho/taskly/audio/PlayerColorsController.kt), [PlayerColorControls.kt](../app/src/main/java/com/ronaldcolocho/taskly/ui/screen/music/PlayerColorControls.kt).

| Muestra del panel | Color de la muestra |
| --- | --- |
| Duna Dorada | `#F28C28` |
| Océano Profundo | `#2F7FBF` |
| Bosque Noche | `#3E9B6E` |
| Aurora Violeta | `#8E6CD1` |
| Coral Vivo | `#E4616B` |
| Hielo Polar | `#7FC8D9` |

<details>
<summary>Ver las 60 paletas del reproductor</summary>

| Paleta | Primario | Secundario | Terciario | Brillo |
| --- | --- | --- | --- | --- |
| Cian Eléctrico | `#00F5FF` | `#0052D4` | `#4364F7` | `#80FAFF` |
| Glaciar Ártico | `#00D2FF` | `#0A369D` | `#3A86FF` | `#7FE5FF` |
| Marea Caribeña | `#00F0B5` | `#028090` | `#00A896` | `#8AFFE0` |
| Aqua Cristalino | `#2DE2E6` | `#0353A4` | `#0466C8` | `#9CF8FA` |
| Abismo Marino | `#00B4D8` | `#03045E` | `#0077B6` | `#90E0EF` |
| Aurora Menta | `#05FFA1` | `#008F7A` | `#00C9A7` | `#80FFD0` |
| Hielo Polar | `#7FC8D9` | `#1A3840` | `#A2DFEC` | `#C8F0F7` |
| Cobalto Real | `#2563EB` | `#1E3A8A` | `#60A5FA` | `#93C5FD` |
| Azul Ultraneón | `#1D4ED8` | `#4F46E5` | `#818CF8` | `#67E8F9` |
| Océano Profundo | `#2F7FBF` | `#0A2840` | `#58A6E4` | `#8AC8F8` |
| Cielo Ultramar | `#3B82F6` | `#1D2D50` | `#93C5FD` | `#BFDBFE` |
| Ola de Medianoche | `#1E40AF` | `#0B132B` | `#4895EF` | `#60A5FA` |
| Pulso Índigo | `#4338CA` | `#1E1B4B` | `#818CF8` | `#A5B4FC` |
| Azul Cuántico | `#312E81` | `#03071E` | `#4361EE` | `#6366F1` |
| Brisa Egea | `#0284C7` | `#075985` | `#7DD3FC` | `#BAE6FD` |
| Amatista Mística | `#8B5CF6` | `#3B0764` | `#C4B5FD` | `#DDD6FE` |
| Aurora Violeta | `#8E6CD1` | `#2C1A4D` | `#B295EB` | `#D4C2F7` |
| Lavanda Astral | `#A855F7` | `#581C87` | `#D8B4FE` | `#F3E8FF` |
| Púrpura Galáctico | `#9333EA` | `#2E1065` | `#C084FC` | `#E9D5FF` |
| Iris Cibernético | `#6D28D9` | `#1E1B4B` | `#8B5CF6` | `#A78BFA` |
| Noche Aterciopelada | `#581C87` | `#170F28` | `#9333EA` | `#C084FC` |
| Lila Luminoso | `#B185DB` | `#4A154B` | `#DDA0DD` | `#E8D7F1` |
| Cíber Fucsia | `#FF007F` | `#7928CA` | `#FF4D94` | `#FF80BF` |
| Orquídea Eléctrica | `#D946EF` | `#701A75` | `#F472B6` | `#FBCFE8` |
| Flor de Sakura | `#EC4899` | `#831843` | `#FBCFE8` | `#FCE7F3` |
| Chicle Neón | `#F43F5E` | `#881337` | `#FB7185` | `#FECDD3` |
| Rosa Hiperneón | `#FF1493` | `#4A0033` | `#FF69B4` | `#FF85C0` |
| Nebulosa Magenta | `#BE185D` | `#3B0764` | `#F472B6` | `#F9A8D4` |
| Cuarzo Rosa | `#FB7185` | `#4C0519` | `#FDA4AF` | `#FFE4E6` |
| Coral Vivo | `#E4616B` | `#4A1218` | `#F58C94` | `#FBBEC2` |
| Rubí Sangre | `#FF1E56` | `#8B0000` | `#FF647C` | `#FFA3B2` |
| Carmesí Tokio | `#E11D48` | `#4C0519` | `#FB7185` | `#FDA4AF` |
| Lava Volcánica | `#DC2626` | `#450A0A` | `#F87171` | `#FCA5A5` |
| Fuego Escarlata | `#EF4444` | `#7F1D1D` | `#FCA5A5` | `#FECACA` |
| Granate Real | `#881337` | `#38040E` | `#BE123C` | `#FB7185` |
| Cereza Negra | `#9F1239` | `#2A0813` | `#E11D48` | `#FDA4AF` |
| Carmesí Imperial | `#BE123C` | `#4C0519` | `#FB7185` | `#FECDD3` |
| Llama Atómica | `#FF3366` | `#660022` | `#FF6688` | `#FFA3B8` |
| Atardecer Carmesí | `#FF2A6D` | `#FF5E36` | `#FFA726` | `#FF8AA5` |
| Cobre Ígneo | `#F97316` | `#7C2D12` | `#FDBA74` | `#FFEDD5` |
| Llamarada Solar | `#FF6B35` | `#8B1E00` | `#FF9F1C` | `#FFB997` |
| Especias de Bengala | `#EA580C` | `#431407` | `#FB923C` | `#FED7AA` |
| Mandarina Crepúsculo | `#FB923C` | `#7C2D12` | `#FDE047` | `#FEF08A` |
| Ámbar Volcánico | `#C2410C` | `#3A1000` | `#EA580C` | `#FDBA74` |
| Durazno Tropical | `#FF6B6B` | `#802020` | `#FF8E53` | `#FFB4B4` |
| Terracota Zen | `#D9534F` | `#4A1515` | `#F0AD4E` | `#F8D7DA` |
| Oro Solar | `#EAB308` | `#713F12` | `#FDE047` | `#FEF9C3` |
| Oro Celestial | `#FACC15` | `#854D0E` | `#FEF08A` | `#FEFCE8` |
| Duna Dorada | `#F28C28` | `#451A03` | `#FCD34D` | `#FDE68A` |
| Ámbar Silvestre | `#B45309` | `#2E1202` | `#F59E0B` | `#FDE68A` |
| Miel Pura | `#F59E0B` | `#78350F` | `#FBBF24` | `#FEF3C7` |
| Citrino Neón | `#FFE600` | `#665C00` | `#FFF066` | `#FFFF99` |
| Neón Lima | `#CCFF00` | `#15803D` | `#84CC16` | `#E6FF80` |
| Verde Eléctrico | `#A3E635` | `#365314` | `#BEF264` | `#ECFCCB` |
| Té Matcha | `#65A30D` | `#1A2E05` | `#84CC16` | `#BEF264` |
| Chartreuse Vivo | `#84CC16` | `#1E3A0A` | `#A3E635` | `#D9F99D` |
| Aurora Boreal | `#00F260` | `#0575E6` | `#00F5D4` | `#80FFB0` |
| Bosque Noche | `#3E9B6E` | `#0F3320` | `#62BE90` | `#93DCB6` |
| Esmeralda Sublime | `#059669` | `#022C22` | `#6EE7B7` | `#A7F3D0` |
| Selva Tropical | `#16A34A` | `#052E16` | `#4ADE80` | `#BBF7D0` |

</details>


## Tema nativo e icono de Android

El manifiesto aplica `Theme.Taskly`, basado en `Theme.Material3.DayNight.NoActionBar`. Los XML diurno y nocturno declaran el tema de la ventana. Los colores de las pantallas Compose se definen en Kotlin. El icono adaptativo del lanzador usa un fondo verde `#3DDC84` con cuadrícula blanca translúcida y un primer plano WebP. [AndroidManifest.xml](../app/src/main/AndroidManifest.xml), [Tema XML](../app/src/main/res/values/themes.xml), [Tema XML nocturno](../app/src/main/res/values-night/themes.xml), [Icono adaptativo](../app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml), [Fondo del icono](../app/src/main/res/drawable/ic_launcher_background.xml).
