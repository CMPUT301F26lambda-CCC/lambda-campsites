// AI use: For issue #150, GPT-6 (OpenAI), through Codex, assisted me with this follow-up.
/*
 * Purpose: the root composable: the NavHost, the nav bar and every route in
 * the app.
 * Outstanding issues: Manual TalkBack review, rules deployment, and shared-project
 * Flow 12 navigation verification remain pending.
 *
 * Flow 8: Lalith Valluru, 2026-11-03. OpenAI GPT-6 (OpenAI), through Codex, assisted with inbox and booking routing; human review pending.
 * Last updated: 2026-11-03 (Flow 9; Lalith Valluru).
 * OpenAI GPT-6 (OpenAI), through Codex, assisted with the winner booking route; human review pending.
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Compose navigation code, syntax
 * and KDoc. Sashreek Addanki reviewed it and committed it.
 *
 * The owner campsites tab was first a hand-rolled back stack, then moved to
 * routes in this NavHost in November 2026, with Gemini 3.8 Flash (Google
 * DeepMind). Raghav Sethi reviewed and committed it.
 *
 * The status bar fix (each screen's app bar drawing up under the clock) was
 * added in November 2026 with GLM 5.3 Flash (Z.ai), through OpenCode, at
 * Raghav Sethi's request.
 *
 * OpenAI GPT-6 (OpenAI), through Codex, assisted with Flow 6/7 entrant search,
 * selected-lottery routing and shared parent ViewModels, and Flow 12 owner
 * waiting-list navigation. Follow-up human review remains pending.
 * Layout follow-up (#154): Lalith Valluru, 2026-11-03. OpenAI GPT-6 (OpenAI),
 * through Codex, assisted with Figma layout/status/navigation-color integration
 * or its regression checks. Follow-up human review remains pending.
 */
// Flow 5: Lalith Valluru, 2026-11-03. OpenAI GPT-6 (OpenAI), through Codex,
// assisted with read-only draw metadata/results integration; human review pending.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek Addanki
// add the entrant QR code route on November 30, 2026. Sashreek Addanki reviewed it.
// Flow 11 feature owner: Sreeman Reddy. GPT-6 (OpenAI), through Codex,
// also helped route the owner reservation lists
// and booked-date calendar for Flow 11 (US 02.06.01 and 02.07.01 to 02.07.03).
// Human review is pending.
// Flow 10 feature owner: Sreeman Reddy. GPT-6 (OpenAI), through Codex,
// assisted me with entrant reservation list and detail navigation.
// Flow 16 feature owner: Sreeman Reddy. GPT-6 (OpenAI), through Codex,
// assisted me with the Home scan button and full-screen scanner route.
// Flow 17 (#192): GPT-6 (OpenAI), through Codex, assisted Sreeman Reddy with
// the entrant campsite review controller route. Human review is pending.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek Addanki
// stop the crash when a tab changes while a screen that shares a tab's
// controller is still on screen, on November 30, 2026: each looks the tab's
// entry up once instead of on every recomposition. Sashreek Addanki reviewed it.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek Addanki
// give the lottery wins screen a back arrow on November 30, 2026. Sashreek
// Addanki reviewed it.
// Flow 27 (#195, #196): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav
// Sethi route the admin campsites tab and its moderation screen; human review
// is pending.
// Flow 24 (#44, #45, #46): the same assistant helped route the admin profiles
// and images tabs and the admin profile details screen; human review is
// pending.
// Follow-up #172: Lalith Valluru, 2026-11-04. OpenAI GPT-6 (OpenAI), through Codex,
// assisted with edit guards, race handling and merge preservation. Human review pending.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek Addanki
// open a lottery from the Home Lotteries list on November 30, 2026. Sashreek
// Addanki reviewed it.
/*
* Flow 14: Harmanjoth Kaur, November 2026. Claude Opus 5.5 (Anthropic), through
* Claude Code, helped add the Settings, Edit Profile and First Launch routes
*
*  Flow 18: Harmanjoth Kaur, November 2026. Claude Opus 5.5 (Anthropic), through
* Claude Code, helped connect ProfilePhotoController to the Profile and Edit Profile
* routes, to add, change and remove the photo (US 01.08.02).
*
* Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
* Addanki tell Settings when the profile can't be deleted (#217), on November
* 29, 2026. Sashreek Addanki reviewed it.
*
* Claude Opus 5.5 (Anthropic), used through Claude Code, also helped Sashreek
* Addanki add the nearby map's route (WOW factor: map view), on November 29,
* 2026. Sashreek Addanki reviewed it.
*
* Flow 26: Harmanjoth Kaur, November 2026. Claude Opus 5.5 (Anthropic), through
* Claude Code, helped connect the admin Logs tab (US 03.08.01, 03.12.01).
*
* Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
* Addanki give the admin app bar the brand header's green, logo and name,
* and add the owner's Messages route (US 02.12.01), on November 29, 2026.
* Sashreek Addanki reviewed it.
*/
package com.lambda.campsite.view

