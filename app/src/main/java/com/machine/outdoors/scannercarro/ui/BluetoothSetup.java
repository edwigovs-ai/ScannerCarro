package com.machine.outdoors.scannercarro.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.machine.outdoors.scannercarro.obd.BtLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Elegir, buscar y emparejar el lector ELM327 desde la propia app.
 *
 * <p>En las radios Android de carro el menú de Bluetooth del sistema suele estar
 * reemplazado por la app del fabricante, que solo empareja teléfonos; por eso la
 * búsqueda y el emparejamiento se hacen aquí con la API estándar de Android.</p>
 */
@SuppressLint("MissingPermission")
final class BluetoothSetup {

    interface Callback {
        void onDeviceChosen(BluetoothDevice device);
    }

    static final int REQ_CONNECT = 101;
    static final int REQ_SCAN = 103;

    private static final String[] OBD_HINTS = {"OBD", "ELM", "V-LINK", "VLINK", "VGATE", "ICAR",
            "KONNWEI", "KW9", "SCAN", "CAR", "AUTO", "OBDII"};

    private final AppCompatActivity act;
    private final Callback callback;

    private BroadcastReceiver scanReceiver;
    private BroadcastReceiver bondReceiver;
    private AlertDialog scanDialog;

    BluetoothSetup(AppCompatActivity act, Callback callback) {
        this.act = act;
        this.callback = callback;
    }

    private static BluetoothAdapter adapter() {
        try {
            return BluetoothAdapter.getDefaultAdapter();
        } catch (Exception e) {
            return null;
        }
    }

    private boolean granted(String perm) {
        return ContextCompat.checkSelfPermission(act, perm) == PackageManager.PERMISSION_GRANTED;
    }

