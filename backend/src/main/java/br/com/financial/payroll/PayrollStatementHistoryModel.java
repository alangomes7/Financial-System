package br.com.financial.payroll;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payroll_statement_history")
public class PayrollStatementHistoryModel {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "company_id", nullable = false, updatable = false)
  private UUID companyId;

  @Column(name = "period_id", nullable = false)
  private UUID periodId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PayrollStatementAction action;

  @Column(name = "actor_id", nullable = false)
  private UUID actorId;

  private String details;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  protected PayrollStatementHistoryModel() {}

  public PayrollStatementHistoryModel(
      UUID companyId, UUID periodId, PayrollStatementAction action, UUID actorId, String details) {
    this.companyId = companyId;
    this.periodId = periodId;
    this.action = action;
    this.actorId = actorId;
    this.details = details;
  }
}
