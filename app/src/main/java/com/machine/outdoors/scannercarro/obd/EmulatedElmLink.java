package com.machine.outdoors.scannercarro.obd;

import java.util.Locale;

/**
 * ELM327 emulado para el modo demostración: responde como un carro con motor de inyección
 * de 1.4 L con sensor MAP (sin MAF), igual que muchos modelos latinoamericanos. Así el modo
 * demo pasa por el MISMO código de lectura, decodificación y cálculo que un carro real.
 * Recorre un ciclo de manejo: ralentí, aceleración, crucero, bajada con corte de inyección.
 */
public final class EmulatedElmLink implements ElmLink {

    /** VIN de demostración (estructura válida, número de serie ficticio). */
    public static final String DEMO_VIN = "9BGKL69T0PB100001";

    private static final int[] SUPPORTED = {
            0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0E, 0x0F, 0x11, 0x13, 0x15,
            0x1C, 0x1F, 0x20, 0x21, 0x2F, 0x33, 0x40, 0x42, 0x46, 0x51
    };
    private static final double DISPLACEMENT_L = 1.389;
    private static final double TRUE_VE = 0.88;
    private static final double[] GEAR_RPM_PER_KMH = {0, 105, 62, 42, 31, 25};

    // Códigos de falla de demostración (se borran con el modo 04)
    private boolean codesCleared = false;

    private final long start = System.currentTimeMillis();
    private double fuelPct = 45.0;
    private long lastMs = start;

    // Estado del motor calculado en cada consulta
    private double speed, rpm, map, throttleAbs, load, coolant;
    private int fuelStatus;

    @Override
    public String exchange(String command, int timeoutMs) throws Exception {
        Thread.sleep(25); // latencia típica de un adaptador
        String cmd = command.trim().toUpperCase(Locale.US);
        if (cmd.equals("ATZ")) return "ELM327 v1.5";
        if (cmd.equals("ATRV")) return String.format(Locale.US, "%.1fV", 13.8 + 0.15 * Math.sin(t() / 7));
        if (cmd.startsWith("AT")) return "OK";
        if (cmd.equals("0902")) return vinResponse();
        if (cmd.equals("03")) return codesCleared ? "4300" : "4302042001" + "71";
        if (cmd.equals("07")) return codesCleared ? "4700" : "47010300";
        if (cmd.equals("0A")) return "4A010420"; // los permanentes no se borran con el modo 04
        if (cmd.equals("04")) {
            codesCleared = true;
            return "44";
        }
        if (cmd.length() != 4 || !cmd.startsWith("01")) return "NO DATA";

        int pid = Integer.parseInt(cmd.substring(2), 16);
        if (pid % 0x20 == 0) {
            String mask = supportMask(pid);
            return mask == null ? "NO DATA" : String.format("41%02X%s", pid, mask);
        }
        if (!isSupported(pid)) return "NO DATA";
        update();
        switch (pid) {
            // MIL + cantidad | monitores continuos | no continuos disponibles | no continuos incompletos
            case 0x01: return codesCleared ? "4101000765" + "65" : "4101820765" + "00";
            case 0x03: return String.format("4103%02X00", fuelStatus);
            case 0x04: return one(pid, load * 255 / 100);
            case 0x05: return one(pid, coolant + 40);
            case 0x06: return one(pid, 128 + (-1.2 + 1.5 * Math.sin(t() / 3)) * 128 / 100);
            case 0x07: return one(pid, 128 + 2.3 * 128 / 100);
            case 0x0B: return one(pid, map);
            case 0x0C: return two(pid, rpm * 4);
            case 0x0D: return one(pid, speed);
            case 0x0E: return one(pid, (12 + 128) * 2);
            case 0x0F: return one(pid, 30 + 40);
            case 0x11: return one(pid, throttleAbs * 255 / 100);
            case 0x13: return one(pid, 0x03);
            case 0x15: return two(pid, 0x5AFF);
            case 0x1C: return one(pid, 0x06); // EOBD
            case 0x1F: return two(pid, t());
            case 0x21: return two(pid, 0);
            case 0x2F: return one(pid, fuelPct * 255 / 100);
            case 0x33: return one(pid, 75);
            case 0x42: return two(pid, 13900);
            case 0x46: return one(pid, 22 + 0.6 * Math.sin(t() / 40) + 40);
            case 0x51: return one(pid, 0x01); // gasolina
            default: return "NO DATA";
        }
    }

