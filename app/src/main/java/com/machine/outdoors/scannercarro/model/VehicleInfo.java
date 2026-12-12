package com.machine.outdoors.scannercarro.model;

/** Identificación leída del propio vehículo por OBD2. */
public class VehicleInfo {
    public String vin = "";           // modo 09 PID 02
    public String manufacturer = "";  // decodificado del WMI (3 primeros caracteres del VIN)
    public String country = "";
    public int modelYear = 0;         // carácter 10 del VIN
    public String fuelType = "";      // PID 0151
    public String obdStandard = "";   // PID 011C
    public int supportedPids = 0;

    public boolean hasVin() {
        return vin != null && vin.length() == 17;
    }
}
