package com.geosearch;

import redis.clients.jedis.GeoCoordinate;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.args.GeoUnit;
import redis.clients.jedis.params.GeoSearchParam;
import redis.clients.jedis.resps.GeoRadiusResponse;

import java.util.List;

/**
 * Proximity search using Redis Geo commands.
 *
 * Scenario: a food-delivery platform tracks driver locations and needs to
 * find the nearest available drivers when a customer places an order.
 *
 * Redis commands used:
 *   GEOADD   – store a member with longitude/latitude
 *   GEOSEARCH – find members within radius, sorted by distance
 *   GEODIST  – exact distance between two members
 *   GEOPOS   – retrieve stored coordinates of a member
 */
public class Main {

    // Redis key that holds all driver locations
    private static final String DRIVERS_KEY = "drivers:locations";

    // Scenario: drivers scattered around San Francisco
    private static final Object[][] DRIVERS = {
        // { name, longitude, latitude }
        { "driver:alice",   -122.4194,  37.7749 },  // Union Square
        { "driver:bob",     -122.4312,  37.7831 },  // Haight-Ashbury
        { "driver:carol",   -122.4089,  37.7850 },  // Mission District
        { "driver:dave",    -122.3999,  37.7706 },  // Potrero Hill
        { "driver:eve",     -122.4444,  37.7527 },  // Daly City border
        { "driver:frank",   -122.4800,  37.7637 },  // Sunset District
        { "driver:grace",   -122.4102,  37.8044 },  // Nob Hill
        { "driver:henry",   -122.3892,  37.8324 },  // Oakland (across bay)
        { "driver:iris",    -122.4561,  37.7694 },  // Inner Sunset
        { "driver:jack",    -122.4231,  37.7749 },  // Hayes Valley
    };

    public static void main(String[] args) {
        try (Jedis jedis = new Jedis("localhost", 6379)) {

            System.out.println("=".repeat(60));
            System.out.println("  Redis Proximity Search — Food Delivery Demo");
            System.out.println("=".repeat(60));

            // ── 1. Seed driver locations ──────────────────────────────
            seedDrivers(jedis);

            // ── 2. Customer places order at a specific location ───────
            double customerLon = -122.4185;
            double customerLat = 37.7750;
            System.out.printf("%n📍 Customer location: (%.4f, %.4f) — near Union Square%n",
                              customerLon, customerLat);

            // ── 3. Find all drivers within 2 km ───────────────────────
            findWithinRadius(jedis, customerLon, customerLat, 2.0);

            // ── 4. Find the 3 nearest drivers (any distance) ──────────
            findNearest(jedis, customerLon, customerLat, 3);

            // ── 5. Show exact distance to a specific driver ───────────
            showDistanceBetweenDrivers(jedis, "driver:alice", "driver:henry");

            // ── 6. Show stored coordinates of a driver ────────────────
            showCoordinates(jedis, "driver:alice");

            // Cleanup
            jedis.del(DRIVERS_KEY);
            System.out.println("\n✅ Done. Redis key cleaned up.");
        }
    }

    // ── Seed ──────────────────────────────────────────────────────────────────

    private static void seedDrivers(Jedis jedis) {
        jedis.del(DRIVERS_KEY);  // start clean

        System.out.println("\n📦 Seeding driver locations into Redis...");
        System.out.printf("   %-20s %-12s %-12s%n", "Driver", "Longitude", "Latitude");
        System.out.println("   " + "-".repeat(46));

        for (Object[] driver : DRIVERS) {
            String name = (String) driver[0];
            double lon  = (double) driver[1];
            double lat  = (double) driver[2];

            // GEOADD drivers:locations <lon> <lat> <member>
            jedis.geoadd(DRIVERS_KEY, lon, lat, name);
            System.out.printf("   %-20s %-12.4f %-12.4f%n", name, lon, lat);
        }

        System.out.printf("   → %d drivers stored%n", DRIVERS.length);
    }

    // ── Find within radius ────────────────────────────────────────────────────

