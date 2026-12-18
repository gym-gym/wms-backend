package com.example.wms.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Idempotent {
    /** Redis key prefix */
    String prefix();

    /** SpEL expression, e.g. "#id" */
    String key();

    /** Key TTL in seconds */
    int ttlSeconds() default 30;
}
