package dev.moon5.dumm2.grading;

/** 나쁜 등급일수록 뒤에 둔다. 셀의 등급은 항목별 등급 중 가장 나쁜 것이다. */
enum Grade {
    A("A"),
    B("B"),
    NG("불량");

    private final String label;

    Grade(String label) {
        this.label = label;
    }

    String label() {
        return label;
    }

    Grade worse(Grade other) {
        return compareTo(other) >= 0 ? this : other;
    }
}
