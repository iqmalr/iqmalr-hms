package org.iqmalr.hms.constant;

public class DbBash {
    public static final String USER_ACCOUNT="m_user_account";
    public static final String SOFT_DELETE_FILTER="deleted_at IS NULL";
    public static final String SOFT_DELETE_SQL=" SET deleted_at = now() WHERE id = ?";
}
