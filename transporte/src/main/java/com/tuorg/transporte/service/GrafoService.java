package com.tuorg.transporte.service;

import org.springframework.data.neo4j.core.Neo4jClient;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class GrafoService {

    private final Neo4jClient neo4j;

    public GrafoService(Neo4jClient neo4j) {
        this.neo4j = neo4j;
    }

    static class Edge {
        final String to;
        final int tiempo;
        final String linea;
        Edge(String to, int tiempo, String linea) {
            this.to = to;
            this.tiempo = tiempo;
            this.linea = linea == null ? "" : linea;
        }
    }

    public static class RutaResult {
        public final List<String> path;
        public final int tiempoTotal;
        public final int transbordos;
        public final List<String> lineas;
        public RutaResult(List<String> path, int tiempoTotal, int transbordos, List<String> lineas) {
            this.path = path; this.tiempoTotal = tiempoTotal; this.transbordos = transbordos; this.lineas = lineas;
        }
    }

    private Map<String, List<Edge>> buildAdj() {
        Collection<Map<String,Object>> rows = neo4j.query("""
            MATCH (a:Estacion)-[t:TRAMO]->(b:Estacion)
            RETURN a.id AS from, b.id AS to, t.tiempo AS tiempo, t.linea AS linea
        """).fetch().all();

        Map<String, List<Edge>> adj = new HashMap<>();
        for (Map<String,Object> r : rows) {
            String from  = Objects.toString(r.get("from"), "");
            String to    = Objects.toString(r.get("to"), "");
            int tiempo   = (r.get("tiempo") instanceof Number) ? ((Number) r.get("tiempo")).intValue() : 0;
            String linea = r.get("linea") == null ? "" : r.get("linea").toString();

            if (from.isBlank() || to.isBlank()) continue;

            adj.computeIfAbsent(from, k -> new ArrayList<>()).add(new Edge(to, tiempo, linea));
        }
        return adj;
    }

    /** BFS 0-1: minimiza transbordos (costo 0 si misma línea, 1 si cambio) */
    public RutaResult bfsMinTransbordos(String from, String to) {
        Map<String, List<Edge>> adj = buildAdj();
        if (!adj.containsKey(from) && !from.equals(to))
            return new RutaResult(List.of(), Integer.MAX_VALUE, Integer.MAX_VALUE, List.of());

        final String SEP = "::";
        final String NONE = "_";

        var key = (java.util.function.BiFunction<String,String,String>)( (node,linea) ->
            node + SEP + (linea == null || linea.isBlank() ? NONE : linea) );
        var nodeOfKey = (java.util.function.Function<String,String>)( k ->
            k.contains(SEP) ? k.substring(0, k.indexOf(SEP)) : k );
        var lineaOfKey = (java.util.function.Function<String,String>)( k ->
            k.contains(SEP) ? k.substring(k.indexOf(SEP)+SEP.length()) : NONE );

        Deque<String> dq = new ArrayDeque<>();
        Map<String,Integer> dist = new HashMap<>();
        Map<String,String> parent = new HashMap<>();
        Map<String,String> usedLine = new HashMap<>();

        String startKey = key.apply(from, NONE);
        dist.put(startKey, 0);
        dq.addFirst(startKey);

        String endKey = null;

        while (!dq.isEmpty()) {
            String curKey = dq.pollFirst();
            String curNode = nodeOfKey.apply(curKey);
            String curLinea = lineaOfKey.apply(curKey);
            int dcur = dist.get(curKey);

            if (curNode.equals(to)) { endKey = curKey; break; }

            for (Edge e : adj.getOrDefault(curNode, List.of())) {
                int w = (curLinea.equals(NONE) || curLinea.equals(e.linea)) ? 0 : 1;
                String nextKey = key.apply(e.to, e.linea);
                int cand = dcur + w;

                if (!dist.containsKey(nextKey) || cand < dist.get(nextKey)) {
                    dist.put(nextKey, cand);
                    parent.put(nextKey, curKey);
                    usedLine.put(nextKey, e.linea);
                    if (w == 0) dq.addFirst(nextKey); else dq.addLast(nextKey);
                }
            }
        }

        if (endKey == null)
            return new RutaResult(List.of(), Integer.MAX_VALUE, Integer.MAX_VALUE, List.of());

        List<String> nodes = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        String cur = endKey;
        while (cur != null) {
            nodes.add(nodeOfKey.apply(cur));
            String p = parent.get(cur);
            if (p != null) {
                String ln = usedLine.get(cur);
                if (ln != null && !ln.isBlank() && !ln.equals(NONE)) lines.add(ln);
            }
            cur = p;
        }
        Collections.reverse(nodes);
        Collections.reverse(lines);

        int trans = dist.get(endKey);
        return new RutaResult(nodes, 0, trans, lines);
    }

    /** Dijkstra: minimiza tiempo total */
    public RutaResult dijkstraMinTiempo(String from, String to) {
        Map<String, List<Edge>> adj = buildAdj();
        if (!adj.containsKey(from) && !from.equals(to))
            return new RutaResult(List.of(), Integer.MAX_VALUE, 0, List.of());

        Map<String,Integer> dist = new HashMap<>();
        Map<String,String> prev = new HashMap<>();
        Map<String,String> prevLinea = new HashMap<>();

        for (String v : adj.keySet()) dist.put(v, Integer.MAX_VALUE);
        dist.put(from, 0);

        PriorityQueue<String> pq = new PriorityQueue<>(Comparator.comparingInt(n -> dist.getOrDefault(n, Integer.MAX_VALUE)));
        pq.add(from);

        while (!pq.isEmpty()) {
            String u = pq.poll();
            if (u.equals(to)) break;

            int du = dist.getOrDefault(u, Integer.MAX_VALUE);
            if (du == Integer.MAX_VALUE) continue;

            for (Edge e : adj.getOrDefault(u, List.of())) {
                int cand = du + e.tiempo;
                if (cand < dist.getOrDefault(e.to, Integer.MAX_VALUE)) {
                    dist.put(e.to, cand);
                    prev.put(e.to, u);
                    prevLinea.put(e.to, e.linea);
                    pq.remove(e.to);
                    pq.add(e.to);
                }
            }
        }

        if (dist.getOrDefault(to, Integer.MAX_VALUE) == Integer.MAX_VALUE)
            return new RutaResult(List.of(), Integer.MAX_VALUE, 0, List.of());

        List<String> path = new ArrayList<>();
        List<String> lineas = new ArrayList<>();
        for (String at = to; at != null; at = prev.get(at)) {
            path.add(at);
            if (prev.containsKey(at)) lineas.add(prevLinea.get(at));
        }
        Collections.reverse(path);
        Collections.reverse(lineas);

        int trans = 0;
        for (int i = 1; i < lineas.size(); i++)
            if (!Objects.equals(lineas.get(i), lineas.get(i - 1))) trans++;

        return new RutaResult(path, dist.get(to), trans, lineas);
    }
    /* ========= DFS (búsqueda en profundidad) sobre grafo dirigido ========= */
public Map<String, Object> dfs(String start) {
    Map<String, List<Edge>> adj = buildAdj();

    if (start == null || start.isBlank() || (!adj.containsKey(start) && !start.equals(""))) {
        // si el start no existe como origen, intentamos arrancar desde algún nodo presente
        if (adj.isEmpty()) return Map.of(
            "criterio","dfs",
            "recorrido", List.of(),
            "nodosVisitados", 0
        );
        // tomamos cualquiera como comienzo
        start = adj.keySet().iterator().next();
    }

    Set<String> visited = new LinkedHashSet<>();
    Deque<String> stack = new ArrayDeque<>();
    stack.push(start);

    // Como puede haber nodos que sólo aparezcan como destino, los vamos descubriendo al recorrer
    while (!stack.isEmpty()) {
        String u = stack.pop();
        if (!visited.add(u)) continue;
        // Apilamos vecinos en orden inverso para visitar primero los de menor tiempo / nombre (opcional)
        List<Edge> nbrs = new ArrayList<>(adj.getOrDefault(u, List.of()));
        // un criterio estable para que sea determinista: tiempo asc, luego nombre
        nbrs.sort(Comparator.<Edge>comparingInt(e -> e.tiempo).thenComparing(e -> e.to));
        Collections.reverse(nbrs); // porque usamos stack (LIFO)
        for (Edge e : nbrs) stack.push(e.to);
    }

    return Map.of(
        "criterio", "dfs",
        "start", start,
        "recorrido", new ArrayList<>(visited),
        "nodosVisitados", visited.size()
    );
}

/* ========= MST (Prim) sobre grafo NO dirigido =========
   Usamos el menor peso entre A->B y B->A para cada par.
   Si no se especifica 'start', se elige cualquiera de los nodos presentes.
*/
public Map<String,Object> mstPrim(String start) {
    Map<String, List<Edge>> dir = buildAdj();

    // Construimos adjacencia NO dirigida con el menor peso entre ambos sentidos
    Map<String, Map<String,Integer>> undirected = new HashMap<>();
    Set<String> nodes = new HashSet<>();

    for (var entry : dir.entrySet()) {
        String a = entry.getKey();
        nodes.add(a);
        for (Edge e : entry.getValue()) {
            String b = e.to; nodes.add(b);
            int w = e.tiempo;

            undirected.computeIfAbsent(a, k -> new HashMap<>());
            undirected.computeIfAbsent(b, k -> new HashMap<>());

            // guardamos el menor peso en ambos sentidos
            undirected.get(a).put(b, Math.min(undirected.get(a).getOrDefault(b, Integer.MAX_VALUE), w));
            undirected.get(b).put(a, Math.min(undirected.get(b).getOrDefault(a, Integer.MAX_VALUE), w));
        }
    }

    if (nodes.isEmpty()) {
        return Map.of("criterio","mst-prim","edges", List.of(), "nodos", 0, "costoTotal", 0);
    }

    // Elegimos start si es válido, si no cualquiera
    if (start == null || start.isBlank() || !nodes.contains(start)) {
        start = nodes.iterator().next();
    }

    Set<String> visited = new HashSet<>();
    List<Map<String,Object>> mstEdges = new ArrayList<>();
    int total = 0;

    // PQ de (w, u, v) con v = nuevo nodo
    class Item {
        int w; String u; String v;
        Item(int w, String u, String v) { this.w=w; this.u=u; this.v=v; }
    }
    PriorityQueue<Item> pq = new PriorityQueue<>(Comparator.comparingInt(i -> i.w));

    // función para empujar aristas salientes del nodo x hacia no visitados
    java.util.function.Consumer<String> pushEdges = (String x) -> {
        for (var ent : undirected.getOrDefault(x, Map.of()).entrySet()) {
            String y = ent.getKey(); int w = ent.getValue();
            if (!visited.contains(y)) pq.add(new Item(w, x, y));
        }
    };

    visited.add(start);
    pushEdges.accept(start);

    while (visited.size() < nodes.size() && !pq.isEmpty()) {
        Item it = pq.poll();
        if (visited.contains(it.v)) continue; // descarte perezoso

        // tomamos esta arista al MST
        visited.add(it.v);
        mstEdges.add(Map.of("from", it.u, "to", it.v, "tiempo", it.w));
        total += it.w;

        // agregamos nuevas aristas desde el nodo incorporado
        pushEdges.accept(it.v);
    }

    // Si el grafo no es conexo, Prim arma un bosque (tomamos lo que se pudo conectar desde 'start')
    return Map.of(
        "criterio", "mst-prim",
        "start", start,
        "edges", mstEdges,
        "nodosConectados", visited.size(),
        "nodosTotales", nodes.size(),
        "costoTotal", total,
        "aristasSeleccionadas", mstEdges.size()
    );
}
/* ========= Greedy Set Cover: líneas que cubren más barrios =========
   Construye linea -> {barrios} y elige vorazmente la línea que cubre
   más barrios aún descubiertos, hasta cubrir todos o no mejorar.
*/
public Map<String,Object> greedyLineasCubrenBarrios() {
    // 1) Traer aristas
    Map<String, List<Edge>> dir = buildAdj();

    // 2) Mapeos auxiliares
    //    Para barrios por estación, pedimos a Neo4j directamente (más robusto)
    Collection<Map<String,Object>> estaciones = neo4j.query("""
        MATCH (e:Estacion) RETURN e.id AS id, e.barrio AS barrio
    """).fetch().all();

    Map<String,String> barrioDeEst = new HashMap<>();
    Set<String> todosBarrios = new HashSet<>();
    for (Map<String,Object> r : estaciones) {
        String id = Objects.toString(r.get("id"), "");
        String barrio = Objects.toString(r.get("barrio"), "");
        if (!id.isBlank() && !barrio.isBlank()) {
            barrioDeEst.put(id, barrio);
            todosBarrios.add(barrio);
        }
    }

    // 3) Construir linea -> barrios
    Map<String, Set<String>> lineaBarrios = new HashMap<>();
    // cuenta barrio tanto de origen como de destino
    dir.forEach((from, edges) -> {
        String bFrom = barrioDeEst.get(from);
        for (Edge e : edges) {
            String bTo = barrioDeEst.get(e.to);
            String ln = (e.linea == null ? "" : e.linea);
            if (ln.isBlank()) continue;
            lineaBarrios.computeIfAbsent(ln, k -> new HashSet<>());
            if (bFrom != null && !bFrom.isBlank()) lineaBarrios.get(ln).add(bFrom);
            if (bTo   != null && !bTo.isBlank())   lineaBarrios.get(ln).add(bTo);
        }
    });

    // 4) Greedy
    Set<String> cubiertos = new HashSet<>();
    List<Map<String,Object>> seleccion = new ArrayList<>();

    while (cubiertos.size() < todosBarrios.size()) {
        String mejorLinea = null;
        int mejorGain = 0;
        Set<String> mejorCubre = Set.of();

        for (var ent : lineaBarrios.entrySet()) {
            String ln = ent.getKey();
            Set<String> cubre = new HashSet<>(ent.getValue());
            cubre.removeAll(cubiertos); // barrios nuevos que aporta esta línea
            int gain = cubre.size();
            if (gain > mejorGain) { mejorGain = gain; mejorLinea = ln; mejorCubre = cubre; }
        }

        if (mejorLinea == null || mejorGain == 0) break; // no mejora
        cubiertos.addAll(mejorCubre);
        seleccion.add(Map.of("linea", mejorLinea, "nuevosBarrios", mejorCubre, "gain", mejorGain));
        // opción: remover esa línea del mapa para no re-elegirla
        lineaBarrios.remove(mejorLinea);
    }

    return Map.of(
        "criterio", "greedy-set-cover-lineas-barrios",
        "barriosTotales", todosBarrios.size(),
        "barriosCubiertos", cubiertos.size(),
        "lineasElegidas", seleccion.size(),
        "seleccion", seleccion,
        "barriosNoCubiertos", diff(todosBarrios, cubiertos)
    );
}

private static Set<String> diff(Set<String> a, Set<String> b) {
    Set<String> res = new HashSet<>(a); res.removeAll(b); return res;
}
/* ========= Divide & Vencerás: QuickSort / MergeSort ========= */
public Map<String,Object> ordenarLlegadas(List<Integer> arr, String algo) {
    if (arr == null) arr = List.of();
    List<Integer> data = new ArrayList<>(arr);
    long t0 = System.nanoTime();
    if ("quick".equalsIgnoreCase(algo)) quicksort(data, 0, data.size()-1);
    else mergesort(data, 0, data.size()-1, new ArrayList<>(Collections.nCopies(data.size(), 0)));
    long t1 = System.nanoTime();
    return Map.of("criterio","divide-venceras-sort","algo", (algo==null?"merge":algo),
                  "inputSize", arr.size(),"tiempoNs", (t1-t0),"resultado", data);
}

private static void quicksort(List<Integer> a, int l, int r) {
    if (l >= r) return;
    int i = l, j = r, p = a.get((l+r)/2);
    while (i <= j) {
        while (a.get(i) < p) i++;
        while (a.get(j) > p) j--;
        if (i <= j) { int tmp=a.get(i); a.set(i,a.get(j)); a.set(j,tmp); i++; j--; }
    }
    if (l < j) quicksort(a, l, j);
    if (i < r) quicksort(a, i, r);
}
private static void mergesort(List<Integer> a, int l, int r, List<Integer> tmp) {
    if (l >= r) return;
    int m = (l+r)/2;
    mergesort(a, l, m, tmp);
    mergesort(a, m+1, r, tmp);
    int i=l, j=m+1, k=l;
    while (i<=m || j<=r) {
        if (j>r || (i<=m && a.get(i) <= a.get(j))) tmp.set(k++, a.get(i++));
        else tmp.set(k++, a.get(j++));
    }
    for (int t=l; t<=r; t++) a.set(t, tmp.get(t));
}



}
