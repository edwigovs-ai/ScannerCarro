"""Genera activity_main.xml (vertical) y layout-land/activity_main.xml (horizontal)."""
import sys, os

RES = sys.argv[1]

HEAD = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Generado para replicar el "Tablero General" de propuesta.jpg en un celular. -->
'''

NAV = [  # id, icono, texto
    ("navInicio", "ic_nav_home", "INICIO"),
    ("navTablero", "ic_nav_dashboard", "TABLERO"),
    ("navMapa", "ic_nav_map", "MAPA"),
    ("navMusica", "ic_nav_music", "MÚSICA"),
    ("navDiagnostico", "ic_nav_diagnostic", "DIAGNÓSTICO"),
    ("navAjustes", "ic_nav_settings", "AJUSTES"),
]


def card(cid, weight=True, ms=0, me=0, height="wrap_content"):
    w = 'android:layout_width="0dp"\n            android:layout_weight="1"' if weight else 'android:layout_width="match_parent"'
    margins = ""
    if ms:
        margins += f'\n            android:layout_marginStart="{ms}dp"'
    if me:
        margins += f'\n            android:layout_marginEnd="{me}dp"'
    return f'''        <include
            android:id="@+id/{cid}"
            layout="@layout/item_metric_card"
            {w}
            android:layout_height="{height}"{margins} />
'''


def row(ids, top=6, gap=3, height="wrap_content", inner_height="wrap_content"):
    out = f'''        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="{height}"
            android:layout_marginTop="{top}dp"
            android:baselineAligned="false"
            android:orientation="horizontal">
'''
    for i, cid in enumerate(ids):
        ms = gap if i > 0 else 0
        me = gap if i < len(ids) - 1 else 0
        out += card(cid, True, ms, me, inner_height).replace("\n        ", "\n            ").replace("        <include", "            <include", 1)
    out += "        </LinearLayout>\n"
    return out


def gauge(gid, extra=""):
    return f'''<FrameLayout
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1"{extra}
                android:background="@drawable/bg_dash_card"
                android:padding="8dp">

                <com.machine.outdoors.scannercarro.view.CircularGaugeView
                    android:id="@+id/{gid}"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent" />
            </FrameLayout>'''


def header(with_logo, top=10):
    logo = '''
            <ImageView
                android:id="@+id/ivLogo"
                android:layout_width="40dp"
                android:layout_height="40dp"
                android:layout_marginEnd="10dp"
                android:contentDescription="CarInfo"
                android:src="@drawable/logo_carinfo" />
''' if with_logo else ""
    return f'''        <!-- Encabezado: título, vehículo, iconos de estado y temperatura ambiente -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal"
            android:paddingStart="10dp"
            android:paddingTop="{top}dp"
            android:paddingEnd="10dp"
            android:paddingBottom="8dp">
{logo}
            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"
                android:orientation="vertical">

                <TextView
                    android:id="@+id/tvDashTitle"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:fontFamily="sans-serif-medium"
                    android:letterSpacing="0.03"
                    android:text="@string/dashboard_title"
                    android:textColor="@color/dash_text"
                    android:textSize="18sp" />

                <TextView
                    android:id="@+id/tvVehicleSub"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="2dp"
                    android:maxLines="1"
                    android:ellipsize="end"
                    android:text="@string/vehicle_header"
                    android:textColor="@color/dash_label"
                    android:textSize="10.5sp" />
            </LinearLayout>

            <ImageView
                android:id="@+id/btnBluetooth"
                android:layout_width="34dp"
                android:layout_height="34dp"
                android:background="?attr/selectableItemBackgroundBorderless"
                android:contentDescription="Conectar escáner OBD2"
                android:padding="7dp"
                android:src="@drawable/ic_bluetooth"
                app:tint="@color/dash_label" />

            <ImageView
                android:id="@+id/ivGps"
                android:layout_width="34dp"
                android:layout_height="34dp"
                android:contentDescription="GPS"
                android:padding="7dp"
                android:src="@drawable/ic_location"
                app:tint="@color/dash_label" />

            <ImageView
                android:id="@+id/ivSignal"
                android:layout_width="34dp"
                android:layout_height="34dp"
                android:contentDescription="Datos OBD2"
                android:padding="8dp"
                android:src="@drawable/ic_signal"
                app:tint="@color/dash_label" />

            <TextView
                android:id="@+id/tvAmbientVal"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginStart="4dp"
                android:fontFamily="sans-serif-medium"
                android:text="--°C"
                android:textColor="@color/dash_text"
                android:textSize="16sp" />
        </LinearLayout>
