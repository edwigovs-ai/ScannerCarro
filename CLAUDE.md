# CLAUDE.md — CarInfo / ScannerCarro

Contexto del proyecto para continuar el trabajo en cualquier PC.

## Reglas de trabajo

- **Responder siempre en español** al usuario, también en los mensajes intermedios.
- **Textos de la app en español.** Mantener la marca **CarInfo** (`logo_carinfo.png`); no copiar la marca "Machine Outdoors" ni "Jeep" que aparece en los diseños de referencia.
- **No hacer commits** salvo que el usuario lo pida.
- **Datos honestos:** la app muestra datos reales del vehículo. Si un dato no existe, se muestra `--` o se marca como estimado, p. ej. "TEMP. ACEITE (EST.)". Nunca inventar valores.
- **Servicios externos** (mapas, búsqueda, rutas): no enviar datos personales del usuario. El User-Agent es genérico: `GeoServices.USER_AGENT`.

## Qué es

App Android (Java) que se conecta a un lector **ELM327 Bluetooth** (OBD2) y muestra un tablero de auto en el celular:
- **Formato:** vertical en celular y horizontal como en los diseños.
- **Diseños de referencia** (en la raíz del repo):
  - `propuesta.jpg`: "Tablero General";
  - `mapa.jpg`: pestaña Mapa.
- **Vehículo del usuario:** Chevrolet Joy (WMI `9BG`, GM Brasil), sin sensor MAF.
- **Pestañas:** INICIO/TABLERO, MAPA, MÚSICA (aún "próximamente"), DIAGNÓSTICO y AJUSTES (diálogo).

## Compilar y probar

- **Proyecto:**
  - paquete `com.machine.outdoors.scannercarro`;
  - compileSdk/targetSdk 34, minSdk 24;
  - AGP 8.2.2, Gradle 8.2, Java 17;
  - viewBinding activo.
- **Requisitos:**
  - JDK 17;
  - Android SDK con `local.properties` apuntando a él (`sdk.dir=...`). Ese archivo no se versiona y en este PC era `e:\AndroidBuildTools\android-sdk`.
- **Pruebas unitarias:** `./gradlew testDebugUnitTest` (41 pruebas en `app/src/test`).
- **APK:** `./gradlew assembleDebug`. Después de compilar, copiar `app/build/outputs/apk/debug/app-debug.apk` a `MachineScanner-OBD2.apk` en la raíz; ese es el APK que usa el usuario.
- **Modo demo sin carro.** Usa un ELM327 emulado: `adb shell am start -n com.machine.outdoors.scannercarro/.ui.MainActivity --ez demo true`. También se activa desde Ajustes → Iniciar modo demostración.
- **Emulador:**
  - **AVD usado:** `ScannerCarro_Pixel7` (Android 14, google_apis x86_64).
  - **Preparar el emulador:**
    - `adb shell pm grant com.machine.outdoors.scannercarro android.permission.ACCESS_FINE_LOCATION`;
    - `adb emu geo fix -74.0721 4.7110 2600` para fijar la posición GPS (Bogotá).
  - **Pantalla negra en las capturas:** `adb shell input keyevent KEYCODE_WAKEUP` y `adb shell svc power stayon true`.
  - **Simular un recorrido:** varios `adb emu geo fix lon lat alt 8 <nudos>` seguidos. El emulador siempre da rumbo 0 y no hace caso a `geo nmea`. La app calcula el rumbo por desplazamiento.
  - **Orientación:** `adb shell settings put system accelerometer_rotation 0` y luego `user_rotation 1` (horizontal) o `0` (vertical).
  - **Al probar con adb:** no enviar `KEYCODE_BACK` ni `ESCAPE` con un diálogo abierto, porque cierran el diálogo o la app. En los campos de texto, tocar primero el campo y enviar `KEYCODE_ENTER`.

### Antivirus que intercepta HTTPS (Avast u otro)

En el PC original, Avast Web/Mail Shield intercepta HTTPS y Java no confía en su certificado:

