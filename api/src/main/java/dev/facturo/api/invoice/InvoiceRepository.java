package dev.facturo.api.invoice;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

	@Query("select i from Invoice i join fetch i.client order by i.number desc")
	List<Invoice> findAllWithClient();

	@Query("select i from Invoice i join fetch i.client left join fetch i.lines where i.id = :id")
	Optional<Invoice> findByIdWithLines(@Param("id") Long id);

	List<Invoice> findByClientIdOrderByNumberDesc(Long clientId);

	boolean existsByClientId(Long clientId);
}
