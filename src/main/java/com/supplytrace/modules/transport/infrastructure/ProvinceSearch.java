package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.geo.ProvinceIndex;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.locationtech.jts.geom.*;
import org.springframework.stereotype.Component;

/** Uses the same historical boundaries as GPS, including multipolygons and holes. */
@Component
@RequiredArgsConstructor
public class ProvinceSearch {
  private final ProvinceIndex provinces;

  public String predicate(String snapshot, String q, Map<String, Object> args, String prefix) {
    var alternatives = new ArrayList<String>();
    int number = 0;
    String point =
        "point(("
            + snapshot
            + "->>'longitude')::double precision,("
            + snapshot
            + "->>'latitude')::double precision)";
    for (Polygon polygon : provinces.matchingPolygons(q)) {
      String key = prefix + number++;
      args.put(key, ring(polygon.getExteriorRing()));
      String condition = "cast(:" + key + " as polygon) @> " + point;
      for (int h = 0; h < polygon.getNumInteriorRing(); h++) {
        key = prefix + number++;
        args.put(key, ring(polygon.getInteriorRingN(h)));
        condition += " and not (cast(:" + key + " as polygon) @> " + point + ")";
      }
      alternatives.add("(" + condition + ")");
    }
    return alternatives.isEmpty()
        ? "false"
        : "("
            + snapshot
            + "->>'latitude' is not null and "
            + snapshot
            + "->>'longitude' is not null and ("
            + String.join(" or ", alternatives)
            + "))";
  }

  private String ring(LineString ring) {
    return Arrays.stream(ring.getCoordinates())
        .map(c -> "(" + Double.toString(c.x) + "," + Double.toString(c.y) + ")")
        .collect(Collectors.joining(",", "(", ")"));
  }
}
