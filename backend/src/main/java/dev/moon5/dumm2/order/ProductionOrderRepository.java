package dev.moon5.dumm2.order;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrder, Long> {

    Optional<ProductionOrder> findByOrderNo(String orderNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProductionOrder o where o.orderNo = :orderNo")
    Optional<ProductionOrder> lockByOrderNo(String orderNo);

    /** 최근에 받은 오더가 위에 오게 한다. 수신 시각이 같으면 나중에 저장된 것이 위다. */
    List<ProductionOrder> findAllByOrderByReceivedAtDescIdDesc();
}
