package com.gettogether.shared;

public final class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double WALKING_SPEED_KM_PER_HOUR = 5.0;
    private static final int MINUTES_PER_HOUR = 60;

    private GeoUtils() {
    }

    /** Great-circle distance between two points given in degrees. */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double latitudeDelta = Math.toRadians(lat2 - lat1);
        double longitudeDelta = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(latitudeDelta / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(longitudeDelta / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /** Whole minutes needed to walk the distance at 5 km/h, rounded up. */
    public static int walkingMinutes(double km) {
        return (int) Math.ceil(km / WALKING_SPEED_KM_PER_HOUR * MINUTES_PER_HOUR);
    }
}