import android.net.Uri
import com.lambda.campsite.controller.OwnerMessagesController
import com.lambda.campsite.view.screens.OwnerMessagesScreen
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import com.lambda.campsite.view.theme.CampBrandName
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.controller.WaitingListMessagesController
import com.lambda.campsite.view.screens.ComposeWaitingListMessage
import com.lambda.campsite.view.screens.SentWaitingListMessages
import android.os.Bundle
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminCampsiteListController
import com.lambda.campsite.controller.AdminCampsiteModerationController
import com.lambda.campsite.controller.AdminImageListController
import com.lambda.campsite.controller.AdminProfileDetailsController
import com.lambda.campsite.controller.AdminProfileListController
import com.lambda.campsite.controller.CampsiteQrCodeController
import com.lambda.campsite.controller.CampsiteReviewController
import com.lambda.campsite.controller.CampsiteRatingController
import com.lambda.campsite.controller.MapLocationController
import com.lambda.campsite.controller.NewLotteryController
import com.lambda.campsite.controller.OwnerCampsiteAddController
import com.lambda.campsite.controller.OwnerCampsiteDetailsController
import com.lambda.campsite.controller.OwnerCampsiteEditController
import com.lambda.campsite.controller.OwnerCampsiteListController
import com.lambda.campsite.controller.OwnerLotteryDetailsController
import com.lambda.campsite.controller.OwnerLotteryListController
import com.lambda.campsite.controller.OwnerBookedDatesController
import com.lambda.campsite.controller.OwnerReservationsController
import com.lambda.campsite.controller.OwnerReservationTab
import com.lambda.campsite.controller.EntrantReservationsController
import com.lambda.campsite.controller.QrScanController
import com.lambda.campsite.controller.SearchController
import com.lambda.campsite.controller.CampsiteController
import com.lambda.campsite.controller.LotteryController
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.controller.OwnerWaitingListController
import com.lambda.campsite.view.screens.OwnerWaitingListScreen
import com.lambda.campsite.model.Role
import com.lambda.campsite.view.screens.CampsiteQrCodeScreen
import com.lambda.campsite.view.screens.MapLocationScreen
import com.lambda.campsite.view.screens.NewLotteryScreen
import com.lambda.campsite.view.screens.OwnerCampsiteAddScreen
import com.lambda.campsite.view.screens.OwnerCampsiteDetailsScreen
import com.lambda.campsite.view.screens.OwnerCampsiteEditScreen
import com.lambda.campsite.view.screens.OwnerCampsiteListScreen
import com.lambda.campsite.view.screens.OwnerLotteryDetailsScreen
import com.lambda.campsite.view.screens.OwnerLotteryListScreen
import com.lambda.campsite.view.screens.OwnerLotteryResultsScreen
import com.lambda.campsite.view.screens.OwnerBookedDatesScreen
import com.lambda.campsite.view.screens.OwnerReservationsScreen
import com.lambda.campsite.view.screens.OwnerHomeScreen
import com.lambda.campsite.view.screens.AdminCampsiteListScreen
import com.lambda.campsite.view.screens.AdminCampsiteModerationScreen
import com.lambda.campsite.view.screens.AdminImageListScreen
import com.lambda.campsite.view.screens.AdminProfileDetailsScreen
import com.lambda.campsite.view.screens.AdminProfileListScreen
import com.lambda.campsite.view.screens.PlaceholderScreen
import com.lambda.campsite.view.screens.SearchScreen
import com.lambda.campsite.view.screens.FeaturedPreferencesScreen
import com.lambda.campsite.view.screens.CampsiteScreen
import com.lambda.campsite.view.screens.EntrantLotteryDetailsScreen
import com.lambda.campsite.view.screens.ProfileScreen
import com.lambda.campsite.view.screens.RemovedProfileScreen
import com.lambda.campsite.view.screens.EntrantReservationsScreen
import com.lambda.campsite.view.screens.EntrantReservationDetailsScreen
import com.lambda.campsite.view.screens.ConversationScreen
import com.lambda.campsite.view.screens.ConversationRouteState
import com.lambda.campsite.controller.ConversationController
import com.lambda.campsite.controller.WinnerBookingController
import com.lambda.campsite.controller.WinnerOffersController
import com.lambda.campsite.view.screens.WinnerBookingScreen
import com.lambda.campsite.view.screens.WinnerOffersScreen
import com.lambda.campsite.controller.NotificationController
import com.lambda.campsite.view.screens.InboxScreen
import com.lambda.campsite.view.screens.QrScannerScreen
import com.lambda.campsite.view.screens.ProfileScreen
import com.lambda.campsite.controller.ProfileError
import com.lambda.campsite.view.screens.SettingScreen
import com.lambda.campsite.view.screens.EditProfileScreen
import com.lambda.campsite.view.screens.FirstLaunchScreen
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.IconButton
import com.lambda.campsite.controller.ProfilePhotoController
import com.lambda.campsite.controller.NearbyMapController
import com.lambda.campsite.view.screens.NearbyMapScreen
import com.lambda.campsite.view.screens.AdminLogsTab

/** Entrant pushed routes retain Home selection and the selected campsite's parent state. */
private const val ENTRANT_DETAILS_ROUTE = "entrant/home/details/{campsiteId}"
private const val ENTRANT_NEARBY_ROUTE = "entrant/home/nearby"
private const val WINNER_BOOKING_ROUTE = "entrant/reservations/book/{lotteryId}"
private const val ENTRANT_INBOX_ROUTE = "entrant/home/inbox"
private const val WINNER_OFFERS_ROUTE = "entrant/reservations/wins"
private const val ENTRANT_LOTTERY_ROUTE = "entrant/home/details/{campsiteId}/lottery/{lotteryId}"
private const val ENTRANT_QR_ROUTE = "entrant/home/details/{campsiteId}/qr"
private const val ENTRANT_RESERVATION_DETAILS_ROUTE = "entrant/reservations/details/{reservationId}"
private const val ENTRANT_CONVERSATION_ROUTE = "entrant/reservations/conversation/{reservationId}"
private const val ENTRANT_SCAN_ROUTE = "entrant/home/scan"

/** Owner campsite routes keep the Campsites tab selected. */
private const val OWNER_ADD_ROUTE = "owner/campsites/add"
private const val OWNER_DETAILS_ROUTE = "owner/campsites/details/{campsiteId}"
private const val OWNER_EDIT_ROUTE = "owner/campsites/edit/{campsiteId}"
private const val OWNER_QR_ROUTE = "owner/campsites/qr/{campsiteId}"
private const val OWNER_BOOKED_DATES_ROUTE = "owner/campsites/booked/{campsiteId}"
private const val OWNER_HOME_BOOKED_DATES_ROUTE = "owner/home/booked"
private const val OWNER_RESERVATIONS_ROUTE = "owner/home/reservations/{tab}"
private const val OWNER_CONVERSATION_ROUTE = "owner/home/conversation/{reservationId}"
private const val OWNER_MESSAGES_ROUTE = "owner/home/messages"

/** The owner lotteries tab's screens: the wizard, a lottery's details and its results (US 02.04, 02.05). */
private const val OWNER_LOTTERY_NEW_ROUTE = "owner/lotteries/new"
private const val OWNER_LOTTERY_EDIT_ROUTE = "owner/lotteries/edit/{lotteryId}"
private const val OWNER_LOTTERY_DETAILS_ROUTE = "owner/lotteries/details/{lotteryId}"
private const val OWNER_LOTTERY_RESULTS_ROUTE = "owner/lotteries/results/{lotteryId}"

/** The joined waiting-list screen for one lottery (US 02.09.01), opened from lottery details. */
private const val OWNER_LOTTERY_WAITING_LIST_ROUTE = "owner/lotteries/waiting-list/{lotteryId}"

/** The admin's list of every campsite, and its moderation screen (US 03.09.01, 03.10.01). */
private const val ADMIN_MODERATION_ROUTE = "admin/campsites/details/{campsiteId}"

/** Builds the moderation route for [campsiteId]. */
private fun adminModerationRoute(campsiteId: String) =
    "admin/campsites/details/${Uri.encode(campsiteId)}"

/** The admin's profile browse tab's details screen (US 03.05.01). */
private const val ADMIN_PROFILE_DETAILS_ROUTE = "admin/profiles/details/{deviceId}"

