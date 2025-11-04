package com.tuorg.transporte.web;

import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/debug")
@CrossOrigin
public class DebugController {

  private final Neo4jClient neo4j;

  public DebugController(Neo4jClient neo4j) { this.neo4j = neo4j; }

  @GetMapping("/ping")
  public Map<String,Object> ping() {
    Integer one = neo4j.query("RETURN 1 AS ok").fetchAs(Integer.class).one().orElse(0);
    return Map.of("ok", one);
  }

  @GetMapping("/edges")
  public ResponseEntity<List<Map<String,Object>>> edges() {
    Collection<Map<String,Object>> rows = neo4j.query("""
        MATCH (a:Estacion)-[t:TRAMO]->(b:Estacion)
        RETURN a.id AS from, b.id AS to, t.tiempo AS tiempo, t.linea AS linea
      """).fetch().all();

    List<Map<String,Object>> out = new ArrayList<>();
    for (Map<String,Object> r : rows) {
      Map<String,Object> m = new HashMap<>();
      m.put("from",   Objects.toString(r.get("from"), ""));
      m.put("to",     Objects.toString(r.get("to"), ""));
      Object t = r.get("tiempo");
      m.put("tiempo", (t instanceof Number) ? ((Number) t).intValue() : null);
      m.put("linea",  r.get("linea") == null ? "" : r.get("linea").toString());
      out.add(m);
    }
    return ResponseEntity.ok(out);
  }
}
