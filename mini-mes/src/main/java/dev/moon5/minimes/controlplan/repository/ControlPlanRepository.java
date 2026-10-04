package dev.moon5.minimes.controlplan.repository;

import dev.moon5.minimes.controlplan.domain.ControlPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ControlPlanRepository extends JpaRepository<ControlPlan, Long> {

    List<ControlPlan> findByItemCodeOrderByCodeAscRevisionDesc(String itemCode);

}
