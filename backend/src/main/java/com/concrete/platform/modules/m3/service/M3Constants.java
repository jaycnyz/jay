package com.concrete.platform.modules.m3.service;

import java.time.Instant;
import java.util.Set;

public final class M3Constants {

    private M3Constants() {
    }

    public static final Set<String> MATERIAL_TYPES = Set.of(
            "CEMENT", "SAND", "STONE", "WATER", "ADMIXTURE", "MINERAL", "OTHER");

    public static final String VERSION_DRAFT = "DRAFT";
    public static final String VERSION_PENDING_REVIEW = "PENDING_REVIEW";
    public static final String VERSION_EFFECTIVE = "EFFECTIVE";
    public static final String VERSION_EXPIRED = "EXPIRED";

    public static final String CONCLUSION_PENDING = "PENDING";
    public static final String CONCLUSION_PASS = "PASS";
    public static final String CONCLUSION_FAIL = "FAIL";

    /**
     * 判断已绑定到任务单的配方版本是否仍可用于调整/生产/倒冲：
     * 当前生效（EFFECTIVE），或曾经生效后失效（EXPIRED 且 effectiveAt 非空）；
     * 草稿、待审、从未生效（effectiveAt 为空）的版本不可用。
     */
    public static boolean isVersionUsableForBoundTask(String status, Instant effectiveAt) {
        return VERSION_EFFECTIVE.equals(status)
                || (VERSION_EXPIRED.equals(status) && effectiveAt != null);
    }
}
