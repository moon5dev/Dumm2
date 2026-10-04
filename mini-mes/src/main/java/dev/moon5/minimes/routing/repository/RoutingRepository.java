package dev.moon5.minimes.routing.repository;

import dev.moon5.minimes.routing.domain.Routing;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RoutingRepository extends JpaRepository<Routing, Long> {

    List<Routing> findByCodeOrderByRevisionDesc(String code);

    Optional<Routing> findByCodeAndRevision(String code, int revision);

}
