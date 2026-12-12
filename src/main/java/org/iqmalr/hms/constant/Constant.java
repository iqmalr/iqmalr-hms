package org.iqmalr.hms.constant;

public class Constant {
    public static final String INVALID_CREDENTIAL="Invalid credentials";
    public static final String LOGOUT_SUCCESS_MESSAGE = "You have been logged out successfully";
    public static final String BEARER_PREFIX="Bearer ";
    public static final String TOKEN_LOGGED_OUT="Token has been logged out";
    public static final String TOKEN_INVALID="Invalid or expired token";
    public static final String VALIDATION_FAILED="Validation failed";
    public static final String USER_NOT_FOUND="User Not Found";
    public static final String BLACKLISTED_VALUE="blacklisted";
    public static final String UNAUTHENTICATED="Authentication required";
    public static final String ACCESS_DENIED="Access denied";
    public static final String INTERNAL_ERROR="Internal server error";
    public static final String DATA_CONFLICT="Data conflicts with an existing record";
    public static final String CONCURRENT_CHANGE="The record was changed by someone else, reload and try again";
    public static final String FACILITY_CHOICE_REQUIRED="Choose a facility: repeat the login with facilityId";
    public static final String FACILITY_NOT_ALLOWED="You are not assigned to this facility";
    public static final String MALFORMED_REQUEST="Malformed request body or parameter";
    public static final String TOO_MANY_LOGIN="Too many failed login attempts, try again later";
    public static final String SECRET_TOO_SHORT="iqmalrhms.secret-key (env JWT_SECRET) must be at least 32 characters";
    public static final String ADMIN_MISSING="No user exists: set env ADMIN_USERNAME and ADMIN_PASSWORD to create the first user";

    public static final String LOGIN_FAIL_KEY_PREFIX="login:fail:";
    public static final int LOGIN_MAX_FAILURES=5;
    public static final long LOGIN_WINDOW_SECONDS=60;
}
