# Auditoría integral de Taskly para Android

Fecha: 27 de noviembre de 2026, America/El_Salvador. Proyecto: `TasklyApp`.

## A. Resumen ejecutivo

La aplicación permite acceder a sus módulos principales y reproducir música con letra sincronizada. La auditoría encontró errores reproducibles de consistencia en Tareas, trabajo de archivos en el hilo principal al completar descargas, falta del permiso de vibración para alarmas y resultados de contactos ocultos por el teclado. Se aplicaron cambios acotados y se repitieron pruebas de regresión en el teléfono. La APK final está instalada conservando la sesión y los datos.

La evaluación de rendimiento distingue la APK debug de una compilación release local. Antes de las correcciones, los arranques en frío fueron 1.990–2.104 ms en debug y 447–521 ms en release. Esta diferencia corresponde al tipo de compilación; no demuestra una aceleración producida por los cambios. En navegación release se observaron 56 fotogramas con jank de 843 renderizados (6,64 %). Sigue habiendo margen de mejora y no se certifica una experiencia constante de 60/120 FPS.

Persisten riesgos de producción: comunicación HTTP del conversor, manejo incompleto de errores en otros módulos, operaciones sin paginación, persistencia de descargas y concentración de escrituras en grupos de chat. La capacidad para miles de usuarios no se ha demostrado con una prueba de carga de producción.

### Entorno y protección de datos

- Dispositivo físico: HONOR, modelo Android `LGN-NX3`, Android 16/API 36, resolución 720 × 1610. Pantalla con modos 60/90/120 Hz; modo observado: 120 Hz.
- Aplicación: `com.ronaldcolocho.taskly`, versión 1.0/código 1, `minSdk=26`, `targetSdk=35`, `compileSdk=35`.
- Base Git: `01bc371`, rama `main`, con numerosos cambios locales anteriores. Se conservó una referencia inicial y no se hizo commit, push ni despliegue de servicios.
- La cuenta iniciada se utilizó para navegación y reproducción. No se cerró sesión ni se cambiaron credenciales, perfiles, tareas, recordatorios, mensajes o archivos personales.
- Las escrituras funcionales de prueba utilizaron aplicaciones Firebase **con nombre propio**, proyectos `demo-*` y emuladores locales. Los archivos del ensayo de descargas se crearon en rutas temporales exclusivas y se retiraron.
- Se probaron preferencias reversibles mediante una prueba que conserva y restaura sus valores originales. La navegación puede actualizar presencia y la reproducción su historial local, como parte del funcionamiento normal de la app.
- Se instalaron APK locales con `install -r`, conservando datos y firma de desarrollo. La release local se firmó para este ensayo con la clave debug existente; no es una publicación ni un paquete firmado para distribución de producción.
- Batería inicial: 14 %, sin carga. Posteriormente se conectó alimentación USB. Estas condiciones y el calentamiento/JIT pueden afectar las comparaciones.

## B. Errores y riesgos detectados

Los estados «corregido» se reservan a cambios que tienen repetición satisfactoria. «Pendiente» identifica código confirmado o una hipótesis cuyo escenario completo aún necesita validación.

### QA-01. Tareas aparentan cambios que el repositorio rechaza

- **Gravedad:** alta. **Módulo:** Tareas.
- **Reproducción:** cargar una tarea en un repositorio de memoria que devuelve `Result.failure`; moverla, editarla o eliminarla. La versión anterior dejaba el nuevo estado/título o retiraba la tarea de la vista aunque la operación fallara. Tres aserciones fallaron en el Android físico.
- **Causa:** `TasksViewModel` modificaba `_uiState` directamente y descartaba el `Result` de las escrituras, sin aviso ni reconciliación fiable.
- **Solución aplicada:** usar los snapshots del repositorio como fuente de datos; Firestore ya entrega cambios locales y su reversión. Se manejan los fallos de crear, mover, editar, eliminar, restaurar y limpiar. La pantalla muestra un snackbar. Solo se ofrece deshacer después de una eliminación confirmada.
- **Estado:** corregido y repetido. La prueba visual también verifica el mensaje de error. Evidencia: `tasks-reliability-before.txt`, `download-before-tasks-after.txt`.
- **Límite:** los rechazos se inyectaron en un repositorio aislado. No se revocaron permisos ni se alteraron documentos reales para provocarlos.

### QA-02. Tres consultas independientes para construir un único tablero

- **Gravedad:** media. **Módulo:** Tareas.
- **Reproducción:** contar llamadas del repositorio al construir el ViewModel. Antes se abrían tres flujos por estado; la prueba que exige una fuente consistente fallaba. Los tres snapshots podían llegar en momentos diferentes durante un movimiento.
- **Causa:** combinación de consultas TODO/DOING/DONE y cálculo posterior sobre su concatenación.
- **Solución aplicada:** una sola observación de todas las tareas y filtrado de la pestaña seleccionada. Se mantiene orden, progreso y contadores. El estado inicial utiliza la pantalla de carga existente.
- **Estado:** corregido y repetido. Suscripciones del ViewModel: **3 → 1**; es una reducción estructural del 66,7 %, no una medición equivalente de ahorro total de facturación ni de FPS. El test verifica también mover un snapshot a Completas y su progreso.

### QA-03. Copia y extracción multimedia desde el hilo principal

