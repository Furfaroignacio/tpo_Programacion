package com.tuorg.transporte.repo;

import com.tuorg.transporte.domain.Estacion;
import org.springframework.data.neo4j.repository.Neo4jRepository;
import org.springframework.data.neo4j.repository.query.Query;

import java.util.*;

public interface EstacionRepository extends Neo4jRepository<Estacion, String> {

  @Query("MATCH (e:Estacion) RETURN e ORDER BY e.nombre")
  List<Estacion> findAllStations();

  @Query("""
    MATCH (e:Estacion {id: $id})-[t:TRAMO]->(n:Estacion)
    RETURN e, collect(t), collect(n)
  """)
  Optional<Estacion> findWithNeighbors(String id);
}
