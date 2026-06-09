# Redis Proximity Search — Java

A Java program demonstrating Redis geospatial commands for proximity-based member lookup. Uses a food-delivery scenario: 10 drivers are scattered across San Francisco, and the program finds which drivers are nearest to a customer's location.

## What it demonstrates

| Redis Command | Purpose |
|---|---|
| `GEOADD` | Store a member with longitude/latitude (encoded as a geohash) |
| `GEOSEARCH FROMLONLAT BYRADIUS ASC` | Find all members within X km of a point, nearest first |
| `GEOSEARCH ... COUNT N` | Limit results to the N nearest members |
| `GEODIST` | Exact distance between any two stored members (km or miles) |
| `GEOPOS` | Retrieve the stored coordinates of a member |

## Sample Output

```
============================================================
  Redis Proximity Search — Food Delivery Demo
============================================================

📦 Seeding driver locations into Redis...
   Driver               Longitude    Latitude
   ----------------------------------------------
   driver:alice         -122.4194    37.7749
   driver:bob           -122.4312    37.7831
   ...
   → 10 drivers stored

📍 Customer location: (-122.4185, 37.7750) — near Union Square

🔍 Drivers within 2.0 km  [GEOSEARCH FROMLONLAT BYRADIUS ASC]
   Driver               Distance     Longitude      Latitude
   driver:alice         0.080 km     -122.4194      37.7749
   driver:jack          0.404 km     -122.4231      37.7749
   driver:carol         1.396 km     -122.4089      37.7850
   driver:bob           1.435 km     -122.4312      37.7831
   driver:dave          1.707 km     -122.3999      37.7706
   → 5 driver(s) found

🏆 Top 3 nearest drivers  [GEOSEARCH FROMLONLAT BYRADIUS COUNT ASC]
   #1  driver:alice          0.080 km away
   #2  driver:jack           0.404 km away
   #3  driver:carol          1.396 km away

📏 Distance between drivers  [GEODIST]
   driver:alice  ↔  driver:henry
   Distance: 6.924 km  /  4.303 miles

🗺️  Stored coordinates  [GEOPOS]
   driver:alice → lon: -122.419402, lat: 37.774900
```

## How Redis Geo works internally

Redis stores coordinates as a 52-bit geohash inside a sorted set. The score is the geohash, which means:
- Nearby points have similar scores → range queries are efficient
- No separate index needed — the sorted set *is* the spatial index
- `GEOSEARCH` runs in **O(N + log M)** where N is results returned and M is total members

## Prerequisites

- Java 17+
- Maven 3.6+
- Redis 6.2+ running on `localhost:6379`

## Running Redis with Docker

```bash
docker run -d --name redis -p 6379:6379 redis:7-alpine
```

## Build and run

```bash
mvn package -DskipTests
java -jar target/redis-geo-search-1.0.jar
```

## Stack

| Layer | Technology |
|---|---|
| Language | Java 17 |
| Redis client | Jedis 5.1.0 |
| Build | Maven (maven-shade-plugin for fat jar) |
| Redis | 7.x (Docker) |
