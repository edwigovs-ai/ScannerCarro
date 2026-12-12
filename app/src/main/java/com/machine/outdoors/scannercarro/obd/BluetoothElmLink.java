package com.machine.outdoors.scannercarro.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.UUID;

/** ELM327 por Bluetooth clásico (perfil SPP). */
final class BluetoothElmLink implements ElmLink {

    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final BluetoothSocket socket;
    private final InputStream in;
    private final OutputStream out;

    @SuppressLint("MissingPermission")
    BluetoothElmLink(BluetoothDevice device) throws Exception {
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter != null) adapter.cancelDiscovery();
        socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
        socket.connect();
        in = socket.getInputStream();
        out = socket.getOutputStream();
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
                if (c == -1) throw new java.io.IOException("Conexión cerrada por el adaptador");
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
