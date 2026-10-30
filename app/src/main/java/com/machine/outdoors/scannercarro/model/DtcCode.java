package com.machine.outdoors.scannercarro.model;

public class DtcCode {
    private final String code;
    private final String description;
    private final String severity;

    public DtcCode(String code, String description, String severity) {
        this.code = code;
        this.description = description;
        this.severity = severity;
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
}
