package dev.moon5.dumm2.order;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductionOrderRepository extends JpaRepository<ProductionOrder, Long> {

    // 응답에 제품 코드와 유형을 담으므로 트랜잭션이 끝나기 전에 제품을 함께 읽는다.
    @EntityGraph(attributePaths = "product")
    Optional<ProductionOrder> findByOrderNo(String orderNo);

    // 오더 행만 잠근다. 제품은 호출한 서비스가 같은 트랜잭션 안에서 필요할 때 읽는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProductionOrder o where o.orderNo = :orderNo")
    Optional<ProductionOrder> lockByOrderNo(String orderNo);

    /** 최근에 받은 오더가 위에 오게 한다. 수신 시각이 같으면 나중에 저장된 것이 위다. */
    @EntityGraph(attributePaths = "product")
    List<ProductionOrder> findAllByOrderByReceivedAtDescIdDesc();
}