    boolean hasConnectPermission() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(Manifest.permission.BLUETOOTH_CONNECT);
    }

    private boolean hasScanPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ? granted(Manifest.permission.BLUETOOTH_SCAN)
                : granted(Manifest.permission.ACCESS_FINE_LOCATION);
    }

    /** Comprueba adaptador, permisos y encendido. Devuelve el adaptador listo o null. */
    private BluetoothAdapter ready(int requestCode) {
        BluetoothAdapter bt = adapter();
        if (bt == null) {
            BtLog.add("Android no expone un adaptador Bluetooth estándar");
            new AlertDialog.Builder(act)
                    .setTitle("Bluetooth no disponible")
                    .setMessage("Este equipo no ofrece Bluetooth estándar de Android a las apps. "
                            + "En algunas radios de carro el Bluetooth solo lo maneja la app del fabricante.")
                    .setPositiveButton("Entendido", null)
                    .show();
            return null;
        }
        if (!hasConnectPermission()) {
            ActivityCompat.requestPermissions(act,
                    new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN},
                    requestCode);
            return null;
        }
        if (!bt.isEnabled()) {
            BtLog.add("El Bluetooth de Android está apagado");
            try {
                act.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (Exception e) {
                Toast.makeText(act, "Active el Bluetooth del equipo y vuelva a intentar", Toast.LENGTH_LONG).show();
            }
            return null;
        }
        return bt;
    }

    // ------------------------------------------------------------------ Emparejados

    void showPicker() {
        BluetoothAdapter bt = ready(REQ_CONNECT);
        if (bt == null) return;

        Set<BluetoothDevice> paired = null;
        try {
            paired = bt.getBondedDevices();
        } catch (Exception e) {
            BtLog.add("No se pudo leer la lista de emparejados: " + e.getMessage());
        }
        List<BluetoothDevice> devices = paired != null ? new ArrayList<>(paired) : new ArrayList<>();
        BtLog.add("Emparejados visibles para la app: " + devices.size());
        if (devices.isEmpty()) {
            Toast.makeText(act, "No hay lectores emparejados: buscando cerca…", Toast.LENGTH_SHORT).show();
            startScan();
            return;
        }
        // Primero los que parecen lectores OBD
        Collections.sort(devices, (a, b) -> Boolean.compare(!looksLikeObd(a), !looksLikeObd(b)));

        String[] items = new String[devices.size() + 1];
        for (int i = 0; i < devices.size(); i++) items[i] = label(devices.get(i));
        items[devices.size()] = "Buscar y emparejar un lector nuevo…";

        new AlertDialog.Builder(act)
                .setTitle("Seleccionar escáner OBD2 (ELM327)")
                .setItems(items, (d, which) -> {
                    if (which == devices.size()) startScan();
                    else callback.onDeviceChosen(devices.get(which));
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private static String name(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n != null && !n.trim().isEmpty() ? n : "(sin nombre)";
        } catch (Exception e) {
            return "(sin nombre)";
        }
    }

    /** El único equipo emparejado que parece un lector OBD, o null si hay cero o varios. */
    static BluetoothDevice singleObdBonded(BluetoothAdapter bt) {
        BluetoothDevice match = null;
        try {
            Set<BluetoothDevice> paired = bt.getBondedDevices();
            if (paired == null) return null;
            for (BluetoothDevice d : paired) {
                if (!looksLikeObd(d)) continue;
                if (match != null) return null;
                match = d;
            }
        } catch (Exception e) {
            return null;
        }
        return match;
    }

    private static boolean looksLikeObd(BluetoothDevice d) {
        String n = name(d).toUpperCase(Locale.US);
        for (String h : OBD_HINTS) if (n.contains(h)) return true;
        return false;
    }

    private static String typeName(BluetoothDevice d) {
        try {
            switch (d.getType()) {
                case BluetoothDevice.DEVICE_TYPE_CLASSIC: return "clásico";
                case BluetoothDevice.DEVICE_TYPE_LE: return "solo BLE";
                case BluetoothDevice.DEVICE_TYPE_DUAL: return "dual";
                default: return "tipo desconocido";
            }
        } catch (Exception e) {
            return "tipo desconocido";
        }
    }

    private static String label(BluetoothDevice d) {
        String s = name(d) + "\n" + d.getAddress();
        try {
            if (d.getType() == BluetoothDevice.DEVICE_TYPE_LE) s += "  ·  BLE (no compatible)";
        } catch (Exception ignored) {}
        return s;
    }

    // ------------------------------------------------------------------ Búsqueda

    void startScan() {
        BluetoothAdapter bt = ready(REQ_SCAN);
        if (bt == null) return;
        if (!hasScanPermission()) {
            String[] perms = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    ? new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}
                    : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
            ActivityCompat.requestPermissions(act, perms, REQ_SCAN);
            return;
        }
        stopScan();

        List<BluetoothDevice> found = new ArrayList<>();
        ArrayAdapter<String> listAdapter = new ArrayAdapter<>(act, android.R.layout.simple_list_item_1, new ArrayList<>());

        int pad = dp(20);
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView hint = new TextView(act);
        hint.setPadding(pad, dp(8), pad, dp(8));
        hint.setText("Con el carro en contacto, espere a que aparezca el lector "
                + "(suele llamarse OBDII, OBD2 o V-LINK). Si pide PIN, use 1234 o 0000.");
        box.addView(hint);
        ListView list = new ListView(act);
        list.setAdapter(listAdapter);
        box.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(260)));

        scanDialog = new AlertDialog.Builder(act)
                .setTitle("Buscando lectores Bluetooth…")
                .setView(box)
                .setNeutralButton("Buscar de nuevo", null)
                .setNegativeButton("Cerrar", null)
                .create();
        scanDialog.setOnDismissListener(d -> stopScan());
        scanDialog.setOnShowListener(d -> scanDialog.getButton(AlertDialog.BUTTON_NEUTRAL)
                .setOnClickListener(v -> {
                    try {
                        bt.cancelDiscovery();
                        scanDialog.setTitle("Buscando lectores Bluetooth…");
                        bt.startDiscovery();
                    } catch (Exception ignored) {}
                }));

        list.setOnItemClickListener((parent, view, position, id) -> {
            BluetoothDevice d = found.get(position);
            scanDialog.dismiss();
            pairAndConnect(d);
        });

        scanReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                    BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (d == null) return;
                    for (BluetoothDevice f : found) if (f.getAddress().equals(d.getAddress())) return;
                    found.add(d);
                    listAdapter.add(label(d));
                    BtLog.add("Encontrado: " + name(d) + " " + d.getAddress() + " (" + typeName(d) + ")");
                } else if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(action)) {
                    if (scanDialog == null) return;
                    scanDialog.setTitle("Búsqueda terminada: " + found.size() + " encontrados");
                    BtLog.add("Búsqueda terminada: " + found.size() + " encontrados");
                    if (found.isEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        hint.setText("No apareció ningún equipo. Verifique que el lector tenga la luz encendida "
                                + "y active la Ubicación del equipo: Android la exige para buscar Bluetooth.");
                    }
                }
            }
        };
        IntentFilter filter = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        ContextCompat.registerReceiver(act, scanReceiver, filter, ContextCompat.RECEIVER_EXPORTED);

        scanDialog.show();
        boolean started = false;
        try {
            started = bt.startDiscovery();
        } catch (Exception e) {
            BtLog.add("startDiscovery lanzó: " + e.getMessage());
        }
        BtLog.add(started ? "Búsqueda iniciada" : "Android rechazó iniciar la búsqueda");
        if (!started) {
            scanDialog.setTitle("No se pudo buscar");
            hint.setText("Android no permitió buscar equipos Bluetooth. Active la Ubicación y vuelva a intentar, "
                    + "o empareje el lector desde el menú Bluetooth de la radio (PIN 1234 o 0000).");
        }
    }

    private void stopScan() {
        if (scanReceiver != null) {
            try { act.unregisterReceiver(scanReceiver); } catch (Exception ignored) {}
            scanReceiver = null;
        }
        BluetoothAdapter bt = adapter();
        try {
            if (bt != null && hasConnectPermission() && hasScanPermission()) bt.cancelDiscovery();
        } catch (Exception ignored) {}
        scanDialog = null;
    }

    private void pairAndConnect(BluetoothDevice device) {
        if (device.getBondState() == BluetoothDevice.BOND_BONDED) {
            callback.onDeviceChosen(device);
            return;
        }
        stopBondWatch();
        bondReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null || !d.getAddress().equals(device.getAddress())) return;
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
                int prev = intent.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR);
                if (state == BluetoothDevice.BOND_BONDED) {
                    stopBondWatch();
                    BtLog.add("Emparejado con " + d.getAddress());
                    Toast.makeText(act, "Lector emparejado", Toast.LENGTH_SHORT).show();
                    callback.onDeviceChosen(d);
                } else if (state == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING) {
                    stopBondWatch();
                    BtLog.add("El emparejamiento falló; se intenta conexión sin emparejar");
                    Toast.makeText(act, "No se emparejó (¿PIN 1234 o 0000?). Probando sin emparejar…",
                            Toast.LENGTH_LONG).show();
                    callback.onDeviceChosen(d);
                }
            }
        };
        ContextCompat.registerReceiver(act, bondReceiver,
                new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED);

        boolean started = false;
        try {
            started = device.createBond();
        } catch (Exception e) {
            BtLog.add("createBond lanzó: " + e.getMessage());
        }
        BtLog.add(started ? "Emparejando con " + device.getAddress() : "No se pudo iniciar el emparejamiento");
        if (started) {
            Toast.makeText(act, "Emparejando… si pide PIN escriba 1234 (o 0000)", Toast.LENGTH_LONG).show();
        } else {
            // Muchos ELM327 aceptan la conexión insegura sin emparejar
            stopBondWatch();
            callback.onDeviceChosen(device);
        }
    }

    private void stopBondWatch() {
        if (bondReceiver != null) {
            try { act.unregisterReceiver(bondReceiver); } catch (Exception ignored) {}
            bondReceiver = null;
        }
    }

    void release() {
        if (scanDialog != null) scanDialog.dismiss();
        stopScan();
        stopBondWatch();
    }

    // ------------------------------------------------------------------ Diagnóstico

    String report(String lastDeviceMac) {
        StringBuilder sb = new StringBuilder();
        sb.append("Equipo: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" · Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        BluetoothAdapter bt = adapter();
        if (bt == null) {
            sb.append("Bluetooth de Android: NO DISPONIBLE\n");
        } else {
            boolean on = false;
            try { on = bt.isEnabled(); } catch (Exception ignored) {}
            sb.append("Bluetooth de Android: ").append(on ? "encendido" : "APAGADO").append('\n');
        }
        sb.append("Permiso conectar: ").append(hasConnectPermission() ? "sí" : "NO")
                .append(" · Permiso buscar: ").append(hasScanPermission() ? "sí" : "NO").append('\n');
        sb.append("Último lector usado: ").append(lastDeviceMac != null ? lastDeviceMac : "ninguno").append('\n');

        if (bt != null && hasConnectPermission()) {
            try {
                Set<BluetoothDevice> paired = bt.getBondedDevices();
                int n = paired != null ? paired.size() : 0;
                sb.append("\nEmparejados (").append(n).append("):\n");
                if (paired != null) {
                    for (BluetoothDevice d : paired) {
                        sb.append(" • ").append(name(d)).append(" · ").append(d.getAddress())
                                .append(" · ").append(typeName(d)).append('\n');
                    }
                }
            } catch (Exception e) {
                sb.append("\nEmparejados: error ").append(e.getMessage()).append('\n');
            }
        }
        sb.append("\nRegistro:\n").append(BtLog.dump());
        return sb.toString();
    }

    void showReport(String lastDeviceMac) {
        String text = report(lastDeviceMac);
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextIsSelectable(true);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setPadding(dp(20), dp(8), dp(20), dp(8));
        ScrollView scroll = new ScrollView(act);
        scroll.addView(tv);

        new AlertDialog.Builder(act)
                .setTitle("Diagnóstico de Bluetooth")
                .setView(scroll)
                .setPositiveButton("Cerrar", null)
                .setNeutralButton("Copiar", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Diagnóstico Bluetooth", text));
                        Toast.makeText(act, "Copiado", Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, act.getResources().getDisplayMetrics()));
    }
}
