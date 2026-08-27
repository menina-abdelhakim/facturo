package dev.facturo.api.invoice;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

	@Query("select i from Invoice i join fetch i.client order by i.number desc")
	List<Invoice> findAllWithClient();

	/**
	 * Liste filtrée. Chaque critère est neutralisé quand il est absent, ce qui
	 * évite de multiplier les méthodes ou de bâtir du SQL à la main.
	 *
	 * <p>La recherche porte sur le numéro et le nom du client, en insensible à la
	 * casse : c'est par l'un ou l'autre qu'on retrouve une facture.
	 *
	 * <p>Le terme vide remplace le null : avec un paramètre nul, PostgreSQL ne
	 * peut pas inférer le type et le pilote l'envoie en {@code bytea}, ce qui fait
	 * échouer {@code lower()}. Une chaîne vide est toujours typée.
	 */
	@Query("""
			select i from Invoice i join fetch i.client c
			where (:status is null or i.status = :status)
			  and (:clientId is null or c.id = :clientId)
			  and (:term = ''
			       or lower(i.number) like lower(concat('%', :term, '%'))
			       or lower(c.name) like lower(concat('%', :term, '%')))
			order by i.number desc
			""")
	List<Invoice> search(
			@Param("status") InvoiceStatus status,
			@Param("clientId") Long clientId,
			@Param("term") String term);

	@Query("select i from Invoice i join fetch i.client left join fetch i.lines where i.id = :id")
	Optional<Invoice> findByIdWithLines(@Param("id") Long id);

	List<Invoice> findByClientIdOrderByNumberDesc(Long clientId);

	boolean existsByClientId(Long clientId);
}