'''


def info_panel(horizontal):
    def cell(cid, extra=""):
        return f'''<include
                android:id="@+id/{cid}"
                layout="@layout/item_info_cell"
                android:layout_width="0dp"
                android:layout_height="wrap_content"
                android:layout_weight="1"{extra} />'''

    vdiv = '''<View
                android:layout_width="1dp"
                android:layout_height="match_parent"
                android:layout_marginTop="10dp"
                android:layout_marginBottom="10dp"
                android:background="@color/dash_border" />'''
    hdiv = '''        <View
            android:layout_width="match_parent"
            android:layout_height="1dp"
            android:layout_marginStart="10dp"
            android:layout_marginEnd="10dp"
            android:background="@color/dash_border" />
'''
    def hrow(cells):
        inner = ("\n\n            " + vdiv + "\n\n            ").join(cell(c, x) for c, x in cells)
        return f'''        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:baselineAligned="false"
            android:orientation="horizontal">

            {inner}
        </LinearLayout>
'''
    if horizontal:
        body = hrow([("infoFuel", '\n                android:layout_weight="1.3"'.replace('\n                android:layout_weight="1.3"', '')),
                     ("infoRange", ""), ("infoOdometer", ""), ("infoEngineHours", ""), ("infoVehicle", "")])
    else:
        body = hrow([("infoFuel", ""), ("infoRange", "")]) + hdiv + \
               hrow([("infoOdometer", ""), ("infoEngineHours", "")]) + hdiv + \
               '''        <include
            android:id="@+id/infoVehicle"
            layout="@layout/item_info_cell"
            android:layout_width="match_parent"
            android:layout_height="wrap_content" />
'''
    return f'''    <!-- Franja de resumen: combustible, rango, odómetro, horas de motor, vehículo -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:background="@drawable/bg_dash_card"
        android:orientation="vertical">

{body}    </LinearLayout>
'''


def footer(one_line):
    status = '''<TextView
                android:id="@+id/tvStatusBadge"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:background="?attr/selectableItemBackground"
                android:drawablePadding="6dp"
                android:fontFamily="sans-serif-medium"
                android:padding="4dp"
                android:text="@string/status_disconnected"
                android:textColor="@color/dash_red"
                android:textSize="10.5sp" />'''
    upd = '''<TextView
                android:id="@+id/tvLastUpdated"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="ACTUALIZADO: --:--:--"
                android:textColor="@color/dash_label"
                android:textSize="10.5sp" />'''
    gps = '''<TextView
                android:id="@+id/tvGpsCoords"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="GPS: sin señal"
                android:textColor="@color/dash_label"
                android:textSize="10.5sp" />'''
    alt = '''<TextView
                android:id="@+id/tvAltitude"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="ALTITUD: -- m"
                android:textColor="@color/dash_label"
                android:textSize="10.5sp" />'''
    space = '''<Space
                android:layout_width="0dp"
                android:layout_height="1dp"
                android:layout_weight="1" />'''
    def line(items, top):
        inner = "\n\n            ".join(items)
        return f'''    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="wrap_content"
        android:layout_marginTop="{top}dp"
        android:gravity="center_vertical"
        android:orientation="horizontal"
        android:paddingStart="4dp"
        android:paddingEnd="4dp">

            {inner}
    </LinearLayout>
