package br.com.financial.expense;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExpenseAttachmentRepository extends JpaRepository<ExpenseAttachmentModel, UUID> {

  List<ExpenseAttachmentModel> findByCompanyIdAndExpenseIdOrderByCreatedAtDesc(
      UUID companyId, UUID expenseId);

  Optional<ExpenseAttachmentModel> findByIdAndExpenseIdAndCompanyId(
      UUID id, UUID expenseId, UUID companyId);
}
