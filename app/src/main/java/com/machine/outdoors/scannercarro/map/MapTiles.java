package com.machine.outdoors.scannercarro.map;

import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.util.MapTileIndex;

/** Fuentes de mosaicos sin llave de API. */
public final class MapTiles {

    private MapTiles() {}

    /** Esri usa el orden z/y/x. */
    private static final class EsriSource extends OnlineTileSourceBase {
        EsriSource(String name, String service, int maxZoom, String ext) {
            super(name, 1, maxZoom, 256, ext,
                    new String[]{"https://server.arcgisonline.com/ArcGIS/rest/services/" + service + "/MapServer/tile/"},
                    "Esri, Maxar, Earthstar Geographics");
        }

        @Override
        public String getTileURLString(long index) {
            return getBaseUrl() + MapTileIndex.getZoom(index) + "/" + MapTileIndex.getY(index) + "/" + MapTileIndex.getX(index);
        }
    }

    /** Satélite (Esri World Imagery). */
    public static final OnlineTileSourceBase SATELLITE = new EsriSource("EsriWorldImagery", "World_Imagery", 19, ".jpg");

    /** Nombres de lugares y límites sobre el satélite (transparente). */
    public static final OnlineTileSourceBase SATELLITE_LABELS =
            new EsriSource("EsriPlaces", "Reference/World_Boundaries_and_Places", 19, ".png");

    /** Calles en tema oscuro (CARTO, datos de OpenStreetMap). */
    public static final OnlineTileSourceBase DARK_STREETS = new XYTileSource("CartoDarkMatter", 1, 20, 256, ".png",
            new String[]{"https://a.basemaps.cartocdn.com/dark_all/", "https://b.basemaps.cartocdn.com/dark_all/",
                    "https://c.basemaps.cartocdn.com/dark_all/"},
            "© OpenStreetMap · © CARTO");

    /** Oscurece y desatura el satélite para que la ruta resalte, como en el diseño. */
    public static ColorMatrixColorFilter darkSatelliteFilter() {
        ColorMatrix sat = new ColorMatrix();
        sat.setSaturation(0.65f);
        float k = 0.55f;
        ColorMatrix dim = new ColorMatrix(new float[]{
                k, 0, 0, 0, 0,
                0, k * 1.05f, 0, 0, 2,
                0, 0, k, 0, 0,
                0, 0, 0, 1, 0});
        sat.postConcat(dim);
        return new ColorMatrixColorFilter(sat);
    }
}
