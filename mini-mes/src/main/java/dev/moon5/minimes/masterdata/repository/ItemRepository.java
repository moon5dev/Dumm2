package dev.moon5.minimes.masterdata.repository;

import dev.moon5.minimes.masterdata.domain.Item;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ItemRepository extends JpaRepository<Item, Long> {

    Optional<Item> findByCode(String code);

}
