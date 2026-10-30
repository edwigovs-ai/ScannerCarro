# Machine Outdoors - Chevrolet Joy 2023 OBD2 Scanner 🚙💨

Aplicación nativa para **Android Studio** calibrada específicamente para el **Chevrolet Joy 2023 (Motor 1.4L SPE/4 8V Manual)**, adaptada para teléfonos móviles en orientación vertical y horizontal con rotación fluida y telemetría OBD2 continua sin desconexiones.

---

## 🚗 Parámetros Técnicos Calibrados (Chevrolet Joy 2023)

1. **Motor SPE/4 1.4L 8V (1,389 cc SOHC)**:
   - Cilindrada del motor configurada: **1.389 Litros**.
   - Eficiencia volumétrica promedio: **80%**.
   - Cálculo de consumo físico instantáneo y promedio en `km/L` basado en Speed-Density (MAP `010B`, RPM `010C`, acelerador `0111` y velocidad `010D`).

2. **Tanque de Combustible (54 Litros)**:
   - Capacidad del tanque del Chevrolet Joy: **54 Litros**.
   - El porcentaje de combustible remanente leído desde la ECU (PID `012F`) se convierte en litros reales exactos.
   - **Autonomía y Rango Restante**: Se calcula dinámicamente:
     $$\text{Rango (km)} = \text{Litros Restantes en el Tanque} \times \text{Consumo Promedio Real (km/L)}$$

3. **Caja Manual de 5 Velocidades**:
   - Relaciones de marcha y diferencial calibradas para la caja de cambios del Chevrolet Joy:
     - 1ª: Relación corta para arranque (~3.73)
     - 2ª: (~1.96)
     - 3ª: (~1.32)
     - 4ª: (~0.95)
     - 5ª: Marcha de crucero (~0.76)

4. **Panel de las 3 Temperaturas Simultáneas**:
   - **Refrigerante**: PID `0105` (°C) con barra C-H en cian neón.
   - **Aceite de Motor**: PID `015C` con derivación térmica real por carga y refrigerante en barra ámbar.
   - **Ambiente**: PID `0146` (°C) en barra verde neón.

5. **Odómetro**:
   - Calibrado inicialmente en **36,000 km** (ajustable en cualquier momento tocando la tarjeta).

---

## 📦 Archivo APK Generado

- **APK listo para instalar**: [MachineScanner-OBD2.apk](file:///e:/Proyectos%20Android/ScannerCarro/MachineScanner-OBD2.apk) *(5.8 MB, recién compilado)*
