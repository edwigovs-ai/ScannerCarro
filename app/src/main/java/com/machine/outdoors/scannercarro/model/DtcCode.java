package com.machine.outdoors.scannercarro.model;

/** Código de falla leído de la ECU. */
public class DtcCode {
    public static final String CONFIRMED = "CONFIRMADO";
    public static final String PENDING = "PENDIENTE";
    public static final String PERMANENT = "PERMANENTE";

    private final String code;
    private final String description;
    private final String severity;   // ALTA / MEDIA / BAJA
    private final String type;       // CONFIRMADO / PENDIENTE / PERMANENTE

    public DtcCode(String code, String description, String severity, String type) {
        this.code = code;
        this.description = description;
        this.severity = severity;
        this.type = type;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public String getSeverity() {
        return severity;
    }

    public String getType() {
        return type;
    }
}
