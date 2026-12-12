# CarInfo – Escáner OBD2 (ELM327) 🚙💨

Aplicación nativa Android (Java) que muestra un "Tablero General" con la telemetría de cualquier vehículo
con OBD2 a través de un adaptador ELM327 Bluetooth. Funciona en vertical y horizontal.

---

## 🔎 Identificación del vehículo (leída del carro)

Al conectar, la app:

1. **Detecta qué PIDs soporta la ECU** (`0100`, `0120`, `0140`…) y solo consulta esos, para refrescar más rápido.
2. **Lee el VIN** (modo 09, PID 02) y lo decodifica sin conexión:
   - marca y país por el WMI (3 primeros caracteres), p. ej. `9BG` → Chevrolet (Brasil);
   - año modelo por el carácter 10.
3. Lee el **tipo de combustible** (`0151`), el % de **etanol** (`0152`) y la **norma OBD** (`011C`) si existen.

OBD2 **no expone** el modelo comercial, la cilindrada ni el tamaño del tanque. La app los pide una vez y los
guarda en un **perfil por VIN** (Ajustes → Perfil del vehículo). Así se pueden usar varios carros.

## ⛽ Consumo de combustible

El caudal (L/h) se calcula con la mejor fuente que tenga la ECU:

| Prioridad | Fuente | PIDs |
|---|---|---|
| 1 | Caudal medido por la ECU | `015E` |
| 2 | Sensor de flujo de aire MAF | `0110` |
| 3 | Speed-density (presión del múltiple + temperatura de admisión, ley de gases ideales) | `010B`, `010F`, `010C` + cilindrada |

Sobre el aire se aplican la estequiometría del combustible, la **lambda comandada** (`0144`), los
**ajustes de combustible STFT/LTFT** (`0106`/`0107`) y la detección de **corte de inyección** en
desaceleración (`0103` = lazo abierto con carga baja → 0 L/h).

**Calibración con tanqueos:** en Ajustes → *Registrar tanqueo* se escriben los litros que marcó el surtidor.
Entre dos tanqueos llenos, la app compara litros reales vs. calculados y ajusta un factor de corrección
(que absorbe la eficiencia volumétrica real del motor, la mezcla de etanol, etc.). El promedio y la
autonomía salen de la distancia y el combustible acumulados desde el último tanqueo lleno.

- Instantáneo: km/L en movimiento, L/h detenido, "0.0 L/h · CORTE" en bajadas con motor.
- Autonomía = litros restantes (nivel `012F` × tanque) × promedio real. Sin datos, se muestra `--`.

## 🌡️ Otros datos

- Temperaturas de refrigerante (`0105`), aceite (`015C`; si la ECU no lo tiene se muestra **"(EST.)"**) y ambiente (`0146`).
- Odómetro: de la ECU (`01A6`) si existe; si no, se ingresa una vez y se suma con la velocidad.
- Coordenadas y altitud del GPS del celular.

## 🛠️ Diagnóstico (pestaña DIAGNÓSTICO)

- Luz Check Engine (MIL) y cantidad de códigos desde `0101`.
- Códigos **confirmados** (modo `03`), **pendientes** (`07`) y **permanentes** (`0A`), con descripción en español y severidad
  (base propia de ~120 códigos genéricos; los `P1xxx` se marcan como específicos del fabricante).
- **Borrar códigos** (modo `04`) con confirmación: apaga la MIL y reinicia los monitores. Los permanentes no se borran
  (la ECU los quita al verificar la reparación).
- Monitores de emisiones (readiness): listos, incompletos o no aplica.

## 🗺️ Mapa (pestaña MAPA)

- Satélite oscurecido (Esri World Imagery) con nombres de lugares, o calles en modo oscuro (CARTO / OpenStreetMap).
- Búsqueda de destino (Nominatim / OpenStreetMap) o **mantener presionado** el mapa; el destino se recuerda.
- Ruta real por carretera (OSRM) con distancia, tiempo, ETA e indicaciones; se recalcula si te sales de la ruta.
  Sin conexión al ruteador se muestra una línea recta punteada.
- Círculos de **alcance seguro** (deja 10 % del tanque de reserva) y alcance total, a partir del combustible y el
  consumo real. El radio es en línea recta (alcance ÷ 1.25 por las curvas de la vía).
- Velocidad (OBD2 o GPS), consumo promedio, perfil de elevación del recorrido, posición GPS y aviso de si alcanza el combustible.
- Brújula (norte arriba / rumbo arriba), zoom, centrar y seguir, cambio de capa.
- Servicios públicos gratuitos sin llave de API, con límites de uso: para publicar la app o usarla de forma intensiva
  conviene un proveedor con cuenta propia (p. ej. MapTiler, Mapbox, Stadia) y un servidor OSRM propio.

## 🧪 Modo demostración y pruebas

- **Modo demo** (Ajustes → Iniciar modo demostración, o `adb shell am start -n com.machine.outdoors.scannercarro/.ui.MainActivity --ez demo true`):
  usa un ELM327 **emulado** (`EmulatedElmLink`) que responde como un carro 1.4 L con sensor MAP, así que pasa
  por el mismo código de lectura, VIN y cálculo de consumo que un carro real.
  El carro emulado tiene códigos de ejemplo (P0420, P0171, P0300) que se pueden leer y borrar.
- Pruebas unitarias: `./gradlew testDebugUnitTest` (consumo, VIN, PIDs soportados, calibración, códigos DTC,
  monitores, geometría de rutas y decodificación de polilíneas).

## 📦 APK

- [MachineScanner-OBD2.apk](MachineScanner-OBD2.apk) (compilación debug).
