package com.supplytrace.geo;

import java.io.IOException;
import java.util.HashSet;
import java.util.Optional;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.prep.PreparedGeometry;
import org.locationtech.jts.geom.prep.PreparedGeometryFactory;
import org.locationtech.jts.index.strtree.STRtree;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.geojson.GeoJsonReader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProvinceIndex {
  public record Province(String code, String name, String boundaryVersion) {}

  private record Entry(Province province, PreparedGeometry geometry) {}

  private final STRtree index = new STRtree();
  private final GeometryFactory geometries = new GeometryFactory();
  private final int size;

  public ProvinceIndex() throws IOException, ParseException {
    var codes = new HashSet<String>();
    try (var input = new ClassPathResource("geo/vn_provinces.geojson").getInputStream()) {
      var root = new ObjectMapper().readTree(input);
      for (var feature : root.path("features")) {
        var properties = feature.path("properties");
        var province =
            new Province(
                properties.path("code").asString(),
                properties.path("name").asString(),
                properties.path("boundary_version").asString());
        if (province.code().isBlank() || !codes.add(province.code()))
          throw new IllegalStateException("Missing/duplicate province code");
        var geometry = new GeoJsonReader().read(feature.path("geometry").toString());
        if (geometry.isEmpty() || !geometry.isValid())
          throw new IllegalStateException("Invalid boundary: " + province.code());
        index.insert(
            geometry.getEnvelopeInternal(),
            new Entry(province, PreparedGeometryFactory.prepare(geometry)));
      }
    }
    size = codes.size();
    if (size != 63)
      throw new IllegalStateException("Historical demo boundary dataset must contain 63 areas");
    index.build();
  }

  public int size() {
    return size;
  }

  public java.util.List<org.locationtech.jts.geom.Polygon> matchingPolygons(String q) {
    if (q == null || q.trim().length() < 2) return java.util.List.of();
    var result = new java.util.ArrayList<org.locationtech.jts.geom.Polygon>();
    String search = q.trim().toLowerCase(java.util.Locale.ROOT);
    int matchingProvinces = 0;
    for (Object candidate :
        index.query(new org.locationtech.jts.geom.Envelope(-180, 180, -90, 90))) {
      Entry entry = (Entry) candidate;
      if (!entry.province().name().toLowerCase(java.util.Locale.ROOT).contains(search)) continue;
      if (++matchingProvinces > 5) return java.util.List.of();
      var geometry = entry.geometry().getGeometry();
      for (int n = 0; n < geometry.getNumGeometries(); n++)
        if (geometry.getGeometryN(n) instanceof org.locationtech.jts.geom.Polygon polygon) {
          result.add(polygon);
          if (result.size() > 20) return java.util.List.of();
        }
    }
    return java.util.List.copyOf(result);
  }

  public Optional<Province> lookup(double latitude, double longitude) {
    if (!Double.isFinite(latitude)
        || !Double.isFinite(longitude)
        || latitude < -90
        || latitude > 90
        || longitude < -180
        || longitude > 180)
      throw new IllegalArgumentException("Coordinates are outside WGS84 bounds");
    var point = geometries.createPoint(new Coordinate(longitude, latitude));
    Province selected = null;
    for (Object candidate : index.query(point.getEnvelopeInternal())) {
      Entry entry = (Entry) candidate;
      if (entry.geometry().covers(point)
          && (selected == null || entry.province().code().compareTo(selected.code()) < 0))
        selected = entry.province();
    }
    return Optional.ofNullable(selected);
  }
}
