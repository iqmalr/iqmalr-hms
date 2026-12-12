package org.iqmalr.hms.constant;

public class ApiBash {
    public static final String SUCCESS_LOGIN="Login successful";
    public static final String SUCCESS_LOGOUT="Logout success";

    public static final String AUTH="/api/v1/auth";
    public static final String LOGIN="/login";
    public static final String LOGOUT="/logout";
    public static final String SWITCH_FACILITY="/switch-facility";
    public static final String AUTH_LOGIN=AUTH+LOGIN;

    public static final String[] SWAGGER_PATHS={"/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**"};
    public static final String[] ACTUATOR_PUBLIC_PATHS={"/actuator/health", "/actuator/health/**", "/actuator/info"};
}
