package com.awp.workflow;

import java.lang.annotation.*;

@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ProviderType {
    /** The ID stored in process and connection records. */
    String value();
    /** The rest describes the provider in the admin portal, which lists every provider found in the code. */
    String name() default "";
    String description() default "";
    String exampleUrl() default "";
    /** A read-only path that a connection test can open. */
    String testPath() default "/";
    /** False for a provider that runs inside the platform. */
    boolean needsConnection() default true;
    /** False until the provider can run cases. */
    boolean ready() default true;
}