    private double t() {
        return (System.currentTimeMillis() - start) / 1000.0;
    }

    /** Ciclo de manejo de 70 s. */
    private void update() {
        double t = t() % 70.0;
        coolant = Math.min(90, 72 + t() * 0.5);
        if (t < 5) {                // ralentí
            speed = 0; throttleAbs = 14; map = 32;
        } else if (t < 20) {        // aceleración
            speed = (t - 5) / 15 * 80; throttleAbs = 48; map = 78;
        } else if (t < 45) {        // crucero
            speed = 80 + 3 * Math.sin(t / 3); throttleAbs = 24; map = 46;
        } else if (t < 58) {        // bajada con motor (corte de inyección)
            speed = 80 - (t - 45) / 13 * 55; throttleAbs = 12; map = 20;
        } else {                    // frenando hasta detenerse
            speed = Math.max(0, 25 - (t - 58) / 12 * 25); throttleAbs = 13; map = 30;
        }
        int gear = speed < 1 ? 0 : speed < 18 ? 1 : speed < 32 ? 2 : speed < 50 ? 3 : speed < 68 ? 4 : 5;
        rpm = gear == 0 ? 800 + 15 * Math.sin(t()) : Math.max(850, speed * GEAR_RPM_PER_KMH[gear]);
        load = Math.min(100, map / 101.0 * 100 * TRUE_VE);
        boolean decel = t >= 45 && t < 58;
        fuelStatus = decel ? 4 : 2;
        if (decel) load = 6;

        // Consumo "verdadero" del carro emulado para que el nivel de tanque baje coherente
        long now = System.currentTimeMillis();
        double dt = (now - lastMs) / 1000.0;
        lastMs = now;
        if (!decel && dt > 0 && dt < 5) {
            double air = FuelModel.speedDensityAirGps(rpm, map, 30, DISPLACEMENT_L, TRUE_VE);
            double liters = air / 14.7 / 745.0 * dt;
            fuelPct = Math.max(0, fuelPct - liters / 54.0 * 100 * 40); // acelerado x40 para la demo
        }
    }

    private static boolean isSupported(int pid) {
        for (int p : SUPPORTED) if (p == pid) return true;
        return false;
    }

    private static String supportMask(int base) {
        if (base != 0 && !isSupported(base)) return null;
        long bits = 0;
        for (int p : SUPPORTED) {
            if (p > base && p <= base + 0x20) bits |= 1L << (31 - (p - base - 1));
        }
        return String.format("%08X", bits);
    }

    private static String one(int pid, double a) {
        int v = (int) Math.round(Math.max(0, Math.min(255, a)));
        return String.format("41%02X%02X", pid, v);
    }

    private static String two(int pid, double ab) {
        int v = (int) Math.round(Math.max(0, Math.min(65535, ab)));
        return String.format("41%02X%04X", pid, v);
    }

    /** Respuesta CAN multi-trama como la entrega un ELM327 con espacios desactivados. */
    private static String vinResponse() {
        StringBuilder payload = new StringBuilder("490201");
        for (char c : DEMO_VIN.toCharArray()) payload.append(String.format("%02X", (int) c));
        String p = payload.toString();
        StringBuilder out = new StringBuilder(String.format("%03X", p.length() / 2));
        int idx = 0;
        int pos = 0;
        while (pos < p.length()) {
            int len = (idx == 0 ? 6 : 7) * 2;
            out.append('\r').append(Integer.toHexString(idx % 16).toUpperCase()).append(':')
                    .append(p, pos, Math.min(p.length(), pos + len));
            pos += len;
            idx++;
        }
        return out.toString();
    }

    @Override
    public void close() {}
}