'''
    if one_line:
        return "    <!-- Pie: actualización, conexión, coordenadas y altitud -->\n" + \
            line([upd, space, status, space, gps, space, alt], 8)
    return "    <!-- Pie: actualización, conexión, coordenadas y altitud -->\n" + \
        line([upd, space, status], 8) + line([gps, space, alt], 2)


def nav_item(nid, icon, text, vertical_rail):
    active = nid == "navTablero"
    color = "@color/dash_green" if active else "@color/dash_label"
    bg = 'android:background="@drawable/bg_nav_active"' if active else 'android:background="?attr/selectableItemBackground"'
    if vertical_rail:
        size = 'android:layout_width="match_parent"\n            android:layout_height="wrap_content"\n            android:layout_marginTop="4dp"\n            android:paddingTop="9dp"\n            android:paddingBottom="9dp"'
    else:
        size = 'android:layout_width="0dp"\n            android:layout_height="match_parent"\n            android:layout_weight="1"\n            android:layout_marginTop="5dp"\n            android:layout_marginBottom="5dp"\n            android:layout_marginStart="2dp"\n            android:layout_marginEnd="2dp"'
    return f'''        <LinearLayout
            android:id="@+id/{nid}"
            {size}
            {bg}
            android:gravity="center"
            android:orientation="vertical">

            <ImageView
                android:layout_width="22dp"
                android:layout_height="22dp"
                android:importantForAccessibility="no"
                android:src="@drawable/{icon}"
                app:tint="{color}" />

            <TextView
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="3dp"
                android:maxLines="1"
                android:text="{text}"
                android:textColor="{color}"
                android:textSize="8.5sp" />
        </LinearLayout>
'''


# ---------------- Vertical (celular) ----------------
portrait = HEAD + '''<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/dash_bg"
    android:orientation="vertical">

''' + header(True).replace("\n        ", "\n    ").replace("        <", "    <", 1).replace("    <!--", "<!--", 1).replace("<!--", "    <!--", 1) + '''
    <!-- Páginas: tablero, mapa y diagnóstico -->
    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

    <androidx.core.widget.NestedScrollView
        android:id="@+id/scrollDash"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:fillViewport="true">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:paddingStart="10dp"
            android:paddingEnd="10dp"
            android:paddingBottom="12dp">
        <!-- Relojes: RPM y velocidad -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="186dp"
            android:baselineAligned="false"
            android:orientation="horizontal">

            ''' + gauge("gaugeRpm", '\n                android:layout_marginEnd="3dp"') + '''

            ''' + gauge("gaugeSpeed", '\n                android:layout_marginStart="3dp"') + '''
        </LinearLayout>

        <!-- Temperaturas: refrigerante, aceite y ambiente -->
''' + row(["cardCoolant", "cardOil", "cardAmbient"]) + \
    "\n        <!-- Batería y carga del motor -->\n" + row(["cardBattery", "cardLoad"]) + \
    "\n        <!-- Múltiple, acelerador y economía -->\n" + row(["cardMap", "cardThrottle", "cardEconomy"]) + \
    "\n        <!-- Ajustes de mezcla de combustible -->\n" + row(["cardStft", "cardLtft"]) + "\n" + \
    info_panel(False).replace("\n    ", "\n        ").replace("    <!--", "        <!--", 1) + "\n" + \
    footer(False).replace("\n    ", "\n        ").replace("    <!--", "        <!--", 1) + '''
        </LinearLayout>
    </androidx.core.widget.NestedScrollView>

        <include
            android:id="@+id/pageMap"
            layout="@layout/page_map"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone" />

        <include
            android:id="@+id/pageDiag"
            layout="@layout/page_diag"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone" />
    </FrameLayout>

    <View
        android:layout_width="match_parent"
        android:layout_height="1dp"
        android:background="@color/dash_border" />

    <!-- Navegación inferior -->
    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="60dp"
        android:background="@color/dash_card"
        android:orientation="horizontal"
        android:paddingStart="4dp"
        android:paddingEnd="4dp">

