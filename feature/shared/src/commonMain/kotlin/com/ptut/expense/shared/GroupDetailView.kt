package com.ptut.expense.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.GlassBackdrop
import com.ptut.expense.design.GlassSurface
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassSource
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.rememberGlassBackdrop
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.shared.GroupRemoval
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.ReactionKind
import com.ptut.expense.domain.shared.SharedTextLimits
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.platform.notify.rememberNotificationAsk
import com.ptut.expense.sync.push.pushConfigured
import com.ptut.expense.ui.play.PlayStamp
import com.ptut.expense.ui.play.StampTone
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyGroupedCard
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyPlaceholderBlock
import com.ptut.expense.ui.sky.SkyProgress
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTopBar
import com.ptut.expense.ui.sky.skyArrive

/** #137: p27's sky field over a white sheet of expenses and payments, with the ink add button. */
@Composable
fun GroupDetailView(
    uiState: GroupDetailUiState,
    onBack: () -> Unit,
    onSettleUp: (from: String, to: String) -> Unit,
    onBalances: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** #194: enter a refused expense again, with its amount and description filled in. */
    onAddAgain: (amount: String, description: String) -> Unit = { _, _ -> },
    invite: GroupInvite = GroupInvite(),
    /** #185: set up a repeat, or open one to change or stop it. */
    /** Null leaves "Repeat an expense" out of the menu (#116). */
    onRepeat: (() -> Unit)? = {},
    onOpenRepeat: ((String) -> Unit)? = null,
    /** Edit group, and Delete or Leave from the "···" menu. */
    manage: GroupManage = GroupManage(),
    /** Pull down on a shared group to sync now, not at the next tick. */
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    /** #64: Expenses, Balances and Activity. */
    tabs: GroupTabsState = GroupTabsState(),
    /** #94–#97: play's rows in the menu. */
    play: GroupPlayEntries = GroupPlayEntries(),
) {
    val text = LocalCopy.current.shared
    // Only when the group had to be found first; one opened from the Shared tab is there already.
    val arrive = Modifier.skyArrive(ready = uiState != GroupDetailUiState.Loading)
    when (uiState) {
        GroupDetailUiState.Loading -> Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.tertiaryContainer)) {
            SkyTopBar(title = text.group, onBack = onBack)
            // The balance's place, then the expenses under it.
            SkyLoadingRows(
                loading = true,
                rows = GROUP_LOADING_ROWS,
                modifier = Modifier.padding(top = Spacing.md),
                top = { SkyPlaceholderBlock(Modifier.fillMaxWidth().height(SkySizes.reportChart).padding(bottom = Spacing.md)) },
            )
        }

        GroupDetailUiState.Missing -> Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.tertiaryContainer)) {
            SkyTopBar(title = text.group, onBack = onBack)
            SkyEmptyState(
                headline = text.thisGroupIsGone,
                body = "${text.detail.goneBody} ${text.detail.ledgerUnchanged}",
                status = text.detail.goneStatus,
                statusIcon = PtutIcon.Check.image,
                cta = text.detail.backToShared,
                onCta = onBack,
                modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
            )
        }

        is GroupDetailUiState.Loaded -> Loaded(
            uiState, onBack, onSettleUp, onBalances, onAddExpense, onOpenExpense, invite, onRepeat, onOpenRepeat, manage, refreshing, onRefresh, tabs, modifier.then(arrive), play, onAddAgain,
        )
    }
}

private const val GROUP_LOADING_ROWS = 4

