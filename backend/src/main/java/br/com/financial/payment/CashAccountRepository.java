package br.com.financial.payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CashAccountRepository extends JpaRepository<CashAccountModel, UUID> {

  List<CashAccountModel> findAllByOrderByNameAsc();

  List<CashAccountModel> findByActiveOrderByNameAsc(boolean active);

  Optional<CashAccountModel> findByNameIgnoreCase(String name);
}
