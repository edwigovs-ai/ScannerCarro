package com.machine.outdoors.scannercarro.ui;

import android.app.Activity;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import com.machine.outdoors.scannercarro.R;
import com.machine.outdoors.scannercarro.view.HorizontalBarGaugeView;

/** Enlaza las vistas incluidas (item_metric_card / item_info_cell) del Tablero General. */
final class DashWidgets {

    static final int GREEN = Color.parseColor("#3DD56D");
    static final int AMBER = Color.parseColor("#F5B12E");
    static final int RED = Color.parseColor("#E5393B");

    private DashWidgets() {}

    /** Tarjeta: etiqueta, icono (o texto), valor + unidad y barra. */
    static final class MetricCard {
        final View root;
        final TextView label;
        final TextView value;
        final TextView unit;
        final HorizontalBarGaugeView bar;

        private MetricCard(View root) {
            this.root = root;
            this.label = root.findViewById(R.id.mcLabel);
            this.value = root.findViewById(R.id.mcValue);
            this.unit = root.findViewById(R.id.mcUnit);
            this.bar = root.findViewById(R.id.mcBar);
        }

        @Nullable
        static MetricCard bind(Activity a, @IdRes int id, String label, @DrawableRes int icon, @Nullable String iconText,
                               String unit, float min, float max, String left, String right) {
            View root = a.findViewById(id);
            if (root == null) return null;
            MetricCard c = new MetricCard(root);
            c.label.setText(label);
            ImageView iv = root.findViewById(R.id.mcIcon);
            TextView ivText = root.findViewById(R.id.mcIconText);
            if (iconText != null) {
                iv.setVisibility(View.GONE);
                ivText.setVisibility(View.VISIBLE);
                ivText.setText(iconText);
            } else {
                iv.setImageResource(icon);
            }
            c.unit.setText(unit);
            c.bar.configure(min, max, left, right, GREEN);
            c.bar.setValue(Float.NaN);
            return c;
        }

        /** text = valor formateado; barValue = NaN si no hay dato. */
        void set(String text, float barValue) {
            value.setText(text);
            bar.setValue(barValue);
        }

        void setBarColor(int color) {
            bar.setBarColor(color);
        }
    }

    /** Celda de la franja de resumen inferior. */
    static final class InfoCell {
        final View root;
        final TextView value;
        final TextView unit;
        final TextView sub;
        final HorizontalBarGaugeView bar;

        private InfoCell(View root) {
            this.root = root;
            this.value = root.findViewById(R.id.icValue);
            this.unit = root.findViewById(R.id.icUnit);
            this.sub = root.findViewById(R.id.icSub);
            this.bar = root.findViewById(R.id.icBar);
        }

        @Nullable
        static InfoCell bind(Activity a, @IdRes int id, String label, @DrawableRes int icon, String unit) {
            View root = a.findViewById(id);
            if (root == null) return null;
            InfoCell c = new InfoCell(root);
            ((TextView) root.findViewById(R.id.icLabel)).setText(label);
            ((ImageView) root.findViewById(R.id.icIcon)).setImageResource(icon);
            c.unit.setText(unit);
            return c;
        }

        InfoCell withSub(String text) {
            sub.setVisibility(View.VISIBLE);
            sub.setText(text);
            return this;
        }

        InfoCell withBar(float min, float max) {
            bar.setVisibility(View.VISIBLE);
            bar.configure(min, max, "", "", GREEN);
            bar.setValue(Float.NaN);
            return this;
        }

        InfoCell withValueSize(float sp) {
            value.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
            return this;
        }
    }
}