    private static void findWithinRadius(Jedis jedis, double lon, double lat, double radiusKm) {
        System.out.printf("%n🔍 Drivers within %.1f km  [GEOSEARCH FROMLONLAT BYRADIUS ASC]%n", radiusKm);
        System.out.println("   " + "-".repeat(50));

        /*
         * GEOSEARCH drivers:locations
         *   FROMLONLAT <lon> <lat>
         *   BYRADIUS <radius> km
         *   ASC                      ← nearest first
         *   WITHCOORD WITHDIST       ← include coordinates and distance in reply
         */
        GeoSearchParam params = GeoSearchParam.geoSearchParam()
            .fromLonLat(lon, lat)
            .byRadius(radiusKm, GeoUnit.KM)
            .asc()
            .withCoord()
            .withDist();

        List<GeoRadiusResponse> results = jedis.geosearch(DRIVERS_KEY, params);

        if (results.isEmpty()) {
            System.out.println("   No drivers found within radius.");
            return;
        }

        System.out.printf("   %-20s %-12s %-14s %-14s%n", "Driver", "Distance", "Longitude", "Latitude");
        System.out.println("   " + "-".repeat(62));
        for (GeoRadiusResponse r : results) {
            System.out.printf("   %-20s %-12s %-14.4f %-14.4f%n",
                r.getMemberByString(),
                String.format("%.3f km", r.getDistance()),
                r.getCoordinate().getLongitude(),
                r.getCoordinate().getLatitude());
        }
        System.out.printf("   → %d driver(s) found%n", results.size());
    }

    // ── Find N nearest ────────────────────────────────────────────────────────

    private static void findNearest(Jedis jedis, double lon, double lat, int count) {
        System.out.printf("%n🏆 Top %d nearest drivers  [GEOSEARCH FROMLONLAT BYRADIUS COUNT ASC]%n", count);
        System.out.println("   " + "-".repeat(50));

        /*
         * Using a large radius (50 km) to cast a wide net, then COUNT limits results.
         * Alternatively use BYBOX for a bounding-box search.
         */
        GeoSearchParam params = GeoSearchParam.geoSearchParam()
            .fromLonLat(lon, lat)
            .byRadius(50, GeoUnit.KM)
            .asc()
            .count(count)
            .withDist();

        List<GeoRadiusResponse> results = jedis.geosearch(DRIVERS_KEY, params);

        int rank = 1;
        for (GeoRadiusResponse r : results) {
            System.out.printf("   #%d  %-20s  %.3f km away%n",
                rank++, r.getMemberByString(), r.getDistance());
        }
    }

    // ── Distance between two members ──────────────────────────────────────────

    private static void showDistanceBetweenDrivers(Jedis jedis, String member1, String member2) {
        System.out.printf("%n📏 Distance between drivers  [GEODIST]%n");
        System.out.println("   " + "-".repeat(50));

        // GEODIST drivers:locations <member1> <member2> km
        Double distKm = jedis.geodist(DRIVERS_KEY, member1, member2, GeoUnit.KM);
        Double distMi = jedis.geodist(DRIVERS_KEY, member1, member2, GeoUnit.MI);

        System.out.printf("   %s  ↔  %s%n", member1, member2);
        System.out.printf("   Distance: %.3f km  /  %.3f miles%n", distKm, distMi);
    }

    // ── Retrieve stored coordinates ───────────────────────────────────────────

    private static void showCoordinates(Jedis jedis, String member) {
        System.out.printf("%n🗺️  Stored coordinates  [GEOPOS]%n");
        System.out.println("   " + "-".repeat(50));

        // GEOPOS drivers:locations <member>
        List<GeoCoordinate> positions = jedis.geopos(DRIVERS_KEY, member);
        if (!positions.isEmpty() && positions.get(0) != null) {
            GeoCoordinate pos = positions.get(0);
            System.out.printf("   %s → lon: %.6f, lat: %.6f%n", member, pos.getLongitude(), pos.getLatitude());
        }
    }
}
