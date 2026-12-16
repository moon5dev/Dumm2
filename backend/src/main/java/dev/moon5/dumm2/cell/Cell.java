package dev.moon5.dumm2.cell;

import jakarta.persistence.*;
import java.util.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class Cell {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Getter
    private String orderNo;

    @Getter
    private UUID requestId;

    @OneToMany(mappedBy = "cell", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<CellProcessHistory> history = new ArrayList<>();

    Cell(AssembleCellRequest request, Stacker stacker) {
        orderNo = request.orderNo();
        requestId = request.requestId();
        history.add(new StackingResult(this, stacker));
    }

    List<CellProcessHistory> history() {
        return List.copyOf(history);
    }

    StackingResult stacking() {
        return result(StackingResult.class).orElseThrow();
    }

    Optional<PackagingResult> packaging() {
        return result(PackagingResult.class);
    }

    Optional<SealingResult> sealing() {
        return result(SealingResult.class);
    }

    private <T extends CellProcessHistory> Optional<T> result(Class<T> type) {
        return history.stream().filter(type::isInstance).map(type::cast).findFirst();
    }

    void recordPackaging(String lot) {
        history.add(new PackagingResult(this, lot));
    }

    void recordSealing(String lot) {
        history.add(new SealingResult(this, lot));
    }
}
