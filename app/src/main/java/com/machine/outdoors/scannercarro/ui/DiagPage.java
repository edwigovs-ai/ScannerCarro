package com.machine.outdoors.scannercarro.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.machine.outdoors.scannercarro.R;
import com.machine.outdoors.scannercarro.model.DiagnosticReport;
import com.machine.outdoors.scannercarro.model.DtcCode;
import com.machine.outdoors.scannercarro.obd.ObdManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Página DIAGNÓSTICO: lee códigos reales de la ECU, los explica y permite borrarlos. */
final class DiagPage {

    private final Activity activity;
    private final ObdManager obd;

    // Estado (sobrevive a la rotación)
    private DiagnosticReport report;
    private boolean busy;
    private boolean connected;

    // Vistas
    private View root;
    private ImageView ivMil;
    private TextView tvMilState, tvSummary, tvTime, tvHint, tvMonSummary, btnScan, btnClear;
    private View progress;
    private LinearLayout codesBox, monitorsBox;

    DiagPage(Activity activity, ObdManager obd) {
        this.activity = activity;
        this.obd = obd;
    }

    void bind(View pageRoot) {
        root = pageRoot;
        if (root == null) return;
        ivMil = root.findViewById(R.id.ivMil);
        tvMilState = root.findViewById(R.id.tvMilState);
        tvSummary = root.findViewById(R.id.tvDiagSummary);
        tvTime = root.findViewById(R.id.tvDiagTime);
        tvHint = root.findViewById(R.id.tvDiagHint);
        tvMonSummary = root.findViewById(R.id.tvMonSummary);
        btnScan = root.findViewById(R.id.btnDiagScan);
        btnClear = root.findViewById(R.id.btnDiagClear);
        progress = root.findViewById(R.id.diagProgress);
        codesBox = root.findViewById(R.id.diagCodes);
        monitorsBox = root.findViewById(R.id.diagMonitors);

        btnScan.setOnClickListener(v -> scan());
        btnClear.setOnClickListener(v -> confirmClear());
        render();
    }

    /** Al abrir la página: si hay conexión y aún no se ha leído, escanea. */
    void onShown() {
        if (connected && report == null && !busy) scan();
    }

    void onConnectionChanged(boolean isConnected) {
        connected = isConnected;
        if (!isConnected) busy = false;
        render();
    }

    void onReport(DiagnosticReport r, String message) {
        busy = false;
        report = r;
        render();
        if (message != null) {
            new AlertDialog.Builder(activity).setTitle("Borrado de códigos").setMessage(message)
                    .setPositiveButton("OK", null).show();
        }
    }

    private void scan() {
        if (busy) return;
        if (!obd.requestDiagnosticScan()) {
            Toast.makeText(activity, "Conecta el escáner OBD2 para leer los códigos", Toast.LENGTH_SHORT).show();
            return;
        }
        busy = true;
        render();
    }

