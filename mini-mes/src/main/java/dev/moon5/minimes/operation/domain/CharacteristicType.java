package dev.moon5.minimes.operation.domain;

public enum CharacteristicType {
    /** 계량형: 숫자로 측정 (토크 2.5 N·m, 저항 12.3 Ω) → 규격 상/하한으로 판정 */
    VARIABLE,
    /** 계수형: 합/부로만 판단 (외관 긁힘 유무, 라벨 부착 여부) */
    ATTRIBUTE
}