''' + "\n".join(nav_item(n, i, t, False) for n, i, t in NAV) + '''    </LinearLayout>
</LinearLayout>
'''

# ---------------- Horizontal (como la propuesta) ----------------
land = HEAD + '''<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:app="http://schemas.android.com/apk/res-auto"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@color/dash_bg"
    android:orientation="horizontal">

    <!-- Menú lateral -->
    <androidx.core.widget.NestedScrollView
        android:layout_width="88dp"
        android:layout_height="match_parent"
        android:background="@color/dash_card">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:gravity="center_horizontal"
            android:orientation="vertical"
            android:padding="6dp">

            <ImageView
                android:id="@+id/ivLogo"
                android:layout_width="44dp"
                android:layout_height="44dp"
                android:layout_marginTop="4dp"
                android:layout_marginBottom="8dp"
                android:contentDescription="CarInfo"
                android:src="@drawable/logo_carinfo" />

''' + "\n".join(nav_item(n, i, t, True) for n, i, t in NAV).replace("\n        ", "\n            ").replace("        <LinearLayout", "            <LinearLayout") + '''        </LinearLayout>
    </androidx.core.widget.NestedScrollView>

    <View
        android:layout_width="1dp"
        android:layout_height="match_parent"
        android:background="@color/dash_border" />

    <LinearLayout
        android:layout_width="0dp"
        android:layout_height="match_parent"
        android:layout_weight="1"
        android:orientation="vertical">

''' + header(False, 6) + '''
    <FrameLayout
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1">

    <androidx.core.widget.NestedScrollView
        android:id="@+id/scrollDash"
        android:layout_width="match_parent"
        android:layout_height="match_parent"
        android:fillViewport="true">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="wrap_content"
            android:orientation="vertical"
            android:paddingStart="10dp"
            android:paddingEnd="10dp"
            android:paddingBottom="10dp">
        <!-- Fila principal: RPM | tarjetas | velocidad -->
        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="236dp"
            android:baselineAligned="false"
            android:orientation="horizontal">

            ''' + gauge("gaugeRpm", '\n                android:layout_marginEnd="3dp"') + '''

            <LinearLayout
                android:layout_width="0dp"
                android:layout_height="match_parent"
                android:layout_weight="1.55"
                android:layout_marginStart="3dp"
                android:layout_marginEnd="3dp"
                android:orientation="vertical">
''' + row(["cardCoolant", "cardOil", "cardAmbient"], top=0, height="0dp\" android:layout_weight=\"1", inner_height="match_parent").replace("\n        ", "\n                ").replace("        <LinearLayout", "                <LinearLayout", 1) + \
    row(["cardBattery", "cardLoad", "cardThrottle"], top=6, height="0dp\" android:layout_weight=\"1", inner_height="match_parent").replace("\n        ", "\n                ").replace("        <LinearLayout", "                <LinearLayout", 1) + '''            </LinearLayout>

            ''' + gauge("gaugeSpeed", '\n                android:layout_marginStart="3dp"') + '''
        </LinearLayout>

        <!-- Segunda fila -->
''' + row(["cardMap", "cardEconomy", "cardStft", "cardLtft"]) + "\n" + \
    info_panel(True).replace("\n    ", "\n        ").replace("    <!--", "        <!--", 1) + "\n" + \
    footer(True).replace("\n    ", "\n        ").replace("    <!--", "        <!--", 1) + '''
        </LinearLayout>
    </androidx.core.widget.NestedScrollView>

        <include
            android:id="@+id/pageMap"
            layout="@layout/page_map"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone" />

        <include
            android:id="@+id/pageDiag"
            layout="@layout/page_diag"
            android:layout_width="match_parent"
            android:layout_height="match_parent"
            android:visibility="gone" />
    </FrameLayout>
    </LinearLayout>
</LinearLayout>
'''

with open(os.path.join(RES, "layout", "activity_main.xml"), "w", encoding="utf-8", newline="\n") as f:
    f.write(portrait)
with open(os.path.join(RES, "layout-land", "activity_main.xml"), "w", encoding="utf-8", newline="\n") as f:
    f.write(land)
print("ok")
