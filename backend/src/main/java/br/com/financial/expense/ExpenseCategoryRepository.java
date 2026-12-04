package br.com.financial.expense;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategoryModel, UUID> {

  List<ExpenseCategoryModel> findAllByCompanyIdOrderByNameAsc(UUID companyId);

  List<ExpenseCategoryModel> findByCompanyIdAndActiveOrderByNameAsc(UUID companyId, boolean active);

  Optional<ExpenseCategoryModel> findByCompanyIdAndNameIgnoreCase(UUID companyId, String name);

  Optional<ExpenseCategoryModel> findByIdAndCompanyId(UUID id, UUID companyId);
}
