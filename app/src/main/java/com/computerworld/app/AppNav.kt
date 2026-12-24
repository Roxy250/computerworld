package com.computerworld.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import com.computerworld.app.billing.BillScreen
import com.computerworld.app.billing.CartScreen
import com.computerworld.app.billing.DayScreen
import com.computerworld.app.customers.CustomerDetailScreen
import com.computerworld.app.customers.CustomersScreen
import com.computerworld.app.reports.ReportsScreen
import com.computerworld.app.stock.StockScreen
import com.computerworld.app.tracker.ApplicationsScreen
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.computerworld.app.auth.ui.AuditScreen
import com.computerworld.app.auth.ui.LoginScreen
import com.computerworld.app.auth.ui.PermissionsScreen
import com.computerworld.app.auth.ui.SetPinScreen
import com.computerworld.app.auth.ui.UsersScreen
import com.computerworld.app.license.BlockedScreen
import com.computerworld.app.license.CheckingScreen
import com.computerworld.app.license.LicenseState
import com.computerworld.app.pricelist.PriceListScreen
import com.computerworld.app.settings.SettingsScreen
import com.computerworld.app.settings.SyncInfoScreen

private object Routes {
    const val PRICE_LIST = "pricelist"
    const val SETTINGS = "settings"
    const val SYNC_INFO = "syncinfo"
    const val LOGIN = "login"
    const val SET_PIN = "setpin"
    const val USERS = "users"
    const val PERMISSIONS = "permissions"
    const val AUDIT = "audit"
    const val CART = "cart"
    const val DAY = "day"
    const val BILL = "bill/{billId}"
    fun bill(id: Long) = "bill/$id"
    const val CUSTOMERS = "customers"
    const val CUSTOMER = "customer/{customerId}"
    fun customer(id: Long) = "customer/$id"
    const val APPLICATIONS = "applications"
    const val STOCK = "stock"
    const val REPORTS = "reports"
}

/** License gate: nothing else is reachable unless the license check allows it. */
@Composable
fun AppRoot(viewModel: MainViewModel) {
    val license by viewModel.licenseState.collectAsStateWithLifecycle()
    val retrying by viewModel.retrying.collectAsStateWithLifecycle()

    when (val state = license) {
        LicenseState.Checking -> CheckingScreen()
        is LicenseState.Blocked -> BlockedScreen(
            state = state,
            retrying = retrying,
            onRetry = viewModel::retryLicense
        )
        is LicenseState.Allowed -> AppNavHost(announcement = state.message)
    }
}

@Composable
private fun AppNavHost(announcement: String) {
    val nav: NavHostController = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.PRICE_LIST) {
        composable(Routes.PRICE_LIST) {
            PriceListScreen(
                announcement = announcement,
                onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                onOpenLogin = { nav.navigate(Routes.LOGIN) },
                onOpenCart = { nav.navigate(Routes.CART) },
                onOpenCustomers = { nav.navigate(Routes.CUSTOMERS) },
                onOpenApplications = { nav.navigate(Routes.APPLICATIONS) },
                onOpenDay = { nav.navigate(Routes.DAY) },
                onOpenStock = { nav.navigate(Routes.STOCK) },
                onOpenReports = { nav.navigate(Routes.REPORTS) }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { nav.popBackStack() },
                onLogin = { nav.navigate(Routes.LOGIN) },
                onOpenUsers = { nav.navigate(Routes.USERS) },
                onOpenPermissions = { nav.navigate(Routes.PERMISSIONS) },
                onOpenAudit = { nav.navigate(Routes.AUDIT) },
                onOpenSyncInfo = { nav.navigate(Routes.SYNC_INFO) },
                onOpenDay = { nav.navigate(Routes.DAY) }
            )
        }
        composable(Routes.SYNC_INFO) {
            SyncInfoScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onBack = { nav.popBackStack() },
                onLoggedIn = { nav.popBackStack(Routes.PRICE_LIST, inclusive = false) },
                onNeedPin = {
                    nav.navigate(Routes.SET_PIN) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.SET_PIN) {
            SetPinScreen(onDone = { nav.popBackStack(Routes.PRICE_LIST, inclusive = false) })
        }
        composable(Routes.USERS) { UsersScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.AUDIT) { AuditScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.CART) {
            CartScreen(
                onBack = { nav.popBackStack() },
                onSaved = { id ->
                    nav.navigate(Routes.bill(id)) {
                        popUpTo(Routes.CART) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.DAY) {
            DayScreen(
                onBack = { nav.popBackStack() },
                onOpenBill = { id -> nav.navigate(Routes.bill(id)) }
            )
        }
        composable(
            Routes.BILL,
            arguments = listOf(navArgument("billId") { type = NavType.LongType })
        ) {
            BillScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.CUSTOMERS) {
            CustomersScreen(
                onBack = { nav.popBackStack() },
                onOpenCustomer = { id -> nav.navigate(Routes.customer(id)) }
            )
        }
        composable(
            Routes.CUSTOMER,
            arguments = listOf(navArgument("customerId") { type = NavType.LongType })
        ) {
            CustomerDetailScreen(
                onBack = { nav.popBackStack() },
                onOpenBill = { id -> nav.navigate(Routes.bill(id)) }
            )
        }
        composable(Routes.APPLICATIONS) {
            ApplicationsScreen(onBack = { nav.popBackStack() })
        }
        composable(Routes.STOCK) { StockScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.REPORTS) { ReportsScreen(onBack = { nav.popBackStack() }) }
    }
}
