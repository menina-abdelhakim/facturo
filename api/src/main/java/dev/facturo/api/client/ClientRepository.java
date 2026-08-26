package dev.facturo.api.client;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientRepository extends JpaRepository<Client, Long> {

	List<Client> findAllByOrderByNameAsc();

	boolean existsBySiret(String siret);
}
