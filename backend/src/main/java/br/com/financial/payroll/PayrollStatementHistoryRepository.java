package br.com.financial.payroll;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayrollStatementHistoryRepository
    extends JpaRepository<PayrollStatementHistoryModel, UUID> {}
