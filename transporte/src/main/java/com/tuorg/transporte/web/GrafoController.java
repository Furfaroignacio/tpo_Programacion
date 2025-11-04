package com.tuorg.transporte.web;

import com.tuorg.transporte.domain.Estacion;
import com.tuorg.transporte.repo.EstacionRepository;
import com.tuorg.transporte.service.GrafoService;
import com.tuorg.transporte.service.GrafoService.RutaResult;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
@CrossOrigin
public class GrafoController {

  private final EstacionRepository repo;
  private final GrafoService service;

  public GrafoController(EstacionRepository repo, GrafoService service) {
    this.repo = repo; this.service = service;
  }

  @GetMapping("/health")
  public Map<String,Object> health() {
    return Map.of("status","ok");
  }

  @GetMapping("/estaciones")
  public List<Estacion> estaciones() {
    return repo.findAllStations();
  }

  @GetMapping("/estaciones/{id}")
  public ResponseEntity<Estacion> estacion(@PathVariable String id) {
    return repo.findWithNeighbors(id)
        .map(ResponseEntity::ok)
        .orElse(ResponseEntity.notFound().build());
  }

  @GetMapping("/ruta/bfs-transbordos")
  public ResponseEntity<Map<String,Object>> bfs(@RequestParam String from, @RequestParam String to) {
    RutaResult r = service.bfsMinTransbordos(from, to);
    if (r.path.isEmpty() || r.transbordos==Integer.MAX_VALUE) return ResponseEntity.notFound().build();
    return ResponseEntity.ok(Map.of(
        "criterio","minTransbordos",
        "path", r.path,
        "transbordos", r.transbordos,
        "lineas", r.lineas
    ));
  }

  @GetMapping("/ruta/dijkstra-tiempo")
  public ResponseEntity<Map<String,Object>> dijkstra(@RequestParam String from, @RequestParam String to) {
    RutaResult r = service.dijkstraMinTiempo(from, to);
    if (r.path.isEmpty() || r.tiempoTotal==Integer.MAX_VALUE) return ResponseEntity.notFound().build();
    return ResponseEntity.ok(Map.of(
        "criterio","minTiempo",
        "path", r.path,
        "tiempoTotal", r.tiempoTotal,
        "transbordos", r.transbordos,
        "lineas", r.lineas
    ));
  }
  // DFS: /api/grafo/dfs?start=A   (start es opcional)
@GetMapping("/grafo/dfs")
public Map<String,Object> dfs(@RequestParam(required = false) String start) {
  return service.dfs(start);
}

// Prim: /api/red/mst-prim?start=A   (start es opcional)
@GetMapping("/red/mst-prim")
public Map<String,Object> mstPrim(@RequestParam(required = false) String start) {
  return service.mstPrim(start);
}
// Greedy: cubrir barrios con pocas líneas
@GetMapping("/analitica/greedy-lineas-barrios")
public Map<String,Object> greedyLineas() {
  return service.greedyLineasCubrenBarrios();
}
// Divide & Vencerás: ordenar lista de tiempos (minutos) con quick/merge
@PostMapping("/utils/sort")
public Map<String,Object> sort(@RequestBody Map<String,Object> body) {
  @SuppressWarnings("unchecked")
  List<Integer> arr = (List<Integer>) body.getOrDefault("arrivals", List.of());
  String algo = Objects.toString(body.get("algo"), "merge"); // "quick" o "merge"
  return service.ordenarLlegadas(arr, algo);
}


}