- **Gravedad:** alta. **Módulo:** finalización de descargas del conversor.
- **Reproducción:** descargar un WAV local de 1.048.576 bytes de datos, entregar su evento a `DownloadCompleteReceiver` y registrar el hilo de la ruta de archivos. La versión anterior falló con `Download file-copy path ran on the main thread`.
- **Causa:** consulta a DownloadManager, comprobación/copia de archivos y `MediaMetadataRetriever` dentro de `onReceive`. Solo el guardado final del historial se lanzaba en I/O y el receiver ya había retornado.
- **Solución aplicada:** `goAsync()` y una corrutina en `Dispatchers.IO` que comprende el procesamiento y el registro del historial; cierre del resultado en `finally`. Liberación de `MediaMetadataRetriever` también en `finally`.
- **Estado:** corregido y repetido con el archivo de prueba, verificando hilo y tamaño de la copia. Evidencia: `download-thread-before.txt`, `download-after-chat-sync.txt`.
- **Límite:** no se midió una mejora global de arranque/FPS por este cambio ni se reprodujo un ANR. Un receiver asíncrono sigue teniendo un tiempo de ejecución limitado; trabajos largos requieren una tarea persistente apropiada. [Documentación de Android](https://developer.android.com/reference/kotlin/android/content/BroadcastReceiver).

### QA-04. El registro pendiente de una descarga se consume demasiado pronto

- **Gravedad:** alta. **Módulo:** `DownloadTracker` y `DownloadCompleteReceiver`.
- **Pasos pendientes de ensayo:** interrupción después de leer el registro pendiente y antes de guardar el historial; repetir un evento o entregar un ID cuyo archivo aún no esté disponible.
- **Causa confirmada en código:** `getAndRemove` elimina metadatos antes de consultar/validar el resultado y de persistir el historial. `DownloadHistoryRepositoryImpl` usa `apply()` y descarta excepciones al serializar. Mover el trabajo fuera de Main no resuelve por sí solo estos casos.
- **Recomendación:** lectura sin consumo, identificador idempotente por descarga, confirmación persistente y retiro del pendiente al final; reconciliación de archivos/DownloadManager al arrancar.
- **Estado:** pendiente; no se mató el proceso en ese punto exacto. No se afirma pérdida real de descargas del usuario.

### QA-05. Servicio propio del conversor por HTTP

- **Gravedad:** alta. **Módulo:** Conversor.
- **Reproducción técnica:** inspeccionar `ConverterViewModel.API_BASE_URL` y las peticiones `/v1/conversions`; la base es `http://3.19.79.99:8000`. El manifiesto permite tráfico HTTP para toda la app.
- **Causa:** servicio configurado sin TLS y permiso global `usesCleartextTraffic=true`. Un intermediario podría leer o alterar el intercambio de conversión. No se interceptó tráfico ni se observaron credenciales enviadas por esta ruta.
- **Recomendación:** habilitar y verificar HTTPS en el servicio, después cambiar el cliente y limitar las excepciones de tráfico claro. No sustituir la URL a ciegas por HTTPS.
- **Estado:** pendiente; requiere coordinación y validación del servidor. La búsqueda de YouTube sí devolvió resultados reales; no se certificó la conversión completa ni la infraestructura de ese servicio.
- **Sondeo disponible:** `GET /health` respondió HTTP 200, `{"status":"ok"}`, en 0,187 s desde el equipo de desarrollo. Es una muestra de disponibilidad, no una medición desde Android, un ensayo de conversión ni una prueba de capacidad. Evidencia: `converter-health.json` y `converter-health-timing.txt`.

### QA-06. Detección de Internet y señalización de desconexión incompletas

- **Gravedad:** media. **Módulo:** red/navegación/chat.
- **Pasos que deben validarse:** Wi-Fi conectado sin salida a Internet, portal cautivo y pérdida de una red mientras otra sigue disponible.
- **Causa confirmada en código:** `NetworkRepositoryImpl` considera `INTERNET` suficiente y escucha múltiples redes; `onLost` emite `false` sin comprobar la red predeterminada. `OfflineBanner` se oculta a los dos segundos aunque continúe la desconexión.
- **Recomendación:** observar la red predeterminada y sus capacidades, distinguir validación/transición/error del servicio, mantener un indicador útil de desconexión. `INTERNET` expresa configuración y `VALIDATED` una comprobación del sistema, sin garantizar cada endpoint. [API de Android](https://developer.android.com/reference/android/net/NetworkCapabilities).
- **Estado:** pendiente. Los intentos iniciales por comandos fueron rechazados por el fabricante y su evidencia se descartó como prueba offline.

### QA-07. Vacío, error y alcance del resumen de Inicio

- **Gravedad:** media. **Módulo:** Inicio.
- **Reproducción de código:** errores de tareas, conversaciones y recordatorios se convierten en `emptyList()`; los de perfil en `null`. El estado exitoso no conserva el error original. Los avisos con más de 24 horas de atraso se filtran y el contador de conversaciones sin leer se deriva solo de las cinco recientes.
- **Causa:** valores de sustitución y límites del resumen presentados sin distinguir datos incompletos.
- **Recomendación:** conservar datos previos, informar qué bloque no se actualizó y definir explícitamente el alcance del contador y de los vencidos.
- **Estado:** pendiente; no se forzaron estos fallos sobre los datos de la cuenta. La exclusión de vencidos podría ser una decisión de producto y debe revisarse antes de cambiarla.

### QA-08. Errores silenciosos en Guardados y Copia y pega

- **Gravedad:** media. **Módulos:** Guardados y bloc.
- **Reproducción de código:** los listeners descartan errores sin propagarlos; `SavedViewModel` no revisa el resultado de fijar/eliminar. Al fallar permisos o una consulta puede mostrarse contenido viejo/vacío sin explicación.
- **Recomendación:** estado de actualización/error que preserve la caché, resultados explícitos de acciones y reintento controlado.
- **Estado:** pendiente de reproducción con datos aislados. La carga normal de ambas secciones se recorrió en el dispositivo; no se eliminaron elementos reales para probar fallos.

### QA-09. Agenda local global y costo de reprogramación

- **Gravedad:** alta para aislamiento entre cuentas; media para rendimiento.
- **Módulo:** Recordatorios.
- **Causa confirmada en código:** `ReminderScheduleStore` utiliza una única preferencia sin UID. `scheduleAlarms` hace un reemplazo de la agenda y cada `scheduleReminder` vuelve a ejecutar `upsert`, lectura/serialización y `commit()` de la lista. El trabajo de persistencia puede crecer aproximadamente de forma cuadrática con el número de recordatorios.
- **Pasos pendientes:** cambiar de cuenta con agenda pendiente y medir lotes de 100/1.000 entradas en un contexto aislado. No se cerró la sesión actual para reproducirlo.
- **Recomendación:** namespace y ciclo de vida por UID, una escritura por lote y separar planificación de alarmas de persistencia. Conservar la recuperación tras reinicio.
- **Estado:** pendiente. No se midió una latencia concreta para esos volúmenes ni se atribuyó a este componente el jank de navegación.

### QA-10. Volumen de datos, almacenamiento y trabajo retenido

- **Gravedad:** media. **Módulos:** Guardados, tareas, bloc, biblioteca y playlists.
- **Causa confirmada en código:** varias colecciones se observan completas; filtros/ordenamientos se hacen sobre todo el resultado. Coil tiene límites (256 MiB en disco y 15 % de memoria), y el streaming de audio tiene otra caché LRU de 256 MiB. El almacén multimedia permanente y sus mapas de rutas no presentan una política equivalente de tamaño/expulsión. Hay ViewModels con colecciones iniciadas en su propio scope que pueden seguir activas al conservar destinos de navegación.
- **Recomendación:** paginar historiales y listas grandes; distinguir una descarga elegida por el usuario de caché prescindible; limitar caché y coordinar suscriptores con visibilidad. No borrar automáticamente música descargada para ocultar el crecimiento.
- **Estado:** pendiente. No se demostró una fuga de memoria ni se llenó el almacenamiento del teléfono.

### QA-11. Contención y multiplicación de escrituras en grupos

- **Gravedad:** alta para crecimiento con grupos activos grandes. **Módulo:** Chat.
- **Causa confirmada en código:** `sendMessage` actualiza el mismo documento de conversación y su mapa `unread`; genera índices por participante y desarchiva estados de destinatarios. En un grupo de N participantes, la ruta básica hace aproximadamente `2N+1` escrituras de documentos por mensaje, sin contar hilos, reintentos u otras rutas. Hay un primer bloque de 200 participantes y continuación posterior.
- **Recomendación:** medir grupos de distinto tamaño y concurrencia; desacoplar fan-out/índices en un servicio confiable con cola y reconciliación; valorar cursores por miembro y resúmenes menos disputados. Mantener la autorización de cada operación.
- **Estado:** pendiente de carga. La sincronización funcional de dos clientes pasó; no representa miles de clientes simultáneos. Firebase no ofrece un único límite universal de rendimiento por documento aplicable a todas las cargas. [Buenas prácticas](https://firebase.google.com/docs/firestore/best-practices).

### QA-12. Validación y empaquetado para producción incompletos

- **Gravedad:** media. **Módulos:** build, backup, proveedores y observabilidad.
- **Evidencia:** release con `isMinifyEnabled=false`; reglas de backup/extracción basadas en plantillas sin exclusiones; subidas mediante preset del cliente cuya configuración remota no se inspeccionó. No se auditó IAM ni la política real del proveedor ni una base de producción con gran volumen.
- **Recomendación:** validar R8 y perfil de arranque con reglas de conservación, definir datos respaldables y revisar límites/autorización de subidas en el servidor. Medir crashes, ANR, percentiles de latencia y errores de proveedor en una beta controlada.
- **Estado:** pendiente. La antigüedad de una dependencia por sí sola no se marcó como vulnerabilidad y no se hicieron actualizaciones masivas.

### QA-13. La alarma no puede activar el vibrador

- **Gravedad:** media. **Módulo:** alarma de recordatorios.
- **Reproducción:** invocar `Vibrator.vibrate` desde la instrumentación con el UID real de Taskly. Android devolvió `SecurityException: ... android.permission.VIBRATE`. Evidencia: `vibration-before.txt`.
- **Causa:** la actividad utiliza vibración pero el manifiesto no declara el permiso normal `VIBRATE`. El `runCatching` de la actividad oculta el fallo; no se afirma que ese camino provoque un crash de la app.
- **Cambio aplicado:** declarar `VIBRATE`. No requiere un diálogo de permiso en tiempo de ejecución.
- **Estado:** corregido y reensayado en el HONOR con la APK final. `ReminderVibrationDeviceTest` pasó tanto la llamada al vibrador como el cierre de una alarma sintética con Atrás y liberación de retroalimentación.

### QA-14. Errores que bloqueaban lint

- **Gravedad:** media. **Módulos:** reproducción, manifiesto y alarma.
- **Reproducción:** ejecutar `:app:lintDebug`. Resultado previo: **52 errores, 114 advertencias y 3 sugerencias**.
- **Causa:** 47 usos de API inestable de Media3 sin aceptación explícita, tres advertencias elevadas a error por el permiso de vibración, una declaración de cámara sin característica opcional y una ruta de Atrás que omitía la llamada a la superclase.
- **Cambios aplicados:** aceptación localizada de `UnstableApi` en tres declaraciones, cámara marcada opcional, permiso de vibración y delegación de Atrás tras detener sonido/vibración. No se desactivó lint globalmente ni se actualizaron dependencias.
- **Estado:** errores de lint corregidos y comprobados: **0 errores, 114 advertencias y 3 sugerencias**. El cierre de la alarma también pasó en dispositivo. Las advertencias de versiones no se trataron como prueba automática de vulnerabilidades.

### QA-15. Resultados de contactos ocultos al buscar con el teclado abierto

- **Gravedad:** media. **Módulo:** Nuevo chat.
- **Reproducción:** buscar un username conocido con el teclado SwiftKey abierto en el teléfono de 720 × 1610. Había un resultado, pero la tarjeta de crear grupo ocupaba el espacio disponible y solo quedaba visible el encabezado de resultados. La prueba instrumentada agotaba la espera del contacto.
- **Causa:** el directorio conservaba la tarjeta de crear grupo durante una consulta; además, la acción Buscar del teclado no retiraba el foco.
- **Cambio aplicado:** mostrar esa tarjeta cuando no hay consulta y retirar el foco con la acción Buscar. Se mantiene la creación de grupos en la vista inicial.
- **Estado:** corregido. El mismo recorrido instrumentado pasó después del cambio: búsqueda exacta, conversaciones y grupos con miembros opcionales. Evidencia: `resumed-username-failure.png`, `resumed-complete-device-tests.txt` y `resumed-final-device-tests.txt`.

## C. Rendimiento y mediciones

### Arranque y navegación de referencia, antes de las correcciones

| Muestra | Resultado | Qué mide |
|---|---:|---|
| Debug, tres arranques fríos | 2.104 / 2.081 / 1.990 ms; mediana 2.081 ms | `am force-stop` + `am start -W`, primera pantalla; sin vaciar datos ni caché del SO |
| Release local, tres arranques fríos | 464 / 521 / 447 ms; mediana 464 ms | Mismo dispositivo y código anterior a las correcciones, firma local de ensayo |
| Retorno a actividad existente, debug | `WaitTime` 110 / 57 / 46 ms | ActivityManager reportó `TotalTime=0`, `LaunchState=UNKNOWN`; no es tiempo hasta datos cargados ni un verdadero arranque warm |
| Navegación debug | 92 / 760 frames con jank: 12,11 %; p50 9 ms, p90 27 ms, p95 101 ms, p99 250 ms | Cuatro recorridos por las cinco pestañas, `dumpsys gfxinfo`, con Perfetto activo |
| Navegación release | 56 / 843 frames con jank: 6,64 %; p50 9 ms, p90 12 ms, p95 38 ms, p99 113 ms | Mismo patrón de 20 selecciones; no comparación de corrección de código |
| GPU release, navegación | p50 5 ms, p90 7 ms | Contador HWUI; no FPS de extremo a extremo |
| RAM PSS release, Inicio | 154.187 KiB (150,6 MiB) | Snapshot; RSS 289.524 KiB |
| RAM PSS release, reproductor | 184.979 KiB (180,6 MiB) | Snapshot tras buscar, iniciar audio y abrir reproductor; RSS 350.032 KiB |
| CPU snapshot durante sesión de música | 14 %: 11 % usuario + 3,3 % kernel | Promedio de la ventana de `dumpsys cpuinfo`, no consumo constante de esa pantalla |
| Servicio del conversor, desde el PC | HTTP 200 en 187 ms | Un `GET /health`; no latencia de conversión ni carga concurrente |

La comparación debug/release no sustituye un benchmark controlado ni un antes/después de las correcciones. Android recomienda medir rendimiento en una compilación cercana a producción. [Guía oficial](https://developer.android.com/topic/performance/measuring-performance).

### Trazas y causa del jank

Se conservaron dos trazas Perfetto de aproximadamente 45 segundos. En debug, los principales tramos acumulados del hilo de UI incluyen recomposición, medición/layout y dibujo. Hubo tramos `Recomposer:recompose` de hasta 78,9 ms, `AndroidOwner:measureAndLayout` de hasta 113,4 ms y dibujo de hasta 134,6 ms. Son secciones que pueden anidarse: **no deben sumarse como tiempos exclusivos**.

La traza debug atribuye 9,06 segundos de CPU al hilo principal, 2,26 a RenderThread y 0,315 a FirestoreWorker; la release, 4,781, 2,523 y 0,293 segundos respectivamente. Son ventanas instrumentadas, no un ranking definitivo de consumo durante todo el uso. No hay evidencia para culpar a la red de todos los saltos ni para identificar una única función como causa de todo el jank restante.

FrameTimeline distingue retrasos de la app, fotogramas descartados y `Buffer Stuffing`; este último no se equipara automáticamente a una congelación de la aplicación. Sus recuentos no se mezclan con el denominador de HWUI. El procesador advirtió 46 claves de meminfo desconocidas; por eso las cifras de RAM se toman de `dumpsys meminfo`. No aparecieron otros errores de importación en la consulta conservada.

**No se publica un FPS promedio inferido de percentiles o del número de frames dividido por una sesión con pausas.** A 120 Hz hay unos 8,33 ms por intervalo; a 60 Hz, 16,67 ms. El p95 y los fallos de plazo muestran que aún no se mantiene ese presupuesto en todas las transiciones.

### Mejoras verificadas por las correcciones

| Cambio | Antes | Después | Alcance de la prueba |
|---|---|---|---|
| Escritura rechazada en Tareas | La vista conservaba un cambio no guardado | Conserva los datos del snapshot y muestra el fallo | Repositorio de memoria y pantalla real en Android |
| Fuente del tablero | Tres flujos por estado | Un flujo consistente | Conteo de suscripciones y snapshot de transición |
| Finalización de descarga | Ruta de copia ejecutada desde Main | Procesamiento en I/O y copia con tamaño verificado | WAV local de aproximadamente 1 MiB |
| Búsqueda de contactos | Resultado oculto por tarjeta y teclado | Resultado accesible durante la consulta | Mismo recorrido de Nuevo chat antes/después en el teléfono |
| Escritura de Tareas sin red | Validación pendiente | Cambio local pendiente y posterior sincronización; rechazo remoto revierte el título y avisa | Firestore real del SDK contra proyecto demo aislado, dos pruebas |

La prueba de hilo se añadió porque StrictMode, por sí solo, no detectó de forma fiable toda la ruta ensayada en este dispositivo. No se presenta su primer pase como prueba suficiente de ausencia de I/O.

### Sesión controlada de diez minutos durante la reanudación

Se ejecutaron **60 selecciones de pestaña en 600,8 segundos**, en diez ciclos por Inicio, Tareas, Chat, Avisos, Perfil y regreso a Inicio. Cada ciclo incluye una selección de Inicio cuando ya está activo; no equivale a 60 transiciones distintas. El script comprobó el foco antes de cada toque y tomó once muestras de memoria.

| Medición | Resultado |
|---|---:|
| Proceso | Mismo PID en las once muestras; ningún reinicio observado |
| Actividades | Una en todas las muestras |
| PSS inicial | 137.708 KiB (134,5 MiB) |
| PSS tras el primer ciclo | 155.934 KiB (152,3 MiB) |
| PSS final | 126.062 KiB (123,1 MiB) |
| Rango PSS | 125.444–155.934 KiB |
| Fotogramas con jank | 135 / 2.434: **5,55 %** |
| Percentiles de fotograma | p50 8 ms; p90 12 ms; p95 27 ms; p99 85 ms |
| CPU en ventanas tardías de `dumpsys cpuinfo` del PID medido | 0,5 %, con pausas entre recorridos |
| CPU en tres muestras `top` durante una pausa | 0–1 %; no representa el pico de navegación |
| Estado térmico reportado al cierre | 0, sin override |

No se observó crecimiento sostenido de PSS ni acumulación de actividades en esta ventana; diez minutos no descartan todas las fugas. Los primeros dumps de CPU correspondían a ventanas anteriores y otro PID, por lo que se excluyeron de la cifra de esta sesión. El logcat entregado por este HONOR contenía bloques `HKS/HKE` sin líneas de aplicación legibles: no se utiliza para certificar ausencia de excepciones o ANR.

La sesión midió la release de auditoría con SHA-256 `8B7C5BAB360CB0A640FD2F5ECF6B357D038D714D76A4153F7F75D95989BF0E17`, conservada como `Taskly-soak-snapshot-2234.apk`. Durante el ensayo otra tarea modificó `MareaPlaylistScreen.kt`; ese cambio se conservó y se incluyó en una compilación posterior. La sesión no entró en esa pantalla de playlist. La APK final posterior tiene su propio hash y repetición de regresiones, pero no otra sesión completa de diez minutos. El patrón, calentamiento y pausas difieren de la referencia de veinte selecciones; **5,55 % frente a 6,64 % no demuestra una mejora causada por los cambios** ni garantiza 60 FPS.

## D. Animaciones y experiencia visual

Se recorrieron las cinco pestañas principales, Nuevo chat, búsqueda global, editor de recordatorios, perfil, configuración, guardados, bloc, conversor, navegación musical, reproductor, letra y cola. En música se verificó avance real de posición y estado `PLAYING` de MediaSession, carga de carátula, cambio a letra sincronizada, apertura/cierre de cola y pausa.

Las transiciones de navegación presentan jank cuantificado. No se cambiaron duraciones, se eliminaron efectos ni se simplificó la identidad visual para mejorar artificialmente el resultado. La corrección de descarga elimina una fuente concreta de trabajo en Main; no se afirma que haya resuelto el jank general.

Queda por medir cada efecto gráfico por separado y repetir navegación/scroll con una release optimizada, dispositivo estabilizado y sin interacción manual concurrente. El listener de sensores de Marea v2 se libera al salir de composición, pero su comportamiento al pasar a segundo plano merece un ensayo específico; no se demostró una fuga por este mecanismo.

## E. Cambios realizados y validación

### Código de aplicación

| Archivo | Cambio y motivo |
|---|---|
| `ui/screen/tasks/TasksViewModel.kt` | Fuente única de snapshots; retiro de actualizaciones paralelas de UI; resultados de escritura y estado de error; deshacer solo tras confirmación |
| `ui/screen/tasks/TasksScreen.kt` | Mostrar errores mediante el snackbar existente, conservando el diseño |
| `data/receiver/DownloadCompleteReceiver.kt` | Procesamiento completo en I/O, `goAsync`/`finish` y liberación garantizada del extractor de metadatos |
| `audio/AudioMediaItems.kt`, `audio/MusicStreamDataSource.kt`, `audio/AudioPlaybackService.kt` | Aceptación localizada de las APIs de Media3 ya utilizadas; sin cambiar su lógica |
| `ui/screen/reminders/ReminderAlarmActivity.kt` | Detener retroalimentación y delegar Atrás a la superclase |
| `ui/screen/chat/NewChatScreen.kt` | Liberar espacio para los resultados durante una búsqueda y cerrar el teclado mediante su acción Buscar |

Las rutas de la tabla son relativas a `app/src/main/java/com/ronaldcolocho/taskly/`. Se revisaron ViewModels, casos de uso, repositorios y consumidores antes de cambiar estos componentes. No se modificó el contrato de `ITaskRepository`, los documentos Firestore ni el formato del historial de descargas.

En `app/src/main/AndroidManifest.xml` se declaró `VIBRATE` y la cámara como característica opcional.

### Pruebas y documentación

- Nuevos `TasksReliabilityDeviceTest` y `DownloadReceiverDeviceTest`: regresiones de fallos y ejecución de archivos fuera de Main, con datos aislados.
- Nuevo `ReminderVibrationDeviceTest`: permiso/API de vibración y cierre de una alarma sintética con Atrás.
- Nuevo `TasksOfflineDeviceTest`: desactivar únicamente la conexión de una instancia Firestore de prueba, comprobar caché y escrituras pendientes, reconectar y validar sincronización o rollback por reglas. No altera la conectividad del teléfono ni la instancia Firebase de la cuenta real.
- El fixture de descarga entrega el WAV en bloques de 16 KiB con pausas de 100 ms, aproximadamente 160 KiB/s. Verifica la copia y ejecución fuera de Main; no simula latencia o pérdida de paquetes de todos los proveedores.
- Los tests existentes `NewChatDeviceTest`, `ProfileRepositoryDeviceTest` y `RemindersDeviceTest` aceptan `emulatorHost` para utilizar el dispositivo físico mediante `adb reverse`. Se guardó copia de su contenido previo.
- Este informe. El estado Git inicial y los cambios anteriores se conservan en la carpeta local de evidencia.
- Se detectó que el receptor del sistema también recibía el evento de la descarga sintética: quedaron tres WAV de ensayo y dos registros de historial. Se respaldó el historial, se identificaron nombres, título, MIME y tamaño exactos del fixture, y se retiraron exclusivamente esos archivos/registros. La comprobación final no encontró archivos `audit-download-*`; no había entradas personales en ese historial. Evidencia: `fixture-cleanup-result.json`. El test ahora evita el receptor del manifiesto durante su descarga aislada y restaura su estado en `finally`; comprueba antes que no existan descargas personales activas.

### Resultados de verificación

- Unitarios JVM ejecutados: **119 casos declarados, 114 pasados, 5 omitidos**, sin fallos. Los omitidos corresponden a pruebas live de proveedores que no se habilitaron; no se cuentan como pasadas.
- Reglas de chat: **91 comprobaciones pasadas**, incluyendo autorizaciones, rollback y compatibilidad de grupos. Se comprobó igualdad de las reglas locales de Android y web.
- Reglas de usernames: formato, reservas atómicas, reclamaciones concurrentes, rename y perfiles anteriores: **pasadas**.
- Tareas: **5 pruebas pasadas**, con regresión de las operaciones rechazadas, fuente única y aviso visual.
- Descarga corregida, ahora con transferencia lenta controlada, y sincronización de chat entre clientes: **2 pruebas pasadas**.
- Perfil/configuración: **4 pruebas pasadas** de repositorio, editor/recorte y preferencias restauradas.
- Nuevo chat: **1 prueba completa pasada** después de reproducir y corregir la búsqueda oculta por teclado. Los primeros fallos se conservan como evidencia del antes/después.
- Firestore sin red y reconexión: **2 pruebas pasadas**, con escritura pendiente en caché y sincronización o rollback según reglas. Vibración y cierre de alarma: **2 pruebas pasadas**.
- Recordatorios pasó el recorrido completo. Las repeticiones previas detectaron inestabilidad del toque de confirmación del selector nativo; el test ahora usa el diálogo explícito, ejecuta la acción del botón y comprueba que la hora siga activada entre pasos. Pasó dentro del grupo final y en una repetición independiente posterior. No se modificó la lógica de Recordatorios para resolver una inestabilidad de automatización.
- Una repetición conjunta se interrumpió porque otra instalación reemplazó el paquete. `ApplicationExitInfo` registró `PACKAGE UPDATED` y `installPackageLI`; no se cuenta como crash de producto ni como éxito. El usuario detuvo las instalaciones concurrentes y se restauró la release de ensayo.
- **Repetición final en la APK actual: 12 de 12 pruebas pasadas**, más el recorrido de Recordatorios repetido por separado. Sumando las cinco pruebas anteriores de perfil, configuración y sincronización, hay **17 casos Android distintos satisfactorios**; las repeticiones no se suman como nuevos casos.
- **Validación local final:** `assembleDebug`, `assembleDebugAndroidTest`, `assembleRelease`, `testDebugUnitTest` y `lintDebug`: **correctos**. La revisión completa de lint pasó de 52 a **0 errores**, conservando 114 advertencias y 3 sugerencias. Se volvió a compilar y revisar lint después de reforzar la limpieza del fixture de descarga.
- `git diff --check` de los archivos de aplicación modificados en esta auditoría: correcto. Los demás cambios anteriores se conservaron y no se atribuyen a este trabajo.

### Matriz de cobertura y límites funcionales

| Área | Evidencia ejecutada | Lo que no quedó completado |
|---|---|---|
| Inicio y navegación principal | Pantallas reales, arranques, 20 selecciones por muestra de rendimiento | Tiempo hasta cada bloque remoto y todos los caminos repetidos |
| Tareas | Lista real vacía; 5 regresiones con modelo/datos aislados y 2 con Firestore offline/reconexión | CRUD de tareas reales, intencionadamente evitado |
| Lista/búsqueda de chat | Recorrido real y flujo instrumentado aislado de directorio, búsqueda exacta, conversaciones, grupos, miembros y filtros | Búsqueda con gran historial y todas las combinaciones de media |
| Repositorio de chat | Dos clientes de prueba; concurrencia de conversación, lectura, edición, historial, borrado e hilos | Carga masiva y equivalencia visual completa de esos flujos |
| Perfil | Vista real y 3 pruebas de repositorio/editor/recorte con datos de prueba | Cambiar perfil/foto de la cuenta real, intencionadamente evitado |
| Configuración | Pantalla real y test de preferencias con restauración | Todas las combinaciones de permisos del fabricante |
| Recordatorios | Lista/editor reales, recorrido aislado con imagen y fallo de subida, edición, posponer, completar, restaurar y eliminar; vibración y Atrás sintéticos pasados | Alarma programada real disparada por el SO y todas las restricciones del fabricante |
| Guardados y bloc | Carga real y revisión de filtros, estados y persistencia | Cambios de elementos reales y fallos forzados de escritura |
| Conversor/descargas | Búsqueda real, health del servicio y WAV sintético de aproximadamente 1 MiB a velocidad limitada | Conversión completa, archivos muy grandes, reanudación tras matar proceso |
| Música | Búsqueda, audio real, MediaSession, carátula, letra sincronizada, cola y pausa | Todos los efectos, traducciones/modelos, bibliotecas grandes y combinaciones completas de controles |
| Ciclo de vida/red | Arranque frío, rotación horizontal y restauración, segundo plano/retorno con mismo PID, Firestore offline aislado, descarga lenta local y sesión de diez minutos | Pérdida de red del teléfono y banner de reconexión; todas las pantallas en ambas orientaciones; sesiones de mayor duración |

No se ejecutó la suite musical que concede permisos/app-ops y escribe preferencias/estado de reproducción sin aislar completamente la cuenta. Los resultados reales de reproducción descritos corresponden al recorrido manual por ADB.

## F. Recomendaciones por prioridad

| Plazo | Acción concreta | Criterio de aceptación |
|---|---|---|
| Inmediato | Completar pérdida de conectividad del teléfono con transporte de control independiente | Evidencia del banner, caché y recuperación de todos los módulos sin perder ADB |
| Inmediato | Migrar el servicio del conversor a HTTPS | Certificado válido, descarga completa verificada y excepciones HTTP acotadas |
| Inmediato | Validar finalización idempotente de descargas y errores de Guardados | Reintento sin pérdida/duplicación, proceso interrumpido y permiso denegado en entorno aislado |
| Corto plazo | Paginación de historiales y listas; estados de error sin borrar caché | Pruebas con miles de registros, número de lecturas acotado y reintento visible |
| Corto plazo | Benchmark release por ruta, scroll y efecto, con perfil de arranque | Arranques y percentiles repetibles; jank medido por escenario, no solo una cifra agregada |
| Corto plazo | Aislar agenda por UID y reducir escrituras por lote | Cambio de cuenta y reinicio sin alarmas cruzadas; persistencia por lote medida |
| Mediano plazo | Fan-out de chat e índices en servicio confiable con cola | Concurrencia y tamaño de grupo ensayados, reintentos idempotentes y consistencia recuperable |
| Mediano plazo | Política explícita de caché, backup y supervisión de fallos | Límites conocidos, descargas elegidas conservadas y métricas accionables |
| Largo plazo | Pruebas continuas de regresión y capacidad con presupuestos por módulo | Umbrales acordados de crash/ANR/jank/latencia y alarma ante regresiones |

## G. Evaluación de escalabilidad

Compose + ViewModel + casos de uso + repositorios + Hilt + Flow constituyen una base utilizable. Los listeners suelen retirarse con `awaitClose`; ya existen paginación de conversaciones/mensajes, límites de concurrencia de descargas, caché de imágenes, estados de progreso y pruebas de reglas. No se justifica sustituir toda la arquitectura para resolver los fallos encontrados.

El crecimiento exige separar cantidad de usuarios de volumen por usuario y actividad simultánea por grupo. Mil usuarios con listas pequeñas no tienen el mismo patrón que un grupo con cientos de participantes enviando mensajes al mismo documento de conversación. La duplicación de índices por participante y los listados completos amplifican carga y almacenamiento.

Como estimación del código, una presencia cada 30 segundos produciría alrededor de **120.000 escrituras de heartbeat por hora con 1.000 usuarios simultáneamente activos**, sin contar entradas/salidas. No es una medición de tráfico de producción ni una estimación monetaria. Se recomienda medir necesidad/frecuencia, evitar listeners invisibles y usar mecanismos de presencia y sincronización adecuados al servicio elegido.

El conversor también consulta el estado de trabajos con pausas de dos segundos y hasta 150 intentos. Con 1.000 trabajos activos, un patrón de una consulta cada dos segundos supondría unas 500 consultas de estado por segundo, más las demás operaciones. Es una proyección del cliente; faltan métricas del servidor para validar su capacidad o diseñar backoff, caché o notificaciones de estado.

La ruta propuesta es incremental: conservar el cliente actual, acotar consultas, asegurar el backend de conversión, trasladar fan-out costoso fuera del cliente y añadir telemetría/pruebas de carga graduales. Firebase recomienda caracterizar la contención con la carga real; no puede darse un máximo de usuarios basándose solo en estos ensayos. [Escalado de lecturas y escrituras](https://firebase.google.com/docs/firestore/understand-reads-writes-scale).

## H. Resultado final, límites y evidencia

Se corrigieron la consistencia de Tareas, el trabajo de finalización de descarga en Main, el permiso de vibración y la visibilidad de resultados de contactos; también se redujeron las suscripciones de Tareas y se resolvieron los errores de lint. Las correcciones se distribuyen mediante una APK actualizada y no requieren desplegar reglas ni cambiar datos o credenciales de la cuenta. Los riesgos identificados como pendientes conservan su estado: esta auditoría no equivale a haber corregido todos los hallazgos.

También se corrigió la búsqueda de contactos con teclado abierto, se validaron el permiso de vibración y el cierre de la alarma, y se resolvieron los errores de lint. La compilación final, el manifiesto empaquetado y las regresiones de estos cambios se comprobaron en el teléfono.

### APK final e instalación verificada

APK final de ensayo: `app/build/reports/audit-2026-11-27/Taskly-audit-2026-11-27.apk`, 93.020.430 bytes (88,7 MiB).

SHA-256: `78D94D2031FB29F302D93E9CE12649B907132783BDF0EEF7FF3D9407D9E26F5D`.

La firma se verificó con `apksigner`, y `aapt` confirmó el permiso `VIBRATE` y cámara opcional. Se recuperó ADB inalámbrico y **esta APK final se instaló correctamente** mediante `install --no-incremental --no-streaming -r`. `dumpsys package` confirmó la variante sin `DEBUGGABLE`; la cuenta permaneció iniciada. Es una release de ensayo con el certificado debug existente, sin publicación.

La compilación final conserva también el cambio concurrente de `MareaPlaylistScreen.kt`; ese cambio no se atribuye a la auditoría. Los 264 archivos de producción registrados no variaron durante la compilación. El SHA-256 de `base.apk` en el teléfono coincide con el archivo entregado. La prueba final dio `OK (12 tests)` y Recordatorios volvió a dar `OK (1 test)`.

El transporte recuperado sigue siendo ADB inalámbrico; el cable aporta alimentación y Windows no ofrece ADB por USB. Por eso se mantuvo encendido Wi-Fi: queda pendiente comprobar pérdida completa de Internet y el banner del teléfono. Se ensayaron por separado la desconexión de Firestore en una instancia aislada, su reconexión/rollback y una descarga local lenta. La orientación original `lock 0` se restauró tras la captura horizontal; el retorno desde segundo plano conservó PID y ActivityManager reportó `LaunchState=HOT`, `TotalTime=129 ms`, sin representar tiempo de todos los datos remotos.

La auditoría **no acredita todavía un lanzamiento para miles de usuarios ni animaciones impecables en todos los dispositivos**. Faltan prueba de carga, validación de infraestructura/proveedores, desconexión completa del teléfono, sesiones más largas y pruebas completas de todos los efectos. Login/logout, cambio de credenciales, eliminación de datos personales y reinicio del teléfono no se ejecutaron sobre la cuenta real para respetar las restricciones.

### Ubicación de evidencia

Carpeta local: `app/build/reports/audit-2026-11-27/`.

| Evidencia | Contenido |
|---|---|
| `initial-git-status.txt`, `preexisting.patch` | Referencia previa a los cambios de esta auditoría |
| `cold-*.txt`, `warm-*.txt`, `baseline-release-cold-*.txt` | Salida original de ActivityManager |
| `baseline-*-navigation-gfxinfo.txt`, `*-meminfo.txt`, `*-cpuinfo.txt`, `*-thermalservice.txt` | Contadores y snapshots del Android |
| `baseline-debug-navigation.perfetto-trace`, `baseline-release-navigation.perfetto-trace` | Trazas locales para inspección y consultas SQL |
| `*-frame-analysis.txt`, `baseline-debug-main-slices.txt`, `trace-health.txt` | Resultados del procesador de trazas |
| `tasks-reliability-before.txt`, `download-thread-before.txt`, `download-after-chat-sync.txt` | Reproducción y repetición de correcciones |
| `functional-device-tests.txt`, `chat-rules-test.txt`, `profile-rules-test.txt`, `unit-tests.log` | Ejecuciones y fallos conservados, sin convertir omisiones en éxitos |
| `final-validation.log`, `final-fixture-lint.log`, `final-unit-lint.log`, `lint-before.xml` | Verificación local final, fallos iniciales del linter y repetición tras las correcciones |
| `vibration-before.txt`, `functional-retry.txt` | Fallo real de permiso e intento interrumpido por pérdida de ADB |
| `fixture-cleanup-result.json`, `final-apk-badging.txt` | Retiro de fixtures y manifiesto efectivo del APK final |
| `resumed-search-fix-build.log`, `resumed-final-checks.log`, `resumed-picker-lint.log`, `resumed-current-workspace-build.log` | Compilación y comprobaciones durante la reanudación |
| `resumed-final-device-tests.txt`, `resumed-reminder-diagnostic.txt`, `resumed-final-regressions.txt` | Pasos individuales satisfactorios, fallo de selector conservado y ejecución interrumpida por instalación concurrente |
| `resumed-restored-release-install.txt`, `resumed-regression-exit-info.txt` | Restauración de la release y evidencia de sustitución del paquete durante la prueba |
| `resumed-background-return*`, `resumed-landscape*`, `resumed-original-rotation.txt` | Segundo plano, retorno y orientación restaurada |
| `resumed-soak-*` | Muestras por minuto, navegación, memoria, CPU y contadores de la sesión controlada |
| `resumed-final-confirmed-tests.txt`, `resumed-reminder-confirmed-repeat.txt` | Las doce regresiones finales satisfactorias y repetición independiente de Recordatorios |
| `resumed-final-installed-sha256.txt`, `resumed-current-source-snapshot.json`, `final-validation-summary.json` | Identidad de la APK instalada, huellas del código y resumen consolidado |
| `resumed-temporary-cleanup.txt` | Retiro de temporales enumerados y apagado exclusivo de los emuladores de auditoría |
| `*.png`, `*.xml` | Capturas de pantallas y jerarquías; un dump que no alcanzó idle no se considera evidencia válida |
| `network-before*/` | Intentos de escenario de red que fueron rechazados: no constituyen pruebas offline válidas |

Las capturas y dumps pueden contener contenido privado de la cuenta. Permanecen como evidencia local dentro de `app/build`; no se adjuntan al informe publicable ni se han subido a servicios externos.
