package dev.moon5.dumm2.mes;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ControlPlanRepository extends JpaRepository<ControlPlan, Long> {
    @Query("select p from ControlPlan p join fetch p.routing order by p.itemCode, p.revision desc")
    List<ControlPlan> findPlans();

    Optional<ControlPlan> findFirstByItemCodeAndStatusOrderByRevisionDesc(String itemCode, ControlPlan.Status status);
}
