package com.computerworld.app.auth.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.computerworld.app.R
import com.computerworld.app.auth.Permission
import com.computerworld.app.auth.Role
import com.computerworld.app.auth.UserError

@Composable
fun userErrorText(error: UserError): String = when (error) {
    UserError.NAME_EMPTY -> stringResource(R.string.user_error_name_empty)
    UserError.USERNAME_INVALID -> stringResource(R.string.user_error_username_invalid)
    UserError.USERNAME_TAKEN -> stringResource(R.string.user_error_username_taken)
    UserError.PASSWORD_WEAK -> stringResource(R.string.user_error_password_weak)
    UserError.PIN_INVALID -> stringResource(R.string.user_error_pin_invalid)
    UserError.WRONG_PASSWORD -> stringResource(R.string.user_error_wrong_password)
    UserError.NOT_ALLOWED -> stringResource(R.string.user_error_not_allowed)
}

@Composable
fun roleText(role: Role): String = when (role) {
    Role.ADMIN -> stringResource(R.string.role_admin)
    Role.MANAGER -> stringResource(R.string.role_manager)
    Role.STAFF -> stringResource(R.string.role_staff)
}

@Composable
fun roleText(roleName: String): String =
    roleText(Role.values().firstOrNull { it.name == roleName } ?: Role.STAFF)

@Composable
fun permissionText(permission: Permission): String = when (permission) {
    Permission.EDIT_PRICES -> stringResource(R.string.perm_edit_prices)
    Permission.ASSIGN_BARCODES -> stringResource(R.string.perm_assign_barcodes)
    Permission.VIEW_AUDIT_LOG -> stringResource(R.string.perm_view_audit_log)
    Permission.CREATE_BILLS -> stringResource(R.string.perm_create_bills)
    Permission.APPLY_DISCOUNT -> stringResource(R.string.perm_apply_discount)
    Permission.CANCEL_BILLS -> stringResource(R.string.perm_cancel_bills)
    Permission.VIEW_REPORTS -> stringResource(R.string.perm_view_reports)
    Permission.VIEW_CUSTOMERS -> stringResource(R.string.perm_view_customers)
    Permission.COLLECT_PAYMENTS -> stringResource(R.string.perm_collect_payments)
    Permission.MANAGE_APPLICATIONS -> stringResource(R.string.perm_manage_applications)
    Permission.MANAGE_ITEMS -> stringResource(R.string.perm_manage_items)
    Permission.MANAGE_STOCK -> stringResource(R.string.perm_manage_stock)
    Permission.VIEW_PROFIT -> stringResource(R.string.perm_view_profit)
}