/** Builds the admin profile details route for [deviceId]. */
private fun adminProfileDetailsRoute(deviceId: String) =
    "admin/profiles/details/${Uri.encode(deviceId)}"

/** Opens the map picker with exact initial coordinates, and returnTo = [OWNER_PICKER_RETURN_ADD]/[OWNER_PICKER_RETURN_EDIT]. */
private const val OWNER_MAP_PICKER_ROUTE =
    "owner/map-picker?returnTo={returnTo}&campsiteId={campsiteId}" +
        "&lat={lat}&lng={lng}&pinName={pinName}"

/** Where the map picker hands its confirmed location back: the register form. */
private const val OWNER_PICKER_RETURN_ADD = "ADD"

/** Where the map picker hands its confirmed location back: the edit form. */
private const val OWNER_PICKER_RETURN_EDIT = "EDIT"

/** Existing transparent Figma icons for the owner's bottom navigation. */
internal fun ownerTabIconRes(tab: AppTab): Int? = when (tab) {
    AppTab.OWNER_HOME -> R.drawable.flow10_nav_home
    AppTab.OWNER_CAMPSITES -> R.drawable.flow11_tent
    AppTab.OWNER_LOTTERIES -> R.drawable.flow11_home_active
    AppTab.PROFILE -> R.drawable.flow10_person
    else -> null
}

/** Builds the details route for [campsiteId]. */
private fun ownerDetailsRoute(campsiteId: String) = "owner/campsites/details/$campsiteId"

/** Builds the edit route for [campsiteId]. */
private fun ownerEditRoute(campsiteId: String) = "owner/campsites/edit/$campsiteId"

/** Builds the QR code route for [campsiteId]. */
private fun ownerQrRoute(campsiteId: String) = "owner/campsites/qr/$campsiteId"

/** Builds the details route for [lotteryId]. */
private fun ownerLotteryDetailsRoute(lotteryId: String) = "owner/lotteries/details/$lotteryId"

/** Builds the edit route for an open lottery. */
private fun ownerLotteryEditRoute(lotteryId: String) = "owner/lotteries/edit/${Uri.encode(lotteryId)}"

/** Builds the results route for [lotteryId]. */
private fun ownerLotteryResultsRoute(lotteryId: String) = "owner/lotteries/results/$lotteryId"

/** Builds the owner's calendar route for [campsiteId]. */
private fun ownerBookedDatesRoute(campsiteId: String) = "owner/campsites/booked/${Uri.encode(campsiteId)}"

/** Builds the joined waiting-list route for [lotteryId] (US 02.09.01). */
private fun ownerLotteryWaitingListRoute(lotteryId: String) =
    "owner/lotteries/waiting-list/${Uri.encode(lotteryId)}"

/** Builds the map picker route with the pin's [initialLat]/[initialLng]/[initialPinName] already on the map. */
private fun ownerMapPickerRoute(
    returnTo: String,
    campsiteId: String,
    initialLat: Double?,
    initialLng: Double?,
    initialPinName: String?,
): String =
    "owner/map-picker?returnTo=$returnTo" +
        "&campsiteId=${Uri.encode(campsiteId)}" +
        "&lat=${initialLat?.toString().orEmpty()}" +
        "&lng=${initialLng?.toString().orEmpty()}" +
        "&pinName=${Uri.encode(initialPinName.orEmpty())}"

