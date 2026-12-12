package com.machine.outdoors.scannercarro.obd;

/** Canal de comandos con un ELM327 (Bluetooth real o emulado). */
public interface ElmLink {
    /** Envía un comando (sin '\r') y devuelve la respuesta hasta el prompt '>'. */
    String exchange(String command, int timeoutMs) throws Exception;

    void close();
}