@Composable
private fun Loaded(
    state: GroupDetailUiState.Loaded,
    onBack: () -> Unit,
    onSettleUp: (String, String) -> Unit,
    onBalances: () -> Unit,
    onAddExpense: () -> Unit,
    onOpenExpense: (String) -> Unit,
    invite: GroupInvite,
    onRepeat: (() -> Unit)?,
    onOpenRepeat: ((String) -> Unit)?,
    manage: GroupManage,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    tabs: GroupTabsState,
    modifier: Modifier = Modifier,
    play: GroupPlayEntries = GroupPlayEntries(),
    onAddAgain: (amount: String, description: String) -> Unit = { _, _ -> },
) {
    val text = LocalCopy.current.shared
    var menu by rememberSaveable { mutableStateOf(false) }
    var inviteStep by rememberSaveable { mutableStateOf<String?>(null) }
    val ask = rememberNotificationAsk()
    // A shared group's changes arrive as notifications, so the app asks, but only after something
    // happens here: the invite sheet closes, or a new row lands while the screen is open. Asked on
    // open, the dialog came before the reader knew why. The OS stops asking once answered.
    val rowCount = state.days.sumOf { it.rows.size }
    var seenRows by rememberSaveable { mutableStateOf<Int?>(null) }
    var inviteSheetShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.isShared, inviteStep == null, rowCount) {
        if (inviteStep != null) {
            inviteSheetShown = true
            return@LaunchedEffect
        }
        val grew = seenRows?.let { rowCount > it } == true
        seenRows = rowCount
        if (state.isShared && pushConfigured && (grew || inviteSheetShown)) {
            inviteSheetShown = false
            ask.request()
        }
    }
    var manageStep by rememberSaveable { mutableStateOf<String?>(null) }
    var openPayment by rememberSaveable { mutableStateOf<String?>(null) }
    var askRemovePayment by rememberSaveable { mutableStateOf(false) }
    var autoOpened by rememberSaveable { mutableStateOf(false) }
    // Opened by itself after Create, the sheet asks first: nothing reaches Firebase until
    // "Make an invite link" is tapped. Invite people in the menu is that tap already.
    var askFirst by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(invite.openOnStart, state.canInvite) {
        if (invite.openOnStart && state.canInvite && !autoOpened) {
            autoOpened = true
            askFirst = true
            inviteStep = if (invite.signedIn) STEP_SHEET else STEP_SIGN_IN
        }
    }
    val startInvite: () -> Unit = {
        askFirst = false
        if (invite.signedIn) {
            invite.onInvite()
            inviteStep = STEP_SHEET
        } else {
            inviteStep = STEP_SIGN_IN
        }
    }
    // The feed scrolls under the add button, which shows it through iOS glass (#123).
    val glass = rememberGlassBackdrop()
    val pull = rememberPullToRefreshState()
    val list = rememberLazyListState()
    Box(
        modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .pullToRefresh(isRefreshing = refreshing, state = pull, enabled = state.canRefresh, onRefresh = onRefresh),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Back and the menu stay; the name rises into the bar as the big header scrolls under it.
            CollapsingGroupBar(name = state.name, list = list, onBack = onBack, onMenu = { menu = true })
            LazyColumn(Modifier.fillMaxSize().glassSource(glass), state = list) {
                item(key = "header") {
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.ptut.heroBg).padding(bottom = Spacing.lg)) {
                        GroupHeader(
                            state,
                            onSignIn = { inviteStep = STEP_SIGN_IN_AGAIN },
                            onSettleUp = onSettleUp,
                            refreshing = refreshing,
                            onRetrySync = onRefresh,
                            onAddAgain = onAddAgain,
                        )
                    }
                }
                play.allSquare?.let { square -> item(key = "all-square") { AllSquareCard(square) } }
                stickyHeader(key = "tabs") { GroupTabRow(tabs.selected, activityCount = tabs.activity?.fresh?.size ?: 0, onSelect = tabs.onSelect) }
                when (tabs.selected) {
                    GroupTab.Expenses -> expensesTab(
                        state,
                        onOpenRepeat = onOpenRepeat,
                        onOpenExpense = onOpenExpense,
                        onOpenPayment = { openPayment = it },
                        onAddExpense = onAddExpense,
                        onInvite = startInvite,
                    )

                    GroupTab.Balances -> balancesTab(state, tabs.balances, onSimplify = tabs.onSimplify, onSettle = onSettleUp)

                    GroupTab.Activity -> activityTab(tabs.activity, onOpenExpense = onOpenExpense, onOpenPayment = { openPayment = it })
                }
                item { Spacer(Modifier.height(SkySizes.pillClearance)) }
            }
        }
        // #65: an empty group asks for its first expense in place, so the + waits until there is one.
        if (state.hasActivity) {
            AddButton(glass, onClick = onAddExpense, modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.md))
        }
        // Below the status bar, so the spinner never sits under the clock.
        PullToRefreshDefaults.Indicator(
            state = pull,
            isRefreshing = refreshing,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = SkySizes.topBar),
        )
    }

    if (menu) {
        // One filled action, then five rows as in Settings (p21); what changes the group sits one step down.
        SkyBottomSheet(onDismissRequest = { menu = false }) { sheet ->
            fun pick(then: () -> Unit): () -> Unit = {
                sheet.close {
                    menu = false
                    then()
                }
            }
            Row(
                modifier = Modifier.padding(top = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GroupTile(icon = state.icon, ink = false, name = state.name)
                Column(Modifier.weight(1f)) {
                    Text(state.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text.home.peopleCount(state.members.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (state.canInvite) {
                SkyButton(
                    text.invitePeople,
                    onClick = pick(startInvite),
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                )
            }
            SkyGroupedCard(
                rows = state.menuEntries(offersRepeat = onRepeat != null).map<GroupMenuEntry, @Composable () -> Unit> { entry ->
                    when (entry) {
                        GroupMenuEntry.WhoPaysWhom -> {
                            { MenuRow(PtutIcon.Payments, text.whoPaysWhom, onClick = pick(onBalances)) }
                        }

                        GroupMenuEntry.RepeatAnExpense -> {
                            { MenuRow(PtutIcon.Sync, text.detail.repeatAnExpense, onClick = pick(onRepeat ?: {})) }
                        }

                        GroupMenuEntry.Activity -> {
                            { MenuRow(PtutIcon.History, text.activity, onClick = pick { tabs.onSelect(GroupTab.Activity) }) }
                        }

                        GroupMenuEntry.GroupSettings -> {
                            { MenuRow(PtutIcon.Settings, text.detail.groupSettings, value = text.detail.groupSettingsLine, onClick = pick { manageStep = STEP_SETTINGS }) }
                        }
                    }
                },
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.padding(top = Spacing.md),
            )
            val playRows = groupPlayRows(play, ::pick)
            if (playRows.isNotEmpty()) {
                SkyGroupedCard(rows = playRows, color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(top = Spacing.s12))
            }
        }
    }

    when (manageStep) {
        STEP_SETTINGS -> GroupSettingsSheet(state, onPick = { manageStep = it }, onDismiss = { manageStep = null })

        STEP_EDIT -> EditGroupSheet(
            name = state.name,
            type = state.type,
            icon = state.icon,
            onSave = { name, type, icon ->
                manageStep = null
                manage.onEdit(name, type, icon)
            },
            onDismiss = { manageStep = null },
        )

        STEP_PROMPTPAY -> PromptPaySheet(
            current = state.myPromptPay,
            onSave = { typed -> manage.onSetPromptPay(typed).also { saved -> if (saved) manageStep = null } },
            onDismiss = { manageStep = null },
        )

        STEP_REMOVE -> RemoveGroupSheet(
            name = state.name,
            removal = state.removal,
            settled = state.settled,
            action = manage.action,
            onConfirm = manage.onRemove,
            onDismiss = {
                manageStep = null
                manage.onDismissError()
            },
        )

        STEP_ADD_PEOPLE -> AddPeopleSheet(
            people = state.addable,
            onAdd = { members ->
                manageStep = null
                manage.onAddPeople(members)
            },
            onDismiss = { manageStep = null },
        )

        STEP_REMOVE_PEOPLE -> RemovePeopleSheet(
            others = state.others,
            onRemove = manage.onRemoveMember,
            onDismiss = { manageStep = null },
        )
    }

    // Gone when another phone removed it meanwhile, and the sheet goes with it.
    val payment = state.days.flatMap { it.rows }.filterIsInstance<GroupFeedRow.Payment>().firstOrNull { it.id == openPayment }
    when {
        payment == null -> Unit

        askRemovePayment -> RemovePaymentSheet(
            shared = state.isShared,
            onConfirm = {
                askRemovePayment = false
                openPayment = null
                manage.onRemovePayment(payment.id)
            },
            onDismiss = { askRemovePayment = false },
        )

        else -> PaymentSheet(
            row = payment,
            onRemove = { askRemovePayment = true },
            onDismiss = { openPayment = null },
            reactions = play.reactions[payment.id],
            onReact = { kind -> play.onReact(payment.id, kind) },
        )
    }

    when (inviteStep) {
        STEP_SIGN_IN -> SignInSheet(
            reason = text.detail.signInReason(state.name),
            onSignedIn = {
                if (!askFirst) invite.onInvite()
                inviteStep = STEP_SHEET
            },
            onDismiss = { inviteStep = null },
        )

        STEP_SHEET -> InviteSheet(
            groupName = state.name,
            invite = state.invite,
            action = invite.action,
            isCreator = state.isCreator,
            onNewLink = invite.onNewLink,
            onSwitchOff = invite.onSwitchOff,
            onDismiss = { inviteStep = null },
            onTryAgain = invite.onInvite,
            onMakeLink = if (askFirst && state.invite == null) {
                {
                    askFirst = false
                    invite.onInvite()
                }
            } else {
                null
            },
        )

        // The screen's polling syncs as soon as the account is back (#218).
        STEP_SIGN_IN_AGAIN -> SignInSheet(
            reason = text.sync.signInAgainReason,
            onSignedIn = { inviteStep = null },
            onDismiss = { inviteStep = null },
        )
    }
}

/**
 * The pinned top bar, as UIKit's large title runs it: the header's name scrolls under the bar, and once
 * it is gone the small title fades in on its own clock, not the finger's, and out the same way.
 */
@Composable
private fun CollapsingGroupBar(name: String, list: LazyListState, onBack: () -> Unit, onMenu: () -> Unit) {
    val text = LocalCopy.current.shared
    val motion = MaterialTheme.ptutMotion
    val nameRow = with(LocalDensity.current) { SkySizes.groupFab.toPx() }
    val collapsed by remember(list) {
        derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset >= nameRow }
    }
    val shown by animateFloatAsState(
        targetValue = if (collapsed) 1f else 0f,
        animationSpec = if (ptutReduceMotion) {
            snap()
        } else {
            tween(motion.scrim.inWholeMilliseconds.toInt(), easing = if (collapsed) motion.standard else motion.exit)
        },
    )
    Box(Modifier.fillMaxWidth().background(MaterialTheme.ptut.heroBg).clipToBounds()) {
        SkyTopBar(
            title = "",
            onBack = onBack,
            trailing = { SkyBarIconAction(icon = PtutIcon.MoreHoriz, label = text.detail.more, onClick = onMenu) },
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.ptut.heroOn,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = Sizes.minTouchTarget + Spacing.sm)
                .graphicsLayer { alpha = shown }
                .semantics { heading() },
        )
    }
}

/** Edit group, people, and Delete or Leave: what the menu's sheets call, and how the last call is going. */
data class GroupManage(
    val action: GroupActionState = GroupActionState(),
    /** #199: true when the text was a PromptPay ID (or empty) and was saved. */
    val onSetPromptPay: (String) -> Boolean = { true },
    val onEdit: (name: String, type: GroupType, icon: String) -> Unit = { _, _, _ -> },
    /** [anyway] leaves although changes could not be sent (#218). */
    val onRemove: (anyway: Boolean) -> Unit = {},
    val onDismissError: () -> Unit = {},
    val onAddPeople: (List<NewMember>) -> Unit = {},
    val onRemoveMember: (memberId: String, name: String) -> Unit = { _, _ -> },
    /** #218: takes a recorded payment out of the balances, with Undo. */
    val onRemovePayment: (paymentId: String) -> Unit = {},
)

/**
 * One line of the group menu: Settings' row (p21) with its glyph in a white circle. [danger] is
 * the way out of the group, in the warning red and with no chevron, since it asks before it acts.
 */
@Composable
private fun MenuRow(icon: PtutIcon, label: String, onClick: () -> Unit, value: String? = null, danger: Boolean = false) {
    val ink = if (danger) MaterialTheme.ptut.warnInk else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(SkySizes.rowCircle)
                .clip(CircleShape)
                .background(if (danger) MaterialTheme.ptut.warnBg else MaterialTheme.colorScheme.tertiaryContainer),
        ) {
            Icon(icon.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = ink)
            value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (!danger) {
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Sizes.settingsTrailing))
        }
    }
}