- **Gradle falla** con `PKIX path building failed`.
  - Solución: crear un truststore con los certificados del JDK más el certificado raíz del antivirus, y pasarlo así: `./gradlew "-Dorg.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 -Djavax.net.ssl.trustStore=<ruta>/truststore.jks -Djavax.net.ssl.trustStorePassword=changeit" testDebugUnitTest assembleDebug`.
  - `-Djavax.net.ssl.trustStoreType=Windows-ROOT` y `JAVA_TOOL_OPTIONS` **no** funcionaron con Gradle.
  - Una vez descargadas las dependencias, también sirve `--offline`.
- **sdkmanager** sí funciona con `SDKMANAGER_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"`.
- **El emulador no carga el mapa** (`Trust anchor for certification path not found`). Esto solo pasa en el PC con ese antivirus; en un celular real carga bien. Para probar en ese caso:
  1. Crear temporalmente `app/src/debug/AndroidManifest.xml` con `networkSecurityConfig`, y un `network_security_config.xml` con `<debug-overrides>` que confíe en `src="user"`.
  2. Copiar el certificado raíz (PEM) con `adb root` a `/data/misc/user/0/cacerts-added/<subject_hash_old>.0`.
  3. **Borrar todo esto antes de compilar el APK final.**
- **Git Bash convierte las rutas** como `/data/...` en argumentos de adb; usar `MSYS_NO_PATHCONV=1`.

## Arquitectura (`app/src/main/java/com/machine/outdoors/scannercarro/`)

### `obd/` — comunicación con el carro
- `ElmLink` (interfaz) y sus implementaciones:
  - `BluetoothElmLink`: socket SPP real. Prueba en orden SPP seguro, SPP inseguro y RFCOMM canal 1 por reflexión, porque las radios Android de carro y los ELM327 clonados suelen rechazar el SPP seguro;
  - `EmulatedElmLink`: carro de demostración, que pasa por el mismo código que uno real.
- `ObdManager`: hilo de lectura.
  - **Arranque:** inicializa el ELM327 (ATZ/ATE0/ATL0/ATS0/ATH0/ATAT1/ATSP0) → detecta los PIDs soportados (`PidSupport`) → lee el VIN (`VinDecoder`, modo 09 02) → ciclo de lectura por niveles.
  - **Ciclo por niveles:**
    - cada ciclo: rpm, velocidad, acelerador, carga, MAF/5E, MAP y 0103;
    - cada 4 ciclos: temperaturas, ajustes de mezcla, 0144 y voltaje;
    - cada 12 ciclos: ambiente, nivel de combustible, aceite y odómetro.
  - **Cola de tareas** `requestDiagnosticScan()` / `requestClearCodes()`: lee 0101, 03, 07 y 0A, o borra con 04, y avisa por `onDiagnosticReport`.
- `FuelModel`: consumo real (Java puro, con pruebas).
  - **Fuente, por prioridad:** PID 5E > MAF 0110 > densidad del aire (MAP + temperatura de admisión, cilindrada y eficiencia volumétrica).
  - **Correcciones:** lambda (0144), ajustes STFT/LTFT, detección de corte de inyección en bajadas y factor de calibración por tanqueos.
- `DtcParser` decodifica las respuestas 43/47/4A (CAN y formato antiguo). `DtcDatabase` tiene unos 120 códigos con descripción en español y severidad.

### `model/` — datos
- `TelemetryData`: una lectura del ciclo.
- `VehicleInfo`: lo que se lee del carro.
- `VehicleProfile`: perfil por VIN guardado en SharedPreferences (`veh_<vin>_`).
  - **Lo indica el usuario:** modelo, cilindrada y tanque.
  - **Calibración por tanqueo lleno a lleno** (`registerFill`).
- `DtcCode`, `DiagnosticReport` (incluye `fromStatus` para los monitores de 0101).

### `map/` — mapa (osmdroid 6.1.20, sin llave de API)
- `MapTiles`:
  - satélite Esri (orden z/y/x) oscurecido con un ColorMatrix;
  - capa de nombres de lugares;
  - calles oscuras de CARTO.
- `GeoServices`: búsqueda con Nominatim (máximo 1 consulta por segundo) y rutas con OSRM (`polyline6`). Si falla, usa una línea recta.
- `RouteInfo`: avance sobre la ruta, distancia restante y detección de salida de la ruta. `PolylineCodec`, `OsrmText` (instrucciones en español). Las tres son puras y tienen pruebas.
- `RangeOverlay`: círculos de alcance seguro (con brillo) y total (punteado). No se dibujan si son más grandes que la pantalla.