/**
 * The whole app: the nav bar for the active role and the screen for the
 * selected tab.
 *
 * Switching roles builds a fresh navigation stack, so the app lands on that
 * role's first tab. Owners use the Profile tab; admins use the account action.
 *
 * The owner campsites tab's six screens (list, register, map picker, details,
 * edit and QR code) are routes in the same [NavHost], so the system Back
 * gesture pops them one at a time and rotating the phone keeps the open screen.
 *
 * To add a feature's screen, replace its tab's `PlaceholderScreen` in the
 * `when` below.
 *
 * @param profileController supplies the active role. Created with its Factory by default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LambdaCampsiteApp(
    profileController: ProfileController = viewModel(factory = ProfileController.Factory),
) {
    val state by profileController.state.collectAsStateWithLifecycle()
    if (state.profile?.removed == true) {
        RemovedProfileScreen()
        return
    }
    val tabs = AppTab.forRole(state.activeRole)
    val SETTINGS_ROUTE = "settings"
    val FEATURED_PREFERENCES_ROUTE = "featured_preferences"
    val EDIT_PROFILE_ROUTE = "edit_profile"
    val FIRST_LAUNCH_ROUTE = "first_launch"

    key(state.activeRole) {
        val navController = rememberNavController()
        val snackbarHostState = remember { SnackbarHostState() }
        val snackbarScope = rememberCoroutineScope()
        val registeredMessage = stringResource(R.string.owner_registration_success)
        val savedMessage = stringResource(R.string.owner_changes_saved)
        val profileRemovedMessage = stringResource(R.string.admin_profile_removed)
        val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route

        Scaffold(
            // The root inset lets each screen's app bar draw up under the clock;
            // screens without an app bar pad themselves with statusBarsPadding().
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (state.activeRole == Role.ADMIN && currentRoute in AppTab.forRole(Role.ADMIN).map { it.route } &&
                    currentRoute != AppTab.ADMIN_LOGS.route) {
                    // Same green, logo and name as the entrant and owner headers.
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(painterResource(R.drawable.camp_logo), contentDescription = null,
                                    modifier = Modifier.size(36.dp).clip(CircleShape))
                                Spacer(Modifier.width(10.dp))
                                Text(stringResource(R.string.app_name), style = CampBrandName)
                            }
                        },
                        actions = {
                            IconButton(onClick = { navController.navigateToTab(AppTab.PROFILE) }) {
                                Icon(
                                    Icons.Filled.AccountCircle,
                                    contentDescription = stringResource(R.string.open_profile),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
                            titleContentColor = Color.White, actionIconContentColor = Color.White),
                    )
                }
            },
            bottomBar = {
                if (currentRoute != FIRST_LAUNCH_ROUTE && currentRoute != ENTRANT_SCAN_ROUTE && currentRoute != OWNER_MAP_PICKER_ROUTE) {
                    NavigationBar(containerColor = com.lambda.campsite.view.theme.CampSurfaceHigh) {
                        tabs.forEach { tab ->
                            NavigationBarItem(
                                selected = isSelectedTab(tab, currentRoute),
                                onClick = { navController.navigateToTab(tab) },
                                // The label below names the tab, so the icon needs no description.
                                icon = {
                                    val entrantIcon = if (state.activeRole == Role.ENTRANT) when (tab) {
                                        AppTab.ENTRANT_HOME -> R.drawable.flow10_nav_home
                                        AppTab.ENTRANT_RESERVATIONS -> R.drawable.flow11_home_active
                                        AppTab.PROFILE -> R.drawable.flow10_person
                                        else -> null
                                    } else null
                                    val ownerIcon = if (state.activeRole == Role.OWNER) ownerTabIconRes(tab) else null
                                    val iconRes = entrantIcon ?: ownerIcon
                                    if (iconRes == null) Icon(tab.icon, contentDescription = null)
                                    else Icon(painterResource(iconRes), contentDescription = null)
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = com.lambda.campsite.view.theme.CampPositive,
                                    selectedIconColor = com.lambda.campsite.view.theme.ForestGreen,
                                    selectedTextColor = com.lambda.campsite.view.theme.ForestGreen,
                                    unselectedIconColor = com.lambda.campsite.view.theme.CampSecondaryText,
                                    unselectedTextColor = com.lambda.campsite.view.theme.CampSecondaryText,
                                ),
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (state.activeRole == Role.ENTRANT && currentRoute == AppTab.ENTRANT_HOME.route) {
                    ExtendedFloatingActionButton(
                        onClick = { navController.navigate(ENTRANT_SCAN_ROUTE) },
                        icon = { Icon(painterResource(R.drawable.flow16_scan), null, Modifier.size(20.dp)) },
                        text = { Text(stringResource(R.string.flow16_scan_title)) },
                        containerColor = com.lambda.campsite.view.theme.ForestGreen,
                        contentColor = Color.White,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = tabs.first().route,
                modifier = Modifier
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding),
            ) {
                AppTab.entries.forEach { tab ->
                    composable(tab.route) {
                        when (tab) {
                            AppTab.ENTRANT_HOME -> {
                                val searchController: SearchController = viewModel(factory = SearchController.Factory)
                                val notifications: NotificationController = viewModel(factory = NotificationController.Factory)
                                val notices by notifications.state.collectAsStateWithLifecycle()
                                SearchScreen(searchController, profileName = state.profile?.name,
                                    onInbox = { navController.navigate(ENTRANT_INBOX_ROUTE) { launchSingleTop = true } },
                                    onNearbyClick = { navController.navigate(ENTRANT_NEARBY_ROUTE) { launchSingleTop = true } },
                                    unreadCount = notices.unreadCount, onCampsiteClick = { campsiteId ->
                                    navController.navigate("entrant/home/details/${Uri.encode(campsiteId)}")
                                }, onLotteryClick = { campsiteId, lotteryId ->
                                    navController.navigate(
                                        "entrant/home/details/${Uri.encode(campsiteId)}/lottery/${Uri.encode(lotteryId)}")
                                })
                            }
                            AppTab.PROFILE -> {
                                // Flow 18: the profile photo (US 01.08.02).
                                val photoController: ProfilePhotoController =
                                    viewModel(factory = ProfilePhotoController.Factory)
                                val photo by photoController.state.collectAsStateWithLifecycle()
                                ProfileScreen(
                                    controller = profileController,
                                    onEditProfile = { navController.navigate(EDIT_PROFILE_ROUTE) },
                                    onSettings = { navController.navigate(SETTINGS_ROUTE) },
                                    onFeaturedPreferences = { navController.navigate(FEATURED_PREFERENCES_ROUTE) },
                                    onBack = { navController.navigateToTab(tabs.first()) },
                                    photoUrl = photo.photoUrl,
                                )
                            }
                            AppTab.ENTRANT_RESERVATIONS -> {
                                val reservationsController: EntrantReservationsController =
                                    viewModel(factory = EntrantReservationsController.Factory)
                                EntrantReservationsScreen(reservationsController,
                                    onReservationClick = { id -> navController.navigate(
                                        "entrant/reservations/details/${Uri.encode(id)}") },
                                    onBrowseCampsites = { navController.navigateToTab(AppTab.ENTRANT_HOME) },
                                    onWinnerOffers = { navController.navigate(WINNER_OFFERS_ROUTE) })
                            }
                            AppTab.OWNER_HOME -> {
                                val reservationsController: OwnerReservationsController =
                                    viewModel(factory = OwnerReservationsController.Factory)
                                val messagesController: OwnerMessagesController =
                                    viewModel(factory = OwnerMessagesController.Factory)
                                OwnerHomeScreen(reservationsController, state.profile?.name.orEmpty(),
                                    onReservations = { tab -> navController.navigate("owner/home/reservations/${tab.name.lowercase()}") },
                                    onBookedDates = { navController.navigate(OWNER_HOME_BOOKED_DATES_ROUTE) },
                                    messages = messagesController,
                                    onMessages = { navController.navigate(OWNER_MESSAGES_ROUTE) })
                            }
                            AppTab.OWNER_CAMPSITES -> OwnerCampsitesList(navController)
                            AppTab.OWNER_LOTTERIES -> OwnerLotteriesList(navController)
                            AppTab.ADMIN_CAMPSITES -> AdminCampsitesList(navController)
                            AppTab.ADMIN_PROFILES -> AdminProfilesList(navController)
                            AppTab.ADMIN_IMAGES -> AdminImagesList()
                            AppTab.ADMIN_LOGS -> AdminLogsTab(
                                adminName = state.profile?.name.orEmpty(),
                                onOpenProfile = { navController.navigateToTab(AppTab.PROFILE) },
                            )
                            else -> PlaceholderScreen(tab)
                        }
                    }
                }

                composable(ENTRANT_INBOX_ROUTE) {
                    val notifications: NotificationController = viewModel(factory = NotificationController.Factory)
                    InboxScreen(notifications, onBack = { navController.popBackStack() },
                        onBrowse = { navController.popBackStack(AppTab.ENTRANT_HOME.route, false) },
                        onAccept = { id -> navController.navigate("entrant/reservations/book/${Uri.encode(id)}") },
                        onCampsite = { id -> navController.navigate("entrant/home/details/${Uri.encode(id)}") })
                }

                composable(WINNER_OFFERS_ROUTE) {
                    val offers: WinnerOffersController = viewModel(factory = WinnerOffersController.Factory)
                    WinnerOffersScreen(offers, onOpen = { id ->
                        navController.navigate("entrant/reservations/book/${Uri.encode(id)}")
                    }, onBack = { navController.popBackStack() })
                }

                composable(WINNER_BOOKING_ROUTE,
                    arguments = listOf(navArgument("lotteryId") { type = NavType.StringType })) { entry ->
                    val id = requireNotNull(entry.arguments?.getString("lotteryId"))
                    val booking: WinnerBookingController = viewModel(factory = WinnerBookingController.createFactory(id))
                    WinnerBookingScreen(booking, onClose = { navController.popBackStack() }, onCampsite = { campsiteId ->
                        navController.navigate("entrant/home/details/${Uri.encode(campsiteId)}")
                    })
                }

                composable(OWNER_RESERVATIONS_ROUTE,
                    arguments = listOf(navArgument("tab") { type = NavType.StringType })) { entry ->
                    val tabName = entry.arguments?.getString("tab").orEmpty()
                    val tab = OwnerReservationTab.entries.firstOrNull { it.name.equals(tabName, ignoreCase = true) }
                        ?: OwnerReservationTab.ACTIVE
                    // Looked up once: while the tab changes, this screen draws once
                    // more after the tab's entry has left the back stack, and a
                    // fresh lookup would throw.
                    val homeEntry = remember(entry) { navController.getBackStackEntry(AppTab.OWNER_HOME.route) }
                    val reservationsController: OwnerReservationsController = viewModel(
                        viewModelStoreOwner = homeEntry, factory = OwnerReservationsController.Factory)
                    OwnerReservationsScreen(reservationsController,
                        onBack = { navController.popBackStack() }, initialTab = tab,
                        onMessage = { id -> navController.navigate("owner/home/conversation/${Uri.encode(id)}") })
                }

                composable(ENTRANT_RESERVATION_DETAILS_ROUTE,
                    arguments = listOf(navArgument("reservationId") { type = NavType.StringType })) { entry ->
                    val reservationId = requireNotNull(entry.arguments?.getString("reservationId"))
                    val parent = remember(entry) { navController.getBackStackEntry(AppTab.ENTRANT_RESERVATIONS.route) }
                    val reservationsController: EntrantReservationsController = viewModel(
                        viewModelStoreOwner = parent, factory = EntrantReservationsController.Factory)
                    val reservationsState by reservationsController.state.collectAsStateWithLifecycle()
                    val campsiteId = reservationsState.reservation(reservationId)?.campsiteId
                    val campsiteController: CampsiteController? = campsiteId?.let { id ->
                        viewModel(key = "reservation-site-$id", factory = CampsiteController.createFactory(id))
                    }
                    EntrantReservationDetailsScreen(reservationId, reservationsController,
                        campsiteController, onBack = { navController.popBackStack() },
                        onMessage = { navController.navigate("entrant/reservations/conversation/${Uri.encode(reservationId)}") })
                }

                composable(OWNER_MESSAGES_ROUTE) { entry ->
                    // Shares Owner Home's controller, so the badge and the list agree.
                    val home = remember(entry) { navController.getBackStackEntry(AppTab.OWNER_HOME.route) }
                    val messages: OwnerMessagesController = viewModel(
                        viewModelStoreOwner = home, factory = OwnerMessagesController.Factory)
                    OwnerMessagesScreen(messages, onBack = { navController.popBackStack() },
                        onOpenChat = { id -> navController.navigate("owner/home/conversation/${Uri.encode(id)}") })
                }

                composable(OWNER_CONVERSATION_ROUTE,
                    arguments = listOf(navArgument("reservationId") { type = NavType.StringType })) { entry ->
                    val id = requireNotNull(entry.arguments?.getString("reservationId"))
                    val parent = remember(entry) { navController.getBackStackEntry(AppTab.OWNER_HOME.route) }
                    val reservationsController: OwnerReservationsController = viewModel(
                        viewModelStoreOwner = parent, factory = OwnerReservationsController.Factory)
                    val reservations by reservationsController.state.collectAsStateWithLifecycle()
                    val reservation = reservations.reservations.firstOrNull { it.id == id }
                    val viewerId = state.profile?.deviceId
                    if (reservation != null && viewerId != null && viewerId == reservation.ownerId) {
                        val chat: ConversationController = viewModel(factory = ConversationController.createFactory(id))
                        ConversationScreen(reservation, viewerId,
                            state.profile?.name?.takeIf { it.isNotBlank() }
                                ?: stringResource(R.string.flow20_owner_fallback),
                            chat, onBack = { navController.popBackStack() })
                    } else {
                        ConversationRouteState(reservations.isLoading || state.profile == null,
                            reservations.loadFailed, reservationsController::onRetry,
                            onBack = { navController.popBackStack() })
                    }
                }

                composable(ENTRANT_CONVERSATION_ROUTE,
                    arguments = listOf(navArgument("reservationId") { type = NavType.StringType })) { entry ->
                    val id = requireNotNull(entry.arguments?.getString("reservationId"))
                    val parent = remember(entry) { navController.getBackStackEntry(AppTab.ENTRANT_RESERVATIONS.route) }
                    val reservationsController: EntrantReservationsController = viewModel(
                        viewModelStoreOwner = parent, factory = EntrantReservationsController.Factory)
                    val reservations by reservationsController.state.collectAsStateWithLifecycle()
                    val reservation = reservations.reservation(id)
                    val viewerId = state.profile?.deviceId
                    if (reservation != null && viewerId != null && viewerId == reservation.guestId) {
                        val campsiteController: CampsiteController = viewModel(
                            key = "conversation-site-${reservation.campsiteId}",
                            factory = CampsiteController.createFactory(reservation.campsiteId))
                        val campsite by campsiteController.state.collectAsStateWithLifecycle()
                        val ownerName = campsite.campsite?.ownerName?.takeIf { it.isNotBlank() }
                            ?: reservation.campsiteName
                        val chat: ConversationController = viewModel(factory = ConversationController.createFactory(id))
                        ConversationScreen(reservation, viewerId, ownerName, chat,
                            onBack = { navController.popBackStack() })
                    } else {
                        ConversationRouteState(reservations.isLoading || state.profile == null,
                            reservations.loadFailed, reservationsController::onRetry,
                            onBack = { navController.popBackStack() })
                    }
                }

                composable(ENTRANT_SCAN_ROUTE) {
                    val scanController: QrScanController = viewModel(factory = QrScanController.Factory)
                    QrScannerScreen(scanController, onBack = { navController.popBackStack() },
                        onCampsiteFound = { campsiteId ->
                            navController.popBackStack()
                            navController.navigate("entrant/home/details/${Uri.encode(campsiteId)}")
                        })
                }

                composable(OWNER_HOME_BOOKED_DATES_ROUTE) {
                    val bookedDatesController: OwnerBookedDatesController = viewModel(
                        factory = OwnerBookedDatesController.createFactory())
                    OwnerBookedDatesScreen(bookedDatesController, onBack = { navController.popBackStack() })
                }

                // The nearby map (WOW factor: map view). A campsite opens its usual details.
                composable(ENTRANT_NEARBY_ROUTE) {
                    val nearbyController: NearbyMapController = viewModel(factory = NearbyMapController.Factory)
                    NearbyMapScreen(nearbyController, onBack = { navController.popBackStack() },
                        onCampsiteClick = { campsiteId ->
                            navController.navigate("entrant/home/details/${Uri.encode(campsiteId)}")
                        })
                }

                composable(
                    ENTRANT_DETAILS_ROUTE,
                    arguments = listOf(navArgument("campsiteId") { type = NavType.StringType }),
                ) { entry ->
                    val campsiteId = requireNotNull(entry.arguments?.getString("campsiteId"))
                    val campsiteController: CampsiteController = viewModel(
                        key = "entrant-details-$campsiteId",
                        factory = CampsiteController.createFactory(campsiteId),
                    )
                    val lotteryController: LotteryController = viewModel(
                        key = "entrant-lottery-$campsiteId",
                        factory = LotteryController.createFactory(campsiteId),
                    )
                    val reviewController: CampsiteReviewController = viewModel(
                        key = "entrant-reviews-$campsiteId",
                        factory = CampsiteReviewController.createFactory(campsiteId),
                    )
                    val ratingController: CampsiteRatingController = viewModel(
                        key = "entrant-rating-$campsiteId",
                        factory = CampsiteRatingController.createFactory(campsiteId),
                    )
                    CampsiteScreen(campsiteController, lotteryController, onBack = { navController.popBackStack() },
                        onLotteryClick = { lotteryId -> navController.navigate(
                            "entrant/home/details/${Uri.encode(campsiteId)}/lottery/${Uri.encode(lotteryId)}") },
                        reviewController = reviewController, ratingController = ratingController,
                        onQrCodeClick = { navController.navigate("entrant/home/details/${Uri.encode(campsiteId)}/qr") })
                }

                // The full-size QR code, so an entrant can share or save it.
                composable(ENTRANT_QR_ROUTE, arguments = listOf(
                    navArgument("campsiteId") { type = NavType.StringType },
                )) { entry ->
                    val campsiteId = requireNotNull(entry.arguments?.getString("campsiteId"))
                    val qrController: CampsiteQrCodeController = viewModel(
                        key = "entrant-qr-$campsiteId",
                        factory = CampsiteQrCodeController.createFactory(campsiteId),
                    )
                    CampsiteQrCodeScreen(controller = qrController, onBack = { navController.popBackStack() })
                }

                composable(ENTRANT_LOTTERY_ROUTE, arguments = listOf(
                    navArgument("campsiteId") { type = NavType.StringType },
                    navArgument("lotteryId") { type = NavType.StringType },
                )) { entry ->
                    val campsiteId = requireNotNull(entry.arguments?.getString("campsiteId"))
                    val lotteryId = requireNotNull(entry.arguments?.getString("lotteryId"))
                    val parent = remember(entry) {
                        // A future direct entry has no campsite parent; own its controllers safely.
                        try { navController.getBackStackEntry(ENTRANT_DETAILS_ROUTE) }
                        catch (_: IllegalArgumentException) { entry }
                    }
                    val campsiteController: CampsiteController = viewModel(viewModelStoreOwner = parent,
                        key = "entrant-details-$campsiteId", factory = CampsiteController.createFactory(campsiteId))
                    val lotteryController: LotteryController = viewModel(viewModelStoreOwner = parent,
                        key = "entrant-lottery-$campsiteId", factory = LotteryController.createFactory(campsiteId))
                    EntrantLotteryDetailsScreen(lotteryController, campsiteController, lotteryId,
                        onBack = { navController.popBackStack() })
                }

                composable(OWNER_ADD_ROUTE) { entry ->
                    val addController: OwnerCampsiteAddController =
                        viewModel(factory = OwnerCampsiteAddController.Factory)
                    OwnerCampsiteAddScreen(
                        controller = addController,
                        onClose = { navController.popBackStack() },
                        onPickLocation = {
                            val form = addController.state.value.form
                            navController.navigate(
                                ownerMapPickerRoute(
                                    returnTo = OWNER_PICKER_RETURN_ADD,
                                    campsiteId = "",
                                    initialLat = form.latitude,
                                    initialLng = form.longitude,
                                    initialPinName = form.locationPinName,
                                ),
                            )
                        },
                        onSaved = { newCampsite ->
                            // The register form's screen leaves the back stack,
                            // so the next registration starts on a blank form.
                            // Popping back to the list keeps Back returning to it.
                            navController.navigate(ownerDetailsRoute(newCampsite.id)) {
                                popUpTo(AppTab.OWNER_CAMPSITES.route)
                            }
                            snackbarScope.launch { snackbarHostState.showSnackbar(registeredMessage) }
                        },
                    )
                }

                composable(
                    route = OWNER_MAP_PICKER_ROUTE,
                    arguments = listOf(
                        navArgument("returnTo") { type = NavType.StringType },
                        navArgument("campsiteId") { type = NavType.StringType; defaultValue = "" },
                        navArgument("lat") { type = NavType.StringType; defaultValue = "" },
                        navArgument("lng") { type = NavType.StringType; defaultValue = "" },
                        navArgument("pinName") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val args = entry.arguments ?: Bundle.EMPTY
                    val returnTo = args.getString("returnTo").orEmpty()
                    val pickerCampsiteId = args.getString("campsiteId").orEmpty()
                    val initialLat = args.getString("lat")?.toDoubleOrNull()
                    val initialLng = args.getString("lng")?.toDoubleOrNull()
                    val initialPinName = args.getString("pinName")?.ifBlank { null }

                    val mapController: MapLocationController = viewModel(
                        factory = MapLocationController.createFactory(initialLat, initialLng, initialPinName),
                    )

                    // The controller the confirmed pin goes to. Getting it during
                    // composition, from the entry this picker was opened from, means
                    // the map picker passes the pin to the same register or edit form.
                    val confirmLocation: (Double, Double, String?) -> Unit = when (returnTo) {
                        OWNER_PICKER_RETURN_EDIT -> {
                            val editEntry = remember(entry) { navController.getBackStackEntry(OWNER_EDIT_ROUTE) }
                            val editController: OwnerCampsiteEditController = viewModel(
                                viewModelStoreOwner = editEntry,
                                key = "edit_${pickerCampsiteId}",
                                factory = OwnerCampsiteEditController.createFactory(pickerCampsiteId),
                            )
                            ({ lat, lng, name -> editController.onLocationPinSet(lat, lng, name) })
                        }
                        // Any other return target is the register form.
                        else -> {
                            val addEntry = remember(entry) { navController.getBackStackEntry(OWNER_ADD_ROUTE) }
                            val addController: OwnerCampsiteAddController = viewModel(
                                viewModelStoreOwner = addEntry,
                                factory = OwnerCampsiteAddController.Factory,
                            )
                            ({ lat, lng, name -> addController.onLocationPinSet(lat, lng, name) })
                        }
                    }

                    MapLocationScreen(
                        controller = mapController,
                        onClose = { navController.popBackStack() },
                        onLocationConfirmed = { lat, lng, name ->
                            confirmLocation(lat, lng, name)
                            navController.popBackStack()
                        },
                    )
                }

                composable(OWNER_DETAILS_ROUTE) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId").orEmpty()
                    val detailsController: OwnerCampsiteDetailsController = viewModel(
                        key = "details_${campsiteId}",
                        factory = OwnerCampsiteDetailsController.createFactory(campsiteId),
                    )
                    OwnerCampsiteDetailsScreen(
                        controller = detailsController,
                        onBack = { navController.popBackStack() },
                        onEditClick = { navController.navigate(ownerEditRoute(campsiteId)) },
                        onBookedDatesClick = {
                            navController.navigate(ownerBookedDatesRoute(campsiteId))
                        },
                        onQrCodeClick = { navController.navigate(ownerQrRoute(campsiteId)) },
                        onLotteryClick = { lotteryId -> navController.navigate(ownerLotteryDetailsRoute(lotteryId)) },
                    )
                }

                composable(OWNER_EDIT_ROUTE) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId").orEmpty()
                    val editController: OwnerCampsiteEditController = viewModel(
                        key = "edit_${campsiteId}",
                        factory = OwnerCampsiteEditController.createFactory(campsiteId),
                    )
                    OwnerCampsiteEditScreen(
                        controller = editController,
                        onClose = { navController.popBackStack() },
                        onPickLocation = {
                            val editState = editController.state.value
                            navController.navigate(
                                ownerMapPickerRoute(
                                    returnTo = OWNER_PICKER_RETURN_EDIT,
                                    campsiteId = campsiteId,
                                    initialLat = editState.latitude,
                                    initialLng = editState.longitude,
                                    initialPinName = editState.locationPinName,
                                ),
                            )
                        },
                        onSaved = {
                            navController.popBackStack()
                            snackbarScope.launch { snackbarHostState.showSnackbar(savedMessage) }
                        },
                    )
                }

                composable(OWNER_QR_ROUTE) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId").orEmpty()
                    val qrController: CampsiteQrCodeController = viewModel(
                        key = "qr_${campsiteId}",
                        factory = CampsiteQrCodeController.createFactory(campsiteId),
                    )
                    CampsiteQrCodeScreen(
                        controller = qrController,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(OWNER_LOTTERY_NEW_ROUTE) {
                    val newLotteryController: NewLotteryController =
                        viewModel(factory = NewLotteryController.Factory)
                    NewLotteryScreen(
                        controller = newLotteryController,
                        onClose = { navController.popBackStack() },
                        onCreated = { lottery ->
                            // The wizard's screen leaves the back stack, so the
                            // next lottery starts on a blank form. Popping back
                            // to the tab keeps Back returning to its list.
                            navController.navigate(ownerLotteryDetailsRoute(lottery.id)) {
                                popUpTo(AppTab.OWNER_LOTTERIES.route)
                            }
                        },
                    )
                }

                composable(OWNER_LOTTERY_EDIT_ROUTE) { entry ->
                    val lotteryId = requireNotNull(entry.arguments?.getString("lotteryId"))
                    val controller: NewLotteryController = viewModel(
                        key = "edit_lottery_$lotteryId",
                        factory = NewLotteryController.createFactory(lotteryId),
                    )
                    NewLotteryScreen(
                        controller = controller,
                        onClose = { navController.popBackStack() },
                        onCreated = { navController.popBackStack() },
                    )
                }

                composable(OWNER_BOOKED_DATES_ROUTE) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId").orEmpty()
                    val bookedDatesController: OwnerBookedDatesController = viewModel(
                        key = "booked_${campsiteId}",
                        factory = OwnerBookedDatesController.createFactory(campsiteId),
                    )
                    OwnerBookedDatesScreen(bookedDatesController, onBack = { navController.popBackStack() })
                }

                composable(SETTINGS_ROUTE) {
                    SettingScreen(
                        name = state.profile?.name.orEmpty(),
                        notificationsOn = state.profile?.notificationsOn ?: true,
                        onNotificationsChange = profileController::onSetNotificationsOn,
                        onBack = { navController.popBackStack() },
                        saveFailed = state.error == ProfileError.SAVE_FAILED,
                        onDeleteProfile = profileController::onDeleteProfile,
                        isDeleting = state.isDeleting,
                        deleteFailed = state.error == ProfileError.DELETE_FAILED,
                        canDelete = state.profile?.let { !it.removed && !it.ownerBanned } ?: true,
                    )
                }

                composable(FEATURED_PREFERENCES_ROUTE) {
                    FeaturedPreferencesScreen(profileController, onBack = { navController.popBackStack() })
                }

                composable(OWNER_LOTTERY_DETAILS_ROUTE) { entry ->
                    val lotteryId = entry.arguments?.getString("lotteryId").orEmpty()
                    val detailsController: OwnerLotteryDetailsController = viewModel(
                        key = "lottery_details_${lotteryId}",
                        factory = OwnerLotteryDetailsController.createFactory(lotteryId),
                    )
                    OwnerLotteryDetailsScreen(
                        controller = detailsController,
                        onBack = { navController.popBackStack() },
                        onEditClick = { navController.navigate(ownerLotteryEditRoute(lotteryId)) },
                        onWaitingListClick = {
                            // The joined waiting list's screen (US 02.09.01).
                            navController.navigate(ownerLotteryWaitingListRoute(lotteryId))
                        },
                        onMessageWaitingListClick = {
                            navController.navigate("owner/waitlist-message/${Uri.encode(lotteryId)}")
                        },
                        onSentMessagesClick = {
                            navController.navigate("owner/sent-notifications")
                        },
                        onResultsClick = { navController.navigate(ownerLotteryResultsRoute(lotteryId)) },
                    )
                }

                composable("owner/waitlist-message/{lotteryId}") { entry ->
                    val id = requireNotNull(entry.arguments?.getString("lotteryId"))
                    val messages: WaitingListMessagesController = viewModel(factory = WaitingListMessagesController.Factory)
                    ComposeWaitingListMessage(id, messages) { navController.popBackStack() }
                }

                composable("owner/sent-notifications") {
                    val messages: WaitingListMessagesController = viewModel(factory = WaitingListMessagesController.Factory)
                    SentWaitingListMessages(messages) { navController.popBackStack() }
                }

                composable(OWNER_LOTTERY_RESULTS_ROUTE) { entry ->
                    val lotteryId = entry.arguments?.getString("lotteryId").orEmpty()
                    val resultsController: OwnerWaitingListController = viewModel(
                        key = "lottery_results_${lotteryId}",
                        factory = OwnerWaitingListController.createFactory(lotteryId, includeContacts = false),
                    )
                    OwnerLotteryResultsScreen(resultsController, onBack = { navController.popBackStack() })
                }

                composable(ADMIN_MODERATION_ROUTE) { entry ->
                    val campsiteId = entry.arguments?.getString("campsiteId").orEmpty()
                    val moderationController: AdminCampsiteModerationController = viewModel(
                        key = "admin_moderation_${campsiteId}",
                        factory = AdminCampsiteModerationController.createFactory(campsiteId),
                    )
                    AdminCampsiteModerationScreen(moderationController,
                        onBack = { navController.popBackStack() })
                }

                composable(ADMIN_PROFILE_DETAILS_ROUTE) { entry ->
                    val deviceId = entry.arguments?.getString("deviceId").orEmpty()
                    val detailsController: AdminProfileDetailsController = viewModel(
                        key = "admin_profile_details_${deviceId}",
                        factory = AdminProfileDetailsController.createFactory(deviceId),
                    )
                    AdminProfileDetailsScreen(detailsController,
                        onBack = { navController.popBackStack() },
                        onProfileRemoved = {
                            navController.popBackStack()
                            snackbarScope.launch { snackbarHostState.showSnackbar(profileRemovedMessage) }
                        })
                }

                composable(OWNER_LOTTERY_WAITING_LIST_ROUTE) { entry ->
                    val lotteryId = entry.arguments?.getString("lotteryId").orEmpty()
                    val waitingListController: OwnerWaitingListController = viewModel(
                        key = "lottery_waiting_list_${lotteryId}",
                        factory = OwnerWaitingListController.createFactory(lotteryId),
                    )
                    OwnerWaitingListScreen(
                        controller = waitingListController,
                        onBack = { navController.popBackStack() },
                        onResults = { id -> navController.navigate(ownerLotteryResultsRoute(id)) },
                    )
                }

                composable(EDIT_PROFILE_ROUTE) {
                    val profile = state.profile
                    if (profile != null) {
                        // Flow 18: the profile photo (US 01.08.02).
                        val photoController: ProfilePhotoController =
                            viewModel(factory = ProfilePhotoController.Factory)
                        val photo by photoController.state.collectAsStateWithLifecycle()
                        EditProfileScreen(
                            name = profile.name,
                            email = profile.email,
                            phone = profile.phone,
                            saveFailed = state.error == ProfileError.SAVE_FAILED,
                            photoUrl = photo.photoUrl,
                            photoSaving = photo.saving,
                            photoFailed = photo.failed,
                            onPhotoPicked = photoController::onPhotoPicked,
                            hasPhoto = photo.hasPhoto,
                            onRemovePhoto = photoController::onRemovePhoto,
                            onCancel = {
                                profileController.onEditProfileClosed()
                                navController.popBackStack()
                            },
                            onSave = { name, email, phone ->
                                profileController.onSaveProfile(name, email, phone) {
                                    navController.popBackStack()
                                }
                            },
                        )
                    }
                }

                composable(FIRST_LAUNCH_ROUTE) {
                    FirstLaunchScreen(
                        onGetStarted = { name ->
                            profileController.onFinishFirstLaunch(name)
                            navController.navigate(tabs.first().route) {
                                popUpTo(FIRST_LAUNCH_ROUTE) { inclusive = true }
                            }
                        },
                        saveFailed = state.error == ProfileError.SAVE_FAILED,
                    )
                }
            }
        }
    }
}

/**
 * The first screen of the owner campsites tab: the owner's campsites, leading
 * to the register form (US 02.01.01) or a campsite's details.
 */
