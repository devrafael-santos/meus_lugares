package com.example.meus_lugares;

import java.util.Locale;

public final class GeoUtils {

    private static final double RAIO_TERRA_KM = 6371.0;

    private GeoUtils() {
    }

    public static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(radLat1) * Math.cos(radLat2)
                * Math.sin(dLng / 2.0) * Math.sin(dLng / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return RAIO_TERRA_KM * c;
    }

    public static String formatarCoordenada(double valor) {
        return String.format(Locale.US, "%.6f", valor);
    }

    public static String formatarDistancia(double km) {
        if (km < 1.0) {
            long metros = Math.round(km * 1000.0);
            return metros + " m";
        }
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f km", km);
    }
}