### `ui/` — pantallas
- `MainActivity`.
  - **Rotación sin reiniciar la actividad:** `configChanges` en el manifiesto; `onConfigurationChanged` vuelve a inflar el layout y llama a `initViews()`.
  - **Navegación:** `showPage(Page.DASH|MAP|DIAG)`. Atrás vuelve al tablero.
  - **Cálculos del tablero:** promedio, litros restantes, rango y alcance seguro (reserva del 10 % del tanque). Pasa los resultados al mapa con `MapPage.Fuel`.
- `MapPage`: controlador de la pestaña Mapa.
  - **Estado que sobrevive a la rotación:** destino guardado en prefs, ruta, historial de altitud, seguimiento y rumbo arriba.
  - **Ciclo de vida del mapa:** `bind()` / `detach()`. `MapPage.configure()` debe llamarse antes de crear el MapView.
- `DiagPage`: controlador de la pestaña Diagnóstico.
- `BluetoothSetup`: elegir el lector, buscar y emparejar desde la app (la radio del carro solo empareja teléfonos en su menú) y el informe de Ajustes → Diagnóstico de Bluetooth. Ese informe incluye el registro `obd/BtLog`: intentos de socket, respuesta a ATZ/0100 y VIN.
- **Errores de conexión:** si falla una conexión pedida por el usuario, se muestra un diálogo con causas y los botones Reintentar y Diagnóstico. La conexión automática al abrir la app falla en silencio.
- `DashWidgets`: enlaza las tarjetas `item_metric_card` / `item_info_cell` y define los colores verde, ámbar y rojo.

### `view/` — vistas propias
`CircularGaugeView`, `HorizontalBarGaugeView`, `SpeedArcView` y `ElevationChartView`.

## Layouts

- **`activity_main.xml` (vertical y `layout-land`) se GENERA** con `python -X utf8 tools/gen_layouts.py app/src/main/res`.
  - Para cambiar el tablero, editar el script y regenerar; no editar el XML a mano.
  - **Estructura:** encabezado fijo; luego un `FrameLayout` con `scrollDash` (tablero) + `include pageMap` + `include pageDiag`; luego el menú inferior (vertical) o lateral (horizontal).
- **Páginas:**
  - `page_map.xml` / `page_diag.xml`, con versión vertical y `layout-land`;
  - piezas reutilizables: `map_dest_card`, `map_controls`, `map_panel_*`, `item_map_cell`, `item_dtc`.
- **viewBinding** exige que las variantes vertical y horizontal de un mismo layout tengan el mismo id en el elemento raíz, o ninguno.
- **Tamaños de los controles del mapa:** `values/dimens.xml` y `values-land/dimens.xml`.
- **Colores** `dash_*`: `values/colors.xml`.

## Detalles que ya costaron tiempo

- **osmdroid:**
  - `Marker.setRotation` gira en sentido antihorario: usar `setRotation(-rumbo)` con `setFlat(true)`. Para rumbo arriba: `setMapOrientation(-rumbo)`.
  - `ScaleBarOverlay.setCentred(false)` también activa la alineación a la derecha; luego llamar a `setAlignRight(false)`.
  - Escala de mosaicos: `setTilesScaledToDpi(false)` + `setTilesScaleFactor(densidad*0.75)`.
- **Scripts de Python con tildes:** guardarlos en un archivo y ejecutarlos con `python -X utf8`. Con heredoc por stdin falla la codificación.
- **OBD2 sin respuesta:** si la ECU no informa un PID, se muestra `--` o "(EST.)"; el valor anterior no se arrastra como si fuera nuevo.

## Ideas pendientes / siguientes pasos

- **Pruebas en el carro:** con el lector ELM327 real y el Chevrolet Joy (VIN, consumo, códigos, borrado).
- **Pestaña MÚSICA.**
- **Proveedores para publicar la app:** para uso intensivo, mapas con cuenta propia (MapTiler, Mapbox, Stadia) y OSRM propio.
- **Pendientes de recomendaciones anteriores:**
  - registro de viajes;
  - alertas de temperatura y voltaje;
  - servicio en primer plano para leer con la pantalla apagada.
