package com.machine.outdoors.scannercarro.obd;

import com.machine.outdoors.scannercarro.model.DtcCode;

import java.util.HashMap;
import java.util.Map;

/**
 * Descripciones en español de los códigos genéricos más comunes (SAE J2012).
 * Los códigos con segundo dígito 1 (P1xxx, etc.) son propios de cada fabricante.
 */
public final class DtcDatabase {

    private static final Map<String, String[]> DB = new HashMap<>(); // código -> {descripción, severidad}
    private static final String HIGH = "ALTA", MED = "MEDIA", LOW = "BAJA";

    static {
        // Distribución variable / árbol de levas
        add("P0010", "Actuador de posición del árbol de levas A (admisión, banco 1): circuito", MED);
        add("P0011", "Árbol de levas A (admisión, banco 1): sincronización demasiado adelantada", MED);
        add("P0012", "Árbol de levas A (admisión, banco 1): sincronización demasiado atrasada", MED);
        add("P0016", "Correlación cigüeñal / árbol de levas (banco 1, sensor A)", HIGH);
        // Calefactores de sensores de oxígeno
        add("P0030", "Calefactor del sensor de oxígeno (banco 1, sensor 1): circuito", LOW);
        add("P0031", "Calefactor del sensor de oxígeno (banco 1, sensor 1): señal baja", LOW);
        add("P0032", "Calefactor del sensor de oxígeno (banco 1, sensor 1): señal alta", LOW);
        add("P0036", "Calefactor del sensor de oxígeno (banco 1, sensor 2): circuito", LOW);
        add("P0037", "Calefactor del sensor de oxígeno (banco 1, sensor 2): señal baja", LOW);
        add("P0038", "Calefactor del sensor de oxígeno (banco 1, sensor 2): señal alta", LOW);
        // Medición de aire y temperaturas
        add("P0100", "Sensor de flujo de aire (MAF): circuito", MED);
        add("P0101", "Sensor de flujo de aire (MAF): rango / rendimiento", MED);
        add("P0102", "Sensor de flujo de aire (MAF): señal baja", MED);
        add("P0103", "Sensor de flujo de aire (MAF): señal alta", MED);
        add("P0105", "Sensor de presión absoluta del múltiple (MAP): circuito", MED);
        add("P0106", "Sensor MAP / presión barométrica: rango / rendimiento", MED);
        add("P0107", "Sensor MAP / presión barométrica: señal baja", MED);
        add("P0108", "Sensor MAP / presión barométrica: señal alta", MED);
        add("P0110", "Sensor de temperatura del aire de admisión: circuito", LOW);
        add("P0112", "Sensor de temperatura del aire de admisión: señal baja", LOW);
        add("P0113", "Sensor de temperatura del aire de admisión: señal alta", LOW);
        add("P0115", "Sensor de temperatura del refrigerante: circuito", MED);
        add("P0116", "Sensor de temperatura del refrigerante: rango / rendimiento", MED);
        add("P0117", "Sensor de temperatura del refrigerante: señal baja", MED);
        add("P0118", "Sensor de temperatura del refrigerante: señal alta", MED);
        add("P0120", "Sensor de posición del acelerador (TPS) A: circuito", HIGH);
        add("P0121", "Sensor de posición del acelerador (TPS) A: rango / rendimiento", HIGH);
        add("P0122", "Sensor de posición del acelerador (TPS) A: señal baja", HIGH);
        add("P0123", "Sensor de posición del acelerador (TPS) A: señal alta", HIGH);
        add("P0125", "Temperatura de refrigerante insuficiente para control en lazo cerrado", LOW);
        add("P0128", "Termostato: temperatura del refrigerante por debajo de la de regulación", LOW);
        // Sensores de oxígeno
        add("P0130", "Sensor de oxígeno (banco 1, sensor 1): circuito", MED);
        add("P0131", "Sensor de oxígeno (banco 1, sensor 1): voltaje bajo", MED);
        add("P0132", "Sensor de oxígeno (banco 1, sensor 1): voltaje alto", MED);
        add("P0133", "Sensor de oxígeno (banco 1, sensor 1): respuesta lenta", MED);
        add("P0134", "Sensor de oxígeno (banco 1, sensor 1): sin actividad", MED);
        add("P0135", "Calefactor del sensor de oxígeno (banco 1, sensor 1): circuito", LOW);
        add("P0136", "Sensor de oxígeno (banco 1, sensor 2): circuito", LOW);
        add("P0137", "Sensor de oxígeno (banco 1, sensor 2): voltaje bajo", LOW);
        add("P0138", "Sensor de oxígeno (banco 1, sensor 2): voltaje alto", LOW);
        add("P0140", "Sensor de oxígeno (banco 1, sensor 2): sin actividad", LOW);
        add("P0141", "Calefactor del sensor de oxígeno (banco 1, sensor 2): circuito", LOW);
        // Mezcla
        add("P0170", "Ajuste de combustible (banco 1): fuera de rango", MED);
        add("P0171", "Mezcla demasiado pobre (banco 1)", MED);
        add("P0172", "Mezcla demasiado rica (banco 1)", MED);
        add("P0174", "Mezcla demasiado pobre (banco 2)", MED);
        add("P0175", "Mezcla demasiado rica (banco 2)", MED);
        // Inyectores y bomba
        add("P0200", "Circuito de inyectores", HIGH);
        add("P0201", "Inyector cilindro 1: circuito", HIGH);
        add("P0202", "Inyector cilindro 2: circuito", HIGH);
        add("P0203", "Inyector cilindro 3: circuito", HIGH);
        add("P0204", "Inyector cilindro 4: circuito", HIGH);
        add("P0217", "Sobrecalentamiento del motor", HIGH);
        add("P0219", "Exceso de revoluciones del motor", MED);
        add("P0230", "Relé de la bomba de combustible: circuito primario", HIGH);
        // Fallas de encendido
        add("P0300", "Falla de encendido aleatoria / en varios cilindros", HIGH);
        add("P0301", "Falla de encendido en el cilindro 1", HIGH);
        add("P0302", "Falla de encendido en el cilindro 2", HIGH);
        add("P0303", "Falla de encendido en el cilindro 3", HIGH);
        add("P0304", "Falla de encendido en el cilindro 4", HIGH);
        add("P0305", "Falla de encendido en el cilindro 5", HIGH);
        add("P0306", "Falla de encendido en el cilindro 6", HIGH);
        add("P0325", "Sensor de detonación 1 (banco 1): circuito", MED);
        add("P0327", "Sensor de detonación 1 (banco 1): señal baja", MED);
        add("P0328", "Sensor de detonación 1 (banco 1): señal alta", MED);
        add("P0335", "Sensor de posición del cigüeñal (CKP) A: circuito", HIGH);
        add("P0336", "Sensor de posición del cigüeñal (CKP) A: rango / rendimiento", HIGH);
        add("P0340", "Sensor de posición del árbol de levas (CMP) A: circuito", MED);
        add("P0341", "Sensor de posición del árbol de levas (CMP) A: rango / rendimiento", MED);
        add("P0351", "Bobina de encendido A: circuito primario / secundario", HIGH);
        add("P0352", "Bobina de encendido B: circuito primario / secundario", HIGH);
        add("P0353", "Bobina de encendido C: circuito primario / secundario", HIGH);
        add("P0354", "Bobina de encendido D: circuito primario / secundario", HIGH);
        // Emisiones
        add("P0400", "Recirculación de gases de escape (EGR): flujo", MED);
        add("P0401", "Recirculación de gases de escape (EGR): flujo insuficiente", MED);
        add("P0402", "Recirculación de gases de escape (EGR): flujo excesivo", MED);
        add("P0403", "Recirculación de gases de escape (EGR): circuito", MED);
        add("P0420", "Eficiencia del catalizador por debajo del umbral (banco 1)", MED);
        add("P0430", "Eficiencia del catalizador por debajo del umbral (banco 2)", MED);
        add("P0440", "Sistema evaporativo (EVAP): falla", LOW);
        add("P0441", "Sistema evaporativo (EVAP): flujo de purga incorrecto", LOW);
        add("P0442", "Sistema evaporativo (EVAP): fuga pequeña detectada", LOW);
        add("P0443", "Válvula de purga del sistema evaporativo: circuito", LOW);
        add("P0446", "Control de ventilación del sistema evaporativo: circuito", LOW);
        add("P0455", "Sistema evaporativo (EVAP): fuga grande detectada (revise la tapa del tanque)", LOW);
        add("P0456", "Sistema evaporativo (EVAP): fuga muy pequeña detectada", LOW);
        add("P0461", "Sensor de nivel de combustible: rango / rendimiento", LOW);
        add("P0462", "Sensor de nivel de combustible: señal baja", LOW);
        add("P0463", "Sensor de nivel de combustible: señal alta", LOW);
        add("P0480", "Ventilador de enfriamiento 1: circuito de control", HIGH);
        // Velocidad, ralentí y voltaje
        add("P0500", "Sensor de velocidad del vehículo (VSS)", MED);
        add("P0505", "Sistema de control de ralentí", MED);
        add("P0506", "Ralentí más bajo de lo esperado", LOW);
        add("P0507", "Ralentí más alto de lo esperado", LOW);
        add("P0520", "Sensor / interruptor de presión de aceite: circuito", HIGH);
        add("P0521", "Sensor / interruptor de presión de aceite: rango / rendimiento", HIGH);
        add("P0560", "Voltaje del sistema", MED);
        add("P0562", "Voltaje del sistema bajo", MED);
        add("P0563", "Voltaje del sistema alto", MED);
        // Computadora y salidas
        add("P0600", "Enlace de comunicación serial de la computadora", HIGH);
        add("P0601", "Computadora: error de memoria (checksum)", HIGH);
        add("P0602", "Computadora: error de programación", HIGH);
        add("P0606", "Procesador de la computadora del motor", HIGH);
        add("P0620", "Alternador: circuito de control", MED);
        add("P0650", "Luz indicadora de falla (MIL): circuito", LOW);
        // Transmisión
        add("P0700", "Sistema de control de la transmisión (consulte la computadora de la transmisión)", MED);
        add("P0715", "Sensor de velocidad de entrada / turbina: circuito", MED);
        add("P0720", "Sensor de velocidad de salida: circuito", MED);
        add("P0740", "Embrague del convertidor de par: circuito", MED);
        // Red de comunicación
        add("U0001", "Bus de comunicación CAN de alta velocidad", HIGH);
        add("U0100", "Comunicación perdida con la computadora del motor (ECM/PCM)", HIGH);
        add("U0101", "Comunicación perdida con la computadora de la transmisión (TCM)", HIGH);
        add("U0121", "Comunicación perdida con el módulo de frenos ABS", HIGH);
        add("U0140", "Comunicación perdida con el módulo de carrocería (BCM)", MED);
        add("U0155", "Comunicación perdida con el tablero de instrumentos", MED);
    }

