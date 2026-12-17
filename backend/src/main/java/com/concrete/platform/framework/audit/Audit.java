package com.concrete.platform.framework.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要记录操作审计日志的控制器方法。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audit {

    /** 业务模块，如「用户管理」 */
    String module();

    /** 操作动作，如「新增用户」 */
    String action();

    /** 操作描述，可选 */
    String description() default "";
}