/** The second step of the menu: name, PromptPay and people, and the way out kept apart in red. */
@Composable
private fun GroupSettingsSheet(state: GroupDetailUiState.Loaded, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.shared.detail
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        fun pick(step: String): () -> Unit = { sheet.close { onPick(step) } }
        Text(text.groupSettings, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        SkyGroupedCard(
            rows = state.settingsEntries().mapNotNull<GroupSettingsEntry, @Composable () -> Unit> { entry ->
                when (entry) {
                    GroupSettingsEntry.EditGroup -> {
                        { MenuRow(PtutIcon.Edit, text.editGroup, onClick = pick(STEP_EDIT)) }
                    }

                    GroupSettingsEntry.MyPromptPay -> {
                        { MenuRow(PtutIcon.AccountBalanceWallet, text.myPromptPay, value = state.myPromptPay, onClick = pick(STEP_PROMPTPAY)) }
                    }

                    GroupSettingsEntry.AddPeople -> {
                        { MenuRow(PtutIcon.GroupAdd, text.addPeople, onClick = pick(STEP_ADD_PEOPLE)) }
                    }

                    GroupSettingsEntry.RemoveSomeone -> {
                        { MenuRow(PtutIcon.Group, text.removeSomeone, onClick = pick(STEP_REMOVE_PEOPLE)) }
                    }

                    GroupSettingsEntry.LeaveOrDelete -> null
                }
            },
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(top = Spacing.md),
        )
        SkyGroupedCard(
            rows = listOf({ MenuRow(PtutIcon.Delete, state.removal.label(), onClick = pick(STEP_REMOVE), danger = true) }),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.padding(top = Spacing.s12),
        )
    }
}

