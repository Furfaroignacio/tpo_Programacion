package com.tuorg.transporte.domain;
    
import org.springframework.data.neo4j.core.schema.*;
import java.util.*;

@Node("Estacion")
public class Estacion {
  @Id
  private String id;
  private String nombre;
  private String barrio;

  @Relationship(type = "TRAMO", direction = Relationship.Direction.OUTGOING)
  private List<Tramo> tramos = new ArrayList<>();

  public Estacion() {}
  public Estacion(String id, String nombre, String barrio) {
    this.id = id; this.nombre = nombre; this.barrio = barrio;
  }

  public String getId() { return id; }
  public String getNombre() { return nombre; }
  public String getBarrio() { return barrio; }
  public List<Tramo> getTramos() { return tramos; }
}
