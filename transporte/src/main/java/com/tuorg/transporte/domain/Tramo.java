package com.tuorg.transporte.domain;

import org.springframework.data.neo4j.core.schema.*;

@RelationshipProperties
public class Tramo {
  @Id @GeneratedValue
  private Long id;
  private Integer tiempo;
  private String linea;

  @TargetNode
  private Estacion destino;

  public Tramo() {}
  public Tramo(Integer tiempo, String linea, Estacion destino) {
    this.tiempo = tiempo; this.linea = linea; this.destino = destino;
  }

  public Long getId() { return id; }
  public Integer getTiempo() { return tiempo; }
  public String getLinea() { return linea; }
  public Estacion getDestino() { return destino; }
}