private fun GroupRemoval.label(): String {
    val text = AppText.copy.shared.detail
    return when (this) {
        GroupRemoval.DeleteHere -> text.deleteGroup
        GroupRemoval.DeleteForEveryone -> text.deleteForEveryone
        GroupRemoval.Leave -> text.leaveGroup
    }
}

/** Name and type; the type sets the icon unless the group keeps the one it had. */
@Composable
private fun EditGroupSheet(name: String, type: GroupType, icon: String, onSave: (String, GroupType, String) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current
    var typed by rememberSaveable { mutableStateOf(name) }
    var picked by rememberSaveable { mutableStateOf(type) }
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.shared.detail.editGroup, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        FlowRow(
            modifier = Modifier.padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            GroupType.entries.forEach { option ->
                SkyChip(label = option.label(), selected = option == picked, onClick = { picked = option })
            }
        }
        SharedTextField(value = typed, onValueChange = { typed = it.take(SharedTextLimits.GROUP_NAME) }, label = text.shared.groupName, modifier = Modifier.padding(top = Spacing.md))
        SkyButton(
            text.common.save,
            onClick = {
                val newName = typed.trim()
                val newType = picked
                sheet.close { onSave(newName, newType, if (newType == type) icon else newType.defaultIcon()) }
            },
            enabled = typed.isNotBlank() && (typed.trim() != name || picked != type),
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
    }
}

