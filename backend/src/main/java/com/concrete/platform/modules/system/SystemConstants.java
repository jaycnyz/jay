package com.concrete.platform.modules.system;

import java.util.Set;

/**
 * M0 基础平台通用常量。
 */
public final class SystemConstants {

    private SystemConstants() {
    }

    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";
    public static final Set<String> STATUSES = Set.of(STATUS_ENABLED, STATUS_DISABLED);

    public static final String ORG_TYPE_GROUP = "GROUP";
    public static final String ORG_TYPE_SITE = "SITE";
    public static final String ORG_TYPE_DEPARTMENT = "DEPARTMENT";
    public static final Set<String> ORG_TYPES = Set.of(ORG_TYPE_GROUP, ORG_TYPE_SITE, ORG_TYPE_DEPARTMENT);

    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_SITE = "SITE";
    public static final String SCOPE_SELF = "SELF";
    public static final Set<String> DATA_SCOPES = Set.of(SCOPE_ALL, SCOPE_SITE, SCOPE_SELF);

    public static final String PERMISSION_TYPE_MENU = "MENU";
    public static final String PERMISSION_TYPE_BUTTON = "BUTTON";

    public static final String RESULT_SUCCESS = "SUCCESS";
    public static final String RESULT_FAIL = "FAIL";
}
