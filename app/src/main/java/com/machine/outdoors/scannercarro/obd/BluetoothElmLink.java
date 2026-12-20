package com.machine.outdoors.scannercarro.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ELM327 por Bluetooth clásico (perfil SPP).
 *
 * <p>Prueba varias formas de abrir el canal porque muchas radios Android de carro
 * y lectores clonados rechazan el socket SPP "seguro" estándar: SPP seguro,
 * SPP inseguro (sin cifrado, no exige emparejar) y RFCOMM directo al canal 1.</p>
 */
final class BluetoothElmLink implements ElmLink {

    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private interface SocketMaker {
        BluetoothSocket make() throws Exception;
    }

    private final BluetoothSocket socket;
    private final InputStream in;
    private final OutputStream out;

    @SuppressLint("MissingPermission")
    BluetoothElmLink(BluetoothDevice device) throws Exception {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        try {
            if (adapter != null) adapter.cancelDiscovery();   // la búsqueda activa hace fallar connect()
        } catch (SecurityException ignored) {}

        boolean bonded = device.getBondState() == BluetoothDevice.BOND_BONDED;
        BtLog.add("Conectando a " + device.getAddress() + (bonded ? " (emparejado)" : " (sin emparejar)"));

        List<String> names = new ArrayList<>();
        List<SocketMaker> makers = new ArrayList<>();
        if (bonded) {
            names.add("SPP seguro");
            makers.add(() -> device.createRfcommSocketToServiceRecord(SPP_UUID));
        }
        names.add("SPP inseguro");
        makers.add(() -> device.createInsecureRfcommSocketToServiceRecord(SPP_UUID));
        names.add("RFCOMM canal 1");
        makers.add(() -> (BluetoothSocket) device.getClass()
                .getMethod("createRfcommSocket", int.class).invoke(device, 1));
        names.add("RFCOMM inseguro canal 1");
        makers.add(() -> (BluetoothSocket) device.getClass()
                .getMethod("createInsecureRfcommSocket", int.class).invoke(device, 1));
        if (!bonded) {
            // Último recurso: el sistema pedirá emparejar
            names.add("SPP seguro");
            makers.add(() -> device.createRfcommSocketToServiceRecord(SPP_UUID));
        }

        BluetoothSocket opened = null;
        StringBuilder errors = new StringBuilder();
        for (int i = 0; i < makers.size() && opened == null; i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            BluetoothSocket s = null;
            try {
                s = makers.get(i).make();
                if (s == null) throw new IOException("socket nulo");
                s.connect();
                opened = s;
                BtLog.add("Canal abierto con " + names.get(i));
            } catch (Exception e) {
                String msg = describe(e);
                BtLog.add("Falló " + names.get(i) + ": " + msg);
                if (errors.length() > 0) errors.append("; ");
                errors.append(names.get(i)).append(": ").append(msg);
                if (s != null) {
                    try { s.close(); } catch (Exception ignored) {}
                }
                Thread.sleep(400);   // algunos equipos necesitan una pausa antes del siguiente intento
            }
        }
        if (opened == null) {
            throw new IOException("no se pudo abrir el canal Bluetooth (" + errors + ")");
        }
        socket = opened;
        in = socket.getInputStream();
        out = socket.getOutputStream();
    }

    private static String describe(Throwable e) {
        Throwable t = e;
        // La reflexión envuelve el error real
        while (t.getCause() != null && (t instanceof java.lang.reflect.InvocationTargetException
                || t.getMessage() == null)) {
            t = t.getCause();
        }
        String m = t.getMessage();
        return t.getClass().getSimpleName() + (m != null ? " - " + m : "");
    }

    @Override
    public synchronized String exchange(String command, int timeoutMs) throws Exception {
        // Descarta bytes sobrantes para no desincronizar respuestas
        while (in.available() > 0) in.read();

        out.write((command + "\r").getBytes());
        out.flush();

        StringBuilder sb = new StringBuilder();
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (in.available() > 0) {
                int c = in.read();
                if (c == -1) throw new IOException("Conexión cerrada por el adaptador");
                if (c == '>') break;
                sb.append((char) c);
            } else {
                Thread.sleep(5);
            }
        }
        return sb.toString().trim();
    }

    @Override
    public void close() {
        try { in.close(); } catch (Exception ignored) {}
        try { out.close(); } catch (Exception ignored) {}
        try { socket.close(); } catch (Exception ignored) {}
    }
}