    private void confirmClear() {
        if (!connected) {
            Toast.makeText(activity, "Conecta el escáner OBD2 para borrar los códigos", Toast.LENGTH_SHORT).show();
            return;
        }
        int n = report == null ? 0 : report.countOfType(DtcCode.CONFIRMED) + report.countOfType(DtcCode.PENDING);
        int perm = report == null ? 0 : report.countOfType(DtcCode.PERMANENT);
        new AlertDialog.Builder(activity)
                .setTitle("¿Borrar códigos de falla?")
                .setMessage((n > 0 ? "Se borrarán " + n + " código(s) y se " : "Se ")
                        + "apagará la luz Check Engine.\n\n"
                        + "• No repara la falla: si persiste, el código vuelve.\n"
                        + (perm > 0 ? "• Los códigos PERMANENTES no se pueden borrar: la ECU los quita sola cuando verifica la reparación.\n" : "")
                        + "• Se reinician los monitores de emisiones (revisión técnico-mecánica).\n"
                        + "• Hazlo con el motor apagado y el contacto en ON.")
                .setPositiveButton("Borrar", (d, w) -> {
                    if (obd.requestClearCodes()) {
                        busy = true;
                        render();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------ Render

    private int color(int res) {
        return ContextCompat.getColor(activity, res);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.getResources().getDisplayMetrics()));
    }

    private static int severityColor(String severity) {
        if ("ALTA".equals(severity)) return DashWidgets.RED;
        if ("MEDIA".equals(severity)) return DashWidgets.AMBER;
        return DashWidgets.GREEN;
    }

    private static int typeColor(String type) {
        if (DtcCode.CONFIRMED.equals(type)) return DashWidgets.RED;
        if (DtcCode.PENDING.equals(type)) return DashWidgets.AMBER;
        return 0xFF8FA3B8;  // permanente
    }

    void render() {
        if (root == null) return;
        progress.setVisibility(busy ? View.VISIBLE : View.INVISIBLE);
        btnScan.setText(busy ? "LEYENDO…" : "ESCANEAR");
        btnScan.setAlpha(connected && !busy ? 1f : 0.45f);
        btnClear.setAlpha(connected && !busy ? 1f : 0.45f);
        btnClear.setEnabled(!busy);
        tvHint.setVisibility(connected ? View.GONE : View.VISIBLE);

        if (report == null) {
            tvMilState.setText(connected ? "SIN LEER" : "SIN CONEXIÓN");
            tvMilState.setTextColor(color(R.color.dash_text));
            tvSummary.setText(connected ? "Toca ESCANEAR para leer la ECU" : "Conecta el escáner OBD2");
            tvTime.setText("");
            ImageViewCompat.setImageTintList(ivMil, ColorStateList.valueOf(color(R.color.dash_dim)));
            renderEmpty(codesBox, "Sin lectura todavía");
            renderEmpty(monitorsBox, "Sin lectura todavía");
            tvMonSummary.setText("");
            return;
        }

        DiagnosticReport r = report;
        boolean mil = r.statusRead && r.milOn;
        int milColor = !r.statusRead ? color(R.color.dash_dim) : mil ? DashWidgets.RED : DashWidgets.GREEN;
        ImageViewCompat.setImageTintList(ivMil, ColorStateList.valueOf(milColor));
        tvMilState.setText(!r.statusRead ? "NO INFORMADA" : mil ? "ENCENDIDA" : "APAGADA");
        tvMilState.setTextColor(r.statusRead ? milColor : color(R.color.dash_text));

        int conf = r.countOfType(DtcCode.CONFIRMED), pend = r.countOfType(DtcCode.PENDING),
                perm = r.countOfType(DtcCode.PERMANENT);
        tvSummary.setText(r.codes.isEmpty() ? "Sin códigos de falla"
                : conf + " confirmado(s) · " + pend + " pendiente(s) · " + perm + " permanente(s)");
        tvTime.setText("ÚLTIMA LECTURA: " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(r.timestamp)));

        // Códigos
        codesBox.removeAllViews();
        if (r.codes.isEmpty()) {
            renderEmpty(codesBox, "✓  La ECU no reporta códigos de falla");
        } else {
            LayoutInflater inf = LayoutInflater.from(activity);
            for (int i = 0; i < r.codes.size(); i++) {
                DtcCode c = r.codes.get(i);
                if (i > 0) codesBox.addView(divider());
                View row = inf.inflate(R.layout.item_dtc, codesBox, false);
                int sev = severityColor(c.getSeverity());
                row.findViewById(R.id.dtcSeverityBar).setBackgroundColor(sev);
                ((TextView) row.findViewById(R.id.dtcCode)).setText(c.getCode());
                TextView type = row.findViewById(R.id.dtcType);
                type.setText(c.getType());
                int tc = typeColor(c.getType());
                type.setTextColor(tc);
                GradientDrawable chip = new GradientDrawable();
                chip.setCornerRadius(dp(10));
                chip.setStroke(dp(1), tc);
                chip.setColor((tc & 0x00FFFFFF) | 0x22000000);
                type.setBackground(chip);
                TextView sevTv = row.findViewById(R.id.dtcSeverity);
                sevTv.setText("SEVERIDAD " + c.getSeverity());
                sevTv.setTextColor(sev);
                ((TextView) row.findViewById(R.id.dtcDesc)).setText(c.getDescription());
                codesBox.addView(row);
            }
        }

        // Monitores (readiness)
        monitorsBox.removeAllViews();
        if (!r.statusRead || r.monitors.isEmpty()) {
            renderEmpty(monitorsBox, "La ECU no informó el estado de los monitores");
            tvMonSummary.setText("");
        } else {
            int available = 0;
            for (DiagnosticReport.Monitor m : r.monitors) {
                if (m.available) available++;
                monitorsBox.addView(monitorRow(m));
            }
            int inc = r.incompleteMonitors();
            tvMonSummary.setText(inc == 0 ? available + " LISTOS" : inc + " INCOMPLETO(S)");
            tvMonSummary.setTextColor(inc == 0 ? DashWidgets.GREEN : DashWidgets.AMBER);
        }
    }

    private View divider() {
        View v = new View(activity);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMarginStart(dp(12));
        lp.setMarginEnd(dp(12));
        v.setLayoutParams(lp);
        v.setBackgroundColor(color(R.color.dash_border));
        return v;
    }

    private void renderEmpty(LinearLayout box, String text) {
        box.removeAllViews();
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextColor(text.startsWith("✓") ? DashWidgets.GREEN : color(R.color.dash_label));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.addView(t);
    }

    private View monitorRow(DiagnosticReport.Monitor m) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(14), dp(7), dp(14), dp(7));
        TextView name = new TextView(activity);
        name.setText(m.name);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTextColor(color(m.available ? R.color.dash_text : R.color.dash_dim));
        row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView st = new TextView(activity);
        st.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        if (!m.available) {
            st.setText("NO APLICA");
            st.setTextColor(color(R.color.dash_dim));
        } else if (m.complete) {
            st.setText("● LISTO");
            st.setTextColor(DashWidgets.GREEN);
        } else {
            st.setText("● INCOMPLETO");
            st.setTextColor(DashWidgets.AMBER);
        }
        row.addView(st);
        return row;
    }
}
