package br.com.financial.customer;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface CustomerRepository extends JpaRepository<CustomerModel, UUID> {

  boolean existsByCpf(String cpf);

  boolean existsByCpfAndIdNot(String cpf, UUID id);

  @Query(
      """
      SELECT c FROM CustomerModel c
      WHERE (:active IS NULL OR c.active = :active)
        AND (
          :search IS NULL
          OR LOWER(c.colaborador) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%'))
          OR (c.cpf IS NOT NULL AND LOWER(c.cpf) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
          OR (c.emailGoogleDrive IS NOT NULL AND LOWER(c.emailGoogleDrive) LIKE LOWER(CONCAT('%', CAST(:search AS String), '%')))
        )
      """)
  Page<CustomerModel> searchCustomers(
      @Param("search") String search, @Param("active") Boolean active, Pageable pageable);
}
