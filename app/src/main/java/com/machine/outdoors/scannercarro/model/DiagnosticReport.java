package com.machine.outdoors.scannercarro.model;

import java.util.ArrayList;
import java.util.List;

/** Resultado de un escaneo de diagnóstico (modos 01 PID 01, 03, 07 y 0A). */
public class DiagnosticReport {

    public static final class Monitor {
        public final String name;
        public final boolean available;
        public final boolean complete;

        public Monitor(String name, boolean available, boolean complete) {
            this.name = name;
            this.available = available;
            this.complete = complete;
        }
    }

    public boolean statusRead = false;   // ¿respondió el PID 0101?
    public boolean milOn = false;        // luz Check Engine
    public int reportedCount = 0;        // cantidad de códigos según la ECU
    public boolean compressionIgnition = false;
    public final List<Monitor> monitors = new ArrayList<>();
    public final List<DtcCode> codes = new ArrayList<>();
    public long timestamp = System.currentTimeMillis();

    public int countOfType(String type) {
        int n = 0;
        for (DtcCode c : codes) if (type.equals(c.getType())) n++;
        return n;
    }

    public int incompleteMonitors() {
        int n = 0;
        for (Monitor m : monitors) if (m.available && !m.complete) n++;
        return n;
    }

    /**
     * Decodifica la respuesta de 4 bytes al PID 0101.
     * A: bit 7 = MIL, bits 0-6 = cantidad de códigos.
     * B: bit 3 = encendido por compresión; bits 0-2 disponibles y 4-6 incompletos (monitores continuos).
     * C/D: monitores no continuos disponibles / incompletos.
     */
    public static DiagnosticReport fromStatus(int a, int b, int c, int d) {
        DiagnosticReport r = new DiagnosticReport();
        r.statusRead = true;
        r.milOn = (a & 0x80) != 0;
        r.reportedCount = a & 0x7F;
        r.compressionIgnition = (b & 0x08) != 0;

        String[] continuous = {"Fallas de encendido", "Sistema de combustible", "Componentes generales"};
        for (int i = 0; i < 3; i++) {
            r.monitors.add(new Monitor(continuous[i], (b & (1 << i)) != 0, (b & (1 << (i + 4))) == 0));
        }
        String[] names = r.compressionIgnition
                ? new String[]{"Catalizador NMHC", "Postratamiento NOx/SCR", null, "Presión de sobrealimentación",
                null, "Sensor de gases de escape", "Filtro de partículas", "EGR / VVT"}
                : new String[]{"Catalizador", "Catalizador calefactado", "Sistema evaporativo (EVAP)",
                "Aire secundario", null, "Sensores de oxígeno", "Calefactor sensores de oxígeno", "EGR / VVT"};
        for (int i = 0; i < 8; i++) {
            if (names[i] == null) continue;
            r.monitors.add(new Monitor(names[i], (c & (1 << i)) != 0, (d & (1 << i)) == 0));
        }
        return r;
    }
}
