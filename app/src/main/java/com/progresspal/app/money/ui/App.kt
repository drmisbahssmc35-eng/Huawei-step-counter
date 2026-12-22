package com.progresspal.app.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("home", "Home", Icons.Filled.Home),
    TabItem("transactions", "Transactions", Icons.Filled.AccountBalanceWallet),
    TabItem("budgets", "Budgets", Icons.Filled.PieChart),
    TabItem("links", "Cards", Icons.Filled.CreditCard),
    TabItem("loans", "Loans", Icons.Filled.AccountBalance),
    TabItem("account", "Account", Icons.Filled.Person),
)

@Composable
fun App(startAdd: Boolean = false, onAddDone: () -> Unit = {}) {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // Opened from the floating money button: go straight to "add transaction",
    // and once it is saved or closed, return to where the button was tapped.
    val addOpened = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(route) {
        if (!startAdd || route == null) return@LaunchedEffect
        if (!addOpened.value) { addOpened.value = true; nav.navigate("txn/0") }
        else if (route == "home") onAddDone()
    }

    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            if (tabs.any { it.route == route }) {
                NavigationBar(containerColor = Color(0xFF1C1C1E)) {
                    fun go(r: String) = nav.navigate(r) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                    tabs.take(2).forEach { t ->
                        NavigationBarItem(selected = route == t.route, onClick = { go(t.route) },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1, fontSize = 11.sp, softWrap = false) })
                    }
                    NavigationBarItem(selected = false, onClick = { nav.navigate("txn/0") }, icon = {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Add, "Add transaction", tint = Color.White)
                        }
                    })
                    tabs.drop(2).forEach { t ->
                        NavigationBarItem(selected = route == t.route, onClick = { go(t.route) },
                            icon = { Icon(t.icon, t.label) }, label = { Text(t.label, maxLines = 1, fontSize = 11.sp, softWrap = false) })
                    }
                }
            }
        }
    ) { pad ->
        NavHost(nav, startDestination = "home", modifier = Modifier.padding(pad)) {
            composable("home") { HomeScreen(vm, nav) }
            composable("transactions") { TransactionsScreen(vm, nav) }
            composable("budgets") { BudgetsScreen(vm, nav) }
            composable("links") { LinksScreen(vm, nav) }
            composable("loans") { LoansScreen(vm, nav) }
            composable("business") { com.progresspal.app.money.business.BusinessScreen { nav.popBackStack() } }
            composable("card") { com.progresspal.app.money.cards.CreditCardScreen { nav.popBackStack() } }
            composable("transfer/{from}", listOf(navArgument("from") { type = NavType.LongType })) {
                TransferScreen(vm, nav, it.arguments?.getLong("from") ?: 0L)
            }
            composable("account") { AccountScreen(vm, nav) }
            composable("txn/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                TxnEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("report") { ReportScreen(vm, nav) }
            composable("details/{type}", listOf(navArgument("type") { type = NavType.IntType })) {
                DetailsScreen(vm, nav, it.arguments?.getInt("type") ?: 0)
            }
            composable("catreport/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                CategoryReportScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("overview") { OverviewScreen(vm, nav) }
            composable("weektx/{type}/{start}/{end}/{cat}", listOf(
                navArgument("type") { type = NavType.IntType },
                navArgument("start") { type = NavType.LongType },
                navArgument("end") { type = NavType.LongType },
                navArgument("cat") { type = NavType.LongType },
            )) {
                val a = it.arguments
                WeekTxScreen(vm, nav, a?.getInt("type") ?: -1, a?.getLong("start") ?: 0L, a?.getLong("end") ?: 0L, a?.getLong("cat") ?: 0L)
            }
            composable("wallets") { WalletsScreen(vm, nav) }
            composable("wallet/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                WalletEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("categories") { CategoriesScreen(vm, nav) }
            composable("category/{id}/{type}", listOf(
                navArgument("id") { type = NavType.LongType },
                navArgument("type") { type = NavType.IntType },
            )) {
                CategoryEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L, it.arguments?.getInt("type") ?: 0)
            }
            composable("budget/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                BudgetEditScreen(vm, nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable("import") { ImportScreen(vm, nav) }
        }
    }
}
