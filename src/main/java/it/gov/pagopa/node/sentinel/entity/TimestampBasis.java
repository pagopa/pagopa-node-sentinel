package it.gov.pagopa.node.sentinel.entity;

/** Origin of the time of a transition. */
public enum TimestampBasis {
  /** Time carried by the source event. */
  SOURCE_EVENT,
  /** Time carried by a synchronous source. */
  SOURCE_SYNC,
  /** State inferred from the FSM, time unknown until a late event corrects it. */
  INFERRED,
  /** State recorded by an anomaly, without time. */
  ANOMALY
}

