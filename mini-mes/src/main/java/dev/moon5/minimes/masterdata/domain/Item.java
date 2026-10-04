package dev.moon5.minimes.masterdata.domain;

import dev.moon5.minimes.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 품목. 완제품/반제품/원자재를 모두 담는다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Item extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ItemType type;

    /** 기본 단위 (EA, KG, M ...) */
    @Column(nullable = false, length = 10)
    private String unit;

    public Item(String code, String name, ItemType type, String unit) {
        this.code = code;
        this.name = name;
        this.type = type;
        this.unit = unit;
    }

}