@Composable
private fun OwnerCampsitesList(navController: NavHostController) {
    val listController: OwnerCampsiteListController =
        viewModel(factory = OwnerCampsiteListController.Factory)
    OwnerCampsiteListScreen(
        controller = listController,
        onCampsiteClick = { campsite ->
            navController.navigate(ownerDetailsRoute(campsite.id))
        },
        onRegisterClick = { navController.navigate(OWNER_ADD_ROUTE) },
    )
}

/**
 * The first screen of the admin campsites tab: every campsite, published or
 * not, with its name, owner and location, leading to its details and
 * moderation (US 03.04.01, 03.09.01, 03.10.01).
 */
@Composable
private fun AdminCampsitesList(navController: NavHostController) {
    val listController: AdminCampsiteListController =
        viewModel(factory = AdminCampsiteListController.Factory)
    AdminCampsiteListScreen(
        controller = listController,
        onCampsiteClick = { campsite ->
            navController.navigate(adminModerationRoute(campsite.id))
        },
    )
}

/**
 * The first screen of the admin profiles tab: every profile, with the
 * person's name and roles, leading to their full details (US 03.05.01).
 */
@Composable
private fun AdminProfilesList(navController: NavHostController) {
    val listController: AdminProfileListController =
        viewModel(factory = AdminProfileListController.Factory)
    AdminProfileListScreen(
        controller = listController,
        onProfileClick = { profile ->
            navController.navigate(adminProfileDetailsRoute(profile.deviceId))
        },
    )
}

