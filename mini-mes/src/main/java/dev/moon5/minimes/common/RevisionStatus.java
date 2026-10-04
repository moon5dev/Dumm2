package dev.moon5.minimes.common;

/**
 * 리비전으로 관리되는 표준 문서(라우팅, 관리계획서)의 생애주기.
 * <pre>
 * DRAFT ──approve()──▶ APPROVED ──(같은 문서의 새 리비전 승인 시)──▶ OBSOLETE
 * </pre>
 */
public enum RevisionStatus {
    /** 작성 중. 수정 가능 */
    DRAFT,
    /** 승인됨. 수정 불가, 사용 가능 */
    APPROVED,
    /** 폐기됨. 새 리비전으로 대체 */
    OBSOLETE
}
