package br.com.financial.reservation.entity;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Unified lifecycle of a Reservation. A "Salle" is not a separate entity: it is the {@link #SALLE}
 * stage of the same reservation record, reached only through a manual status change.
 */
public enum ReservationStatus {
  PENDING,
  CONFIRMED,
  SALLE,
  CANCELLED;

  private static final Map<ReservationStatus, Set<ReservationStatus>> ALLOWED_TRANSITIONS =
      Map.of(
          PENDING, EnumSet.of(CONFIRMED, SALLE, CANCELLED),
          CONFIRMED, EnumSet.of(SALLE, CANCELLED),
          SALLE, EnumSet.of(CANCELLED),
          CANCELLED, EnumSet.noneOf(ReservationStatus.class));

  public boolean canTransitionTo(ReservationStatus target) {
    return target != null && ALLOWED_TRANSITIONS.get(this).contains(target);
  }

  public Set<ReservationStatus> allowedTransitions() {
    return EnumSet.copyOf(
        ALLOWED_TRANSITIONS.get(this).isEmpty()
            ? EnumSet.noneOf(ReservationStatus.class)
            : ALLOWED_TRANSITIONS.get(this));
  }

  /** Terminal stages: no edits, payments or further transitions are allowed. */
  public boolean isTerminal() {
    return this == CANCELLED;
  }

  /** Whether the record is at the Salle stage (Salle view). */
  public boolean isSalleStage() {
    return this == SALLE;
  }
}
