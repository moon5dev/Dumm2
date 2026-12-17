package dev.moon5.dumm2.product;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 제품 기준정보. 행은 Flyway 마이그레이션이 넣고, 애플리케이션은 읽기만 한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product {

    @Id
    private String code;

    private String name;

    @Enumerated(EnumType.STRING)
    private ProductType type;
}
