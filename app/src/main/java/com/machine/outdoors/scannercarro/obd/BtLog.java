package com.machine.outdoors.scannercarro.obd;

import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Registro corto de los intentos de conexión con el lector, visible en
 * Ajustes → Diagnóstico de Bluetooth. Sirve para saber en qué paso falla
 * en equipos donde no hay adb (p. ej. la radio del carro).
 */
public final class BtLog {

    private static final String TAG = "BtLog";
    private static final int MAX_LINES = 80;
    private static final ArrayDeque<String> lines = new ArrayDeque<>();
    private static final SimpleDateFormat TIME = new SimpleDateFormat("HH:mm:ss", Locale.US);

    private BtLog() {}

    public static synchronized void add(String message) {
        Log.i(TAG, message);
        lines.addLast(TIME.format(new Date()) + "  " + message);
        while (lines.size() > MAX_LINES) lines.removeFirst();
    }

    public static synchronized String dump() {
        if (lines.isEmpty()) return "(sin intentos de conexión todavía)";
        StringBuilder sb = new StringBuilder();
        for (String l : lines) sb.append(l).append('\n');
        return sb.toString().trim();
    }

    /** Respuesta del ELM en una sola línea legible. */
    static String clean(String response) {
        if (response == null || response.isEmpty()) return "(sin respuesta)";
        String r = response.replace('\r', ' ').replace('\n', ' ').trim();
        return r.length() > 60 ? r.substring(0, 60) + "…" : r;
    }
}