    private static void add(String code, String desc, String severity) {
        DB.put(code, new String[]{desc, severity});
    }

    private DtcDatabase() {}

    public static DtcCode lookup(String code, String type) {
        String[] e = DB.get(code);
        if (e != null) return new DtcCode(code, e[0], e[1], type);
        return new DtcCode(code, genericDescription(code), MED, type);
    }

    static String genericDescription(String code) {
        if (code.length() < 5) return "Código desconocido";
        String system;
        switch (code.charAt(0)) {
            case 'P': system = "Tren motriz"; break;
            case 'C': system = "Chasis"; break;
            case 'B': system = "Carrocería"; break;
            default: system = "Red de comunicación"; break;
        }
        if (code.charAt(1) == '1' || code.charAt(1) == '3') {
            return system + ": código específico del fabricante (consulte el manual del vehículo)";
        }
        if (code.charAt(1) == '2' && code.charAt(0) == 'P') {
            return "Tren motriz: código genérico SAE (P2xxx) sin descripción local";
        }
        if (code.charAt(0) == 'P') {
            switch (code.charAt(2)) {
                case '1': case '2': return "Tren motriz: medición de combustible y aire";
                case '3': return "Tren motriz: sistema de encendido o fallas de encendido";
                case '4': return "Tren motriz: controles auxiliares de emisiones";
                case '5': return "Tren motriz: velocidad del vehículo, ralentí y entradas auxiliares";
                case '6': return "Tren motriz: computadora y salidas auxiliares";
                case '7': case '8': case '9': return "Tren motriz: transmisión";
                default: return "Tren motriz: control de combustible, aire o emisiones";
            }
        }
        return system + ": código genérico sin descripción local";
    }
}
