package dev.moon5.minimes.controlplan.domain;

public enum SamplingFrequency {
    /** 전수 */
    EVERY_UNIT,
    /** LOT 초품 */
    FIRST_OF_LOT,
    /** 교대(Shift)마다 */
    PER_SHIFT,
    /** 시간 주기 (예: 2시간마다) */
    PER_HOURS
}
