package dev.moon5.minimes.operation.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.masterdata.domain.WorkCenter;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * 표준 공정 마스터. "나사 체결"은 한 번만 정의하고 여러 라우팅이 재사용한다.
 * 공정에서 무엇을 재는지(측정 항목)는 여기서 정의하고, 규격값은 품목별 관리계획서가 가진다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Operation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    /** 라우팅에 넣을 때 작업장을 따로 지정하지 않으면 이 값을 쓴다 */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "default_work_center_id")
    private WorkCenter defaultWorkCenter;

    /** 공정 표준 설명 */
    @Column(length = 1000)
    private String description;

    @OneToMany(mappedBy = "operation", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq")
    private List<OperationCharacteristic> characteristics = new ArrayList<>();

    public Operation(String code, String name, WorkCenter defaultWorkCenter, String description) {
        this.code = code;
        this.name = name;
        this.defaultWorkCenter = defaultWorkCenter;
        this.description = description;
    }

    public OperationCharacteristic addCharacteristic(int seq, String name, CharacteristicType type,
                                                     String unit, String method) {
        OperationCharacteristic characteristic = new OperationCharacteristic(this, seq, name, type, unit, method);
        characteristics.add(characteristic);
        return characteristic;
    }

}
