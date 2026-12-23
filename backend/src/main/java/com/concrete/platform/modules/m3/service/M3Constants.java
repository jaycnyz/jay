package com.concrete.platform.modules.m3.service;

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
}