/** The admin images tab: every uploaded image, with a remove action for each (US 03.06.01). */
@Composable
private fun AdminImagesList() {
    val listController: AdminImageListController =
        viewModel(factory = AdminImageListController.Factory)
    AdminImageListScreen(controller = listController)
}

/**
 * The first screen of the owner lotteries tab: the owner's lotteries in their
 * Active, Upcoming and Completed buckets, leading to the "New lottery" wizard
 * (US 02.04.01) or a lottery's details (US 02.04.06).
 */
@Composable
private fun OwnerLotteriesList(navController: NavHostController) {
    val listController: OwnerLotteryListController =
        viewModel(factory = OwnerLotteryListController.Factory)
    OwnerLotteryListScreen(
        controller = listController,
        onLotteryClick = { lottery ->
            navController.navigate(ownerLotteryDetailsRoute(lottery.id))
        },
        onNewLotteryClick = { navController.navigate(OWNER_LOTTERY_NEW_ROUTE) },
    )
}

/** `true` when [currentRoute] is [tab] or one of its sub screens. */
private fun isSelectedTab(tab: AppTab, currentRoute: String?): Boolean {
    if (currentRoute == null) return false
    if (currentRoute.startsWith("${tab.route}/")) return true
    // The map picker is opened from the owner registrations and edits.
    if (tab == AppTab.OWNER_CAMPSITES && currentRoute.startsWith("owner/map-picker")) return true
    return currentRoute == tab.route
}

/**
 * Opens [tab] the way a nav bar should: going back to the first tab instead of
 * piling up screens, and keeping each tab's scroll position.
 */
private fun NavHostController.navigateToTab(tab: AppTab) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