/**
 * #199: your own PromptPay ID for this group, so whoever pays you sees a QR. Others see it masked
 * except inside the QR their bank app reads.
 */
@Composable
internal fun PromptPaySheet(current: String?, onSave: (String) -> Boolean, onDismiss: () -> Unit) {
    val text = LocalCopy.current
    var typed by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    SkyBottomSheet(onDismissRequest = onDismiss) {
        Text(text.shared.detail.myPromptPay, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(
            if (current == null) text.shared.detail.promptPayAdd else text.shared.detail.promptPayNow(current),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SharedTextField(
            value = typed,
            onValueChange = {
                typed = it.filter { c -> c.isDigit() || c == '-' || c == ' ' }
                wrong = false
            },
            label = text.shared.detail.promptPayField,
            placeholder = "08x xxx xxxx",
            modifier = Modifier.padding(top = Spacing.md),
        )
        if (wrong) {
            Text(text.shared.detail.promptPayWrong, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.ptut.warnInk, modifier = Modifier.padding(top = Spacing.xs))
        }
        SkyButton(
            if (typed.isBlank() && current != null) text.shared.detail.takeItOff else text.common.save,
            onClick = { wrong = !onSave(typed) },
            enabled = typed.isNotBlank() || current != null,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
    }
}

/** #218: names added after Create, from people you know or typed. A shared group's new names join from the link. */
@Composable
private fun AddPeopleSheet(people: List<Person>, onAdd: (List<NewMember>) -> Unit, onDismiss: () -> Unit) {
    val words = LocalCopy.current.shared.detail
    var typed by rememberSaveable { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<NewMember>() }
    val adding = chosen.withTyped(typed)
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(words.addPeople, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(words.addPeopleNote, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        PeoplePicker(people = people, chosen = chosen, typed = typed, onTyped = { typed = it })
        SkyButton(words.addPeople, onClick = { sheet.close { onAdd(adding) } }, enabled = adding.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
    }
}

/** #218: the creator archives a name; past splits keep it. Each removal is asked once more. */
@Composable
private fun RemovePeopleSheet(others: List<GroupPersonUiModel>, onRemove: (id: String, name: String) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current
    val words = text.shared.detail
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val person = others.firstOrNull { it.id == asking }
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        if (person == null) {
            Text(words.removeSomeone, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            others.forEach { other ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = SkySizes.transactionRow),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                ) {
                    MemberAvatar(label = other.name.trim().firstOrNull()?.uppercase() ?: "?", isMe = false)
                    Text(other.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    SkyTextAction(label = text.shared.expense.remove, onClick = { asking = other.id }, enabled = true, ink = MaterialTheme.ptut.warnInk)
                }
            }
        } else {
            Text(words.removeAsk(person.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            Text(words.removeBody(person.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
            if (!person.settled) {
                Text(words.removeUnsettled(person.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.ptut.warnInk, modifier = Modifier.padding(top = Spacing.xs))
            }
            Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                SkyButton(text.common.keepIt, onClick = { asking = null }, kind = SkyButtonKind.Outline, modifier = Modifier.weight(1f))
                SkyButton(
                    text.shared.expense.remove,
                    onClick = {
                        sheet.close {
                            onRemove(person.id, person.name)
                            onDismiss()
                        }
                    },
                    kind = SkyButtonKind.Danger,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Asked before anything goes. Unsettled balances are said out loud, because they go too. */
@Composable
private fun RemoveGroupSheet(
    name: String,
    removal: GroupRemoval,
    settled: Boolean,
    action: GroupActionState,
    onConfirm: (anyway: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val text = LocalCopy.current
    val words = text.shared.detail
    // #218: Leave stopped because changes could not be sent; the second tap leaves without them.
    val unsent = action.waiting > 0
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(
            when (removal) {
                GroupRemoval.Leave -> words.leaveAsk(name)
                else -> words.deleteAsk(name)
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        Text(
            when (removal) {
                GroupRemoval.DeleteHere -> words.deleteHereBody
                GroupRemoval.DeleteForEveryone -> words.deleteForEveryoneBody
                GroupRemoval.Leave -> words.leaveBody
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        if (!settled) {
            Text(
                words.notSettled,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.ptut.warnInk,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
        if (unsent) {
            Text(words.notSent(action.waiting), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.ptut.warnInk, modifier = Modifier.padding(top = Spacing.xs))
        }
        action.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.xs))
        }
        if (action.working) {
            Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SkyProgress()
                Text(if (removal == GroupRemoval.Leave) words.leaving else words.deleting, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            SkyButton(text.common.keepIt, onClick = { sheet.close(onDismiss) }, kind = SkyButtonKind.Outline, modifier = Modifier.weight(1f))
            SkyButton(
                when {
                    unsent -> words.leaveAnyway
                    removal == GroupRemoval.Leave -> words.leave
                    else -> text.common.delete
                },
                onClick = { onConfirm(unsent) },
                kind = SkyButtonKind.Danger,
                enabled = !action.working,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** #190's half of the group screen: whether this phone is signed in, and what the invite buttons do. */
data class GroupInvite(
    /** #141: straight after Create, the invite sheet opens by itself, once. */
    val openOnStart: Boolean = false,
    val signedIn: Boolean = false,
    val action: InviteActionState = InviteActionState(),
    val onInvite: () -> Unit = {},
    val onNewLink: () -> Unit = {},
    val onSwitchOff: () -> Unit = {},
)

private const val STEP_SIGN_IN = "sign-in"
private const val STEP_SIGN_IN_AGAIN = "sign-in-again"
private const val STEP_ADD_PEOPLE = "add-people"
private const val STEP_REMOVE_PEOPLE = "remove-people"
private const val STEP_SETTINGS = "settings"
private const val STEP_EDIT = "edit"
private const val STEP_PROMPTPAY = "promptpay"
private const val STEP_REMOVE = "remove"
private const val STEP_SHEET = "sheet"

/** A member who has not joined yet, still only a name. */
internal const val NOT_JOINED_ALPHA = 0.6f

@Composable
internal fun ExpenseRow(row: GroupFeedRow.Expense, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Spacing.s20, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupTile(icon = row.icon, ink = true)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.isNew) NewDot()
                Text(row.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(row.word, style = MaterialTheme.typography.bodySmall, color = row.tone.ink())
            Text(row.amount, style = MaterialTheme.typography.titleMedium, color = row.tone.ink())
        }
    }
}

/** #218: one payment, what it was, and the way to take it back out of the balances. */
@Composable
private fun PaymentSheet(
    row: GroupFeedRow.Payment,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    reactions: PaymentReactionsUiModel? = null,
    onReact: (ReactionKind?) -> Unit = {},
) {
    val text = LocalCopy.current.shared.payment
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.detailTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
        Text(row.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.xxs))
        Text(row.amount, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.xs))
        Text(row.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        Text(row.occurred, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(row.recorded, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        reactions?.let { ReactionRow(it, onReact, Modifier.padding(top = Spacing.md)) }
        SkyButton(text.remove, onClick = { sheet.close(onRemove) }, kind = SkyButtonKind.DangerOutline, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
    }
}

/** #218: asked before a payment leaves the balances; Undo still follows in the toast. */
@Composable
private fun RemovePaymentSheet(shared: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val copy = LocalCopy.current
    val text = copy.shared.payment
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.removeAsk, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(
            if (shared) text.removeBodyShared else text.removeBodyLocal,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(text.remove, onClick = { sheet.close(onConfirm) }, kind = SkyButtonKind.Danger, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(copy.common.keepIt, onClick = { sheet.close(onDismiss) }, kind = SkyButtonKind.Outline, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
    }
}

/** p27: a settlement sits in the same feed with a neutral tile and no word. Tapping it opens it (#218). */
@Composable
internal fun PaymentRow(row: GroupFeedRow.Payment, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = Spacing.s20, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(MaterialTheme.colorScheme.surface),
        ) {
            Icon(PtutIcon.Cash.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.isNew) NewDot()
                Text(row.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(row.amount, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** p27: a floating add button that keeps the group as context, in ruby like every Add. */
@Composable
private fun AddButton(glass: GlassBackdrop, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = LocalCopy.current.shared.detail.addAnExpense
    GlassSurface(
        backdrop = glass,
        shape = CircleShape,
        fill = MaterialTheme.ptut.signature,
        tint = ADD_GLASS_TINT,
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(SkySizes.groupFab)
            .tappable(CircleShape, Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Icon(PtutIcon.Add.image, contentDescription = null, tint = MaterialTheme.ptut.onSignature, modifier = Modifier.size(SkySizes.barGlyph))
    }
}

/** Ruby glass over the feed: the white plus keeps 6.68:1 (day) and 4.70:1 (night) even over white. */
private const val ADD_GLASS_TINT = 0.9f

/** A row another member added since the last visit (research finding 5). Ruby: something waits for you. */
@Composable
internal fun NewDot() {
    val label = LocalCopy.current.shared.detail.newRow
    Box(
        Modifier
            .padding(end = Spacing.xs)
            .size(SkySizes.newDot)
            .clip(CircleShape)
            .background(MaterialTheme.ptut.signature)
            .semantics { contentDescription = label },
    )
}

/** #94–#97: the wheel, the trip's end and recap, and the month's awards, each only while its part is on. */
private fun groupPlayRows(play: GroupPlayEntries, pick: (() -> Unit) -> () -> Unit): List<@Composable () -> Unit> {
    val text = AppText.copy.play.group
    return listOfNotNull(
        play.onWheel?.let { open -> { MenuRow(PtutIcon.LocalActivity, text.wheelOpen, onClick = pick(open)) } },
        play.tripEnded?.let { ended ->
            { MenuRow(PtutIcon.Place, text.tripEnded, value = if (ended) text.tripOpenRecap else text.tripEndedLine, onClick = pick { play.onTripEnded(!ended) }) }
        },
        play.onRecap?.let { open -> { MenuRow(PtutIcon.BarChart, text.tripOpenRecap, onClick = pick(open)) } },
        play.onAwards?.let { open -> { MenuRow(PtutIcon.EmojiEvents, text.awardsOpen, onClick = pick(open)) } },
    )
}

/** #95: everyone is settled, and a stamp is in this phone's book. Ink and sky, never ruby (R3). */
@Composable
private fun AllSquareCard(square: AllSquareUiModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm)
            .padding(top = Spacing.sm)
            .clip(PtutRadii.r20)
            .background(MaterialTheme.ptut.accent)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(square.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.ptut.accentOn)
            Text(square.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.ptut.accentOn)
            if (ptutCrewOn) {
                Row(Modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.Bottom) {
                    MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Idle, width = SkySizes.crewSmall)
                    MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Cheer, width = SkySizes.crewSmall)
                    MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Idle, width = SkySizes.crewSmall)
                }
            }
        }
        PlayStamp(face = square.stampFace, caption = square.stampCaption, tone = StampTone.Sky, contentDescription = square.title)
    }
}

/** #95 (D10): three words as pills; tapping mine again takes it back. Who sent each shows under them. */
@Composable
private fun ReactionRow(reactions: PaymentReactionsUiModel, onReact: (ReactionKind?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(reactions.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            reactions.options.forEach { option ->
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (option.chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .heightIn(min = PlaySizes.step)
                        .tappable(CircleShape, Role.Button) { onReact(if (option.chosen) null else option.kind) }
                        .clip(CircleShape)
                        .background(if (option.chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                        .padding(horizontal = Spacing.s12, vertical = Spacing.s10),
                )
            }
        }
        reactions.sent.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
