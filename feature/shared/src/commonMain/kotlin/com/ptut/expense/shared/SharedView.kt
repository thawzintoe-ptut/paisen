package com.ptut.expense.shared

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.CardPart
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SharedArt
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.TappableArea
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ink
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.raised
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.SharedTextLimits
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.sync.InviteLinks
import com.ptut.expense.ui.sky.AmountSize
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyCardPiece
import com.ptut.expense.ui.sky.SkyChange
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyChoice
import com.ptut.expense.ui.sky.SkyChoiceSheet
import com.ptut.expense.ui.sky.SkyGroupedCard
import com.ptut.expense.ui.sky.SkyKeyValueRow
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkySharedKey
import com.ptut.expense.ui.sky.SkyStatusPill
import com.ptut.expense.ui.sky.SkyStatusPillTone
import com.ptut.expense.ui.sky.SkySubChip
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyViewAllPill
import com.ptut.expense.ui.sky.SkyWordsAndPill
import com.ptut.expense.ui.sky.largeText
import com.ptut.expense.ui.sky.skyArrive
import com.ptut.expense.ui.sky.skyItem
import com.ptut.expense.ui.sky.skyShared

/** #136, with #141's ways of making a group: the + choice, New group, and New person. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun SharedView(
    uiState: SharedUiState,
    /** The search field is gone; the shell still passes this. */
    onSearch: (String) -> Unit,
    onCreateGroup: (name: String, type: GroupType, icon: String, members: List<NewMember>, currency: String) -> Unit,
    onAddPerson: (name: String, personId: String?) -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenActivity: () -> Unit,
    modifier: Modifier = Modifier,
    /** #190: a code typed by hand, for an invite that came as text rather than a link. */
    onJoinCode: (String) -> Unit = {},
    /** #141: "People >", everyone you split with. Null draws no row (#116). */
    onOpenPeople: (() -> Unit)? = {},
    /** The next-step card: record the one payment you owe, from you to them in that group. */
    onPay: (groupId: String, fromMemberId: String, toMemberId: String, amount: String) -> Unit = { _, _, _, _ -> },
    /** #194: the reader has seen a change a group no longer here would not take. */
    onDismissLost: (String) -> Unit = {},
    /** A bill whose group is picked, or made, on the way. */
    onSplitBill: () -> Unit = {},
) {
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val people = when (uiState) {
        SharedUiState.Loading -> emptyList()
        is SharedUiState.Empty -> uiState.people
        is SharedUiState.Ready -> uiState.knownPeople
    }

    val arrive = Modifier.skyArrive(ready = uiState != SharedUiState.Loading)
    val list = rememberLazyListState()
    val scroll = rememberScrollState()
    val body: @Composable (Modifier) -> Unit = { inner ->
        Box(inner.fillMaxSize()) {
            // Group cards' place, under the bar, until the groups are read.
            SkyLoadingRows(loading = uiState == SharedUiState.Loading, rows = SHARED_LOADING_ROWS, modifier = Modifier.padding(top = SkySizes.topBar + Spacing.md))
            when (uiState) {
                SharedUiState.Loading -> Unit

                is SharedUiState.Empty -> NothingShared(
                    scroll = scroll,
                    onSplitBill = onSplitBill,
                    // One tap, one group: a trip by default, renamed later in Group settings if it is not one.
                    onStartGroup = { onCreateGroup(GroupType.Trip.label(), GroupType.Trip, GroupType.Trip.defaultIcon(), emptyList(), Home.money.code) },
                    onJoinCode = { sheet = SHEET_CODE },
                    modifier = arrive,
                )

                is SharedUiState.Ready -> Balances(
                    state = uiState,
                    list = list,
                    onAdd = { sheet = SHEET_CHOICE },
                    onPay = onPay,
                    onSignIn = { sheet = SHEET_SIGN_IN },
                    onOpenGroup = onOpenGroup,
                    onOpenActivity = onOpenActivity,
                    onOpenPeople = onOpenPeople,
                    onJoinCode = { sheet = SHEET_CODE },
                    modifier = arrive,
                )
            }
        }
    }
    // Above everything, and only when there is something: what was typed and did not go is never hidden.
    if (uiState.lost.isEmpty()) {
        body(modifier.skyGround())
    } else {
        Column(modifier.skyGround()) {
            LostChanges(uiState.lost, onDismissLost)
            body(Modifier.weight(1f))
        }
    }

    when (sheet) {
        SHEET_CHOICE -> AddChoiceSheet(
            onSplitBill = {
                sheet = null
                onSplitBill()
            },
            onNewGroup = { sheet = SHEET_GROUP },
            onNewPerson = { sheet = SHEET_PERSON },
            onJoinCode = { sheet = SHEET_CODE },
            onDismiss = { sheet = null },
        )

        SHEET_GROUP -> NewGroupSheet(
            startType = GroupType.Trip,
            people = people,
            onCreate = { name, type, icon, members, currency ->
                sheet = null
                onCreateGroup(name, type, icon, members, currency)
            },
            onDismiss = { sheet = null },
        )

        SHEET_PERSON -> NewPersonSheet(
            people = people,
            onAdd = { name, personId ->
                sheet = null
                onAddPerson(name, personId)
            },
            onDismiss = { sheet = null },
        )

        SHEET_CODE -> JoinCodeSheet(
            onJoin = { code ->
                sheet = null
                onJoinCode(code)
            },
            onDismiss = { sheet = null },
        )

        // The tab's polling syncs as soon as the account is back (#218).
        SHEET_SIGN_IN -> SignInSheet(
            reason = LocalCopy.current.shared.sync.signInAgainReason,
            onSignedIn = { sheet = null },
            onDismiss = { sheet = null },
        )
    }
}

/** #194: one line per change a group that has left this phone would not take, each put away with Done. */
@Composable
private fun LostChanges(lost: List<LostChangeUiModel>, onDismiss: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.md, vertical = Spacing.xs)) {
        lost.forEach { change ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(change.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                SkyTextAction(label = LocalCopy.current.common.done, onClick = { onDismiss(change.id) }, enabled = true)
            }
        }
    }
}

/** The net on the sky, its two halves in one line, the payment to make next, then groups, people and activity. */
@Composable
private fun Balances(
    state: SharedUiState.Ready,
    list: LazyListState,
    onAdd: () -> Unit,
    onPay: (String, String, String, String) -> Unit,
    onSignIn: () -> Unit,
    onOpenGroup: (String) -> Unit,
    onOpenActivity: () -> Unit,
    onOpenPeople: (() -> Unit)?,
    onJoinCode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.shared
    LazyColumn(state = list, modifier = modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().heightIn(min = SkySizes.topBar), verticalAlignment = Alignment.CenterVertically) {
                    // Join first: it is the one people look for when a friend sends a code.
                    SkyBarIconAction(icon = PtutIcon.Key, label = text.home.joinWithCode, onClick = onJoinCode)
                    Text(
                        text.title,
                        style = MaterialTheme.ptutType.sectionTitle,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    SkyBarIconAction(icon = PtutIcon.GroupAdd, label = text.home.newGroupOrPerson, onClick = onAdd)
                }
                // None while only solo groups have no balance (#131). A second money gets its own
                // figure and line under the first, never one sum (#48).
                state.overall.forEachIndexed { index, line ->
                    SharedHero(
                        label = line.label,
                        amount = line.amount,
                        tint = line.tone.ink(),
                        money = line.money,
                        size = if (index == 0) AmountSize.Page else AmountSize.Card,
                        modifier = Modifier.padding(top = if (index == 0) Spacing.xs else Spacing.md),
                    )
                    if (line.showHalves) HalvesLine(line, modifier = Modifier.padding(top = Spacing.xs))
                }
                state.payNext?.let { pay ->
                    PayNextCard(
                        title = pay.title,
                        line = pay.line,
                        onClick = { onPay(pay.groupId, pay.fromMemberId, pay.toMemberId, pay.amount) },
                        modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
                    )
                }
                // #196: one quiet line while a change waits; nothing when all is sent.
                SkyChange(target = state.syncLine) { line ->
                    line?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.s12))
                    }
                }
                if (state.signedOut) SkyTextAction(label = text.signIn, onClick = onSignIn, enabled = true)
            }
        }
        items(state.groups, key = { it.id }) { group ->
            val first = group.id == state.groups.first().id
            // More air under the balance than between two cards.
            val firstTop = if (state.payNext == null) Spacing.s12 else SkySizes.cardGap
            SkyCardPiece(CardPart.of(first, last = group.id == state.groups.last().id), skyItem().padding(top = firstTop.takeIf { first } ?: Spacing.none)) {
                GroupRow(group, onClick = { onOpenGroup(group.id) }, modifier = Modifier.padding(top = if (first) Spacing.s6 else Spacing.none))
            }
        }
        if (onOpenPeople != null) {
            item { PeopleCard(state.people, onClick = onOpenPeople, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap)) }
        }
        item {
            Box(Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap).glassCard().padding(horizontal = Spacing.sm, vertical = Spacing.s6)) {
                LinkRow(icon = PtutIcon.History, label = text.activity, onClick = onOpenActivity)
            }
            Spacer(Modifier.height(SkySizes.pillClearance))
        }
    }
}

/** The two halves of the net in one line; what you owe keeps the ink of money going out. */
@Composable
private fun HalvesLine(line: OverallUiModel, modifier: Modifier = Modifier) {
    val owe = MaterialTheme.ptut.signatureInk
    Text(
        buildAnnotatedString {
            append(line.owedLine)
            line.oweLine?.let { oweLine ->
                append(Separators.DOT)
                withStyle(SpanStyle(color = owe)) { append(oweLine) }
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun GroupRow(group: SharedGroupRowUiModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupAvatar(group.name, group.type)
        WordsAndMoney(
            words = {
                SkyName(group.name, modifier = Modifier.skyShared(SkySharedKey(group.id, SkySharedKey.Part.Name)))
                Text(group.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // What others wrote since this phone last opened the group.
                group.news?.let { news ->
                    Text(news, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.ptut.signatureInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            },
            money = {
                // Settled is a word, not ฿0.00.
                if (group.settled) {
                    SkyStatusPill(group.word, tone = SkyStatusPillTone.Good)
                } else {
                    if (group.tone != BalanceTone.Settled) SkyAmount(group.amount, color = group.tone.ink())
                    Text(group.word, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
        )
    }
}

/** A row's words with its money at the end. Large text puts the money under them, or the name is cut to a few letters. */
@Composable
internal fun RowScope.WordsAndMoney(words: @Composable ColumnScope.() -> Unit, money: @Composable ColumnScope.() -> Unit) {
    if (largeText) {
        Column(Modifier.weight(1f)) {
            words()
            money()
        }
    } else {
        Column(Modifier.weight(1f), content = words)
        Column(horizontalAlignment = Alignment.End, content = money)
    }
}

/** Everyone you split with in one row that slides. The whole card opens People, and "View all" shows the press. */
@Composable
private fun PeopleCard(people: List<SharedPersonUiModel>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    TappableArea(CircleShape, Role.Button, onClick, modifier.fillMaxWidth().glassCard()) { press ->
        Column(Modifier.padding(vertical = Spacing.s6)) {
            SkyWordsAndPill(
                words = { Text(LocalCopy.current.shared.people, style = MaterialTheme.ptutType.sectionTitle, color = scheme.onSurface) },
                pill = { SkyViewAllPill(press = press) },
                ink = scheme.primary,
                modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.minTouchTarget).padding(horizontal = Spacing.sm),
                press = press,
            )
            if (people.isNotEmpty()) {
                FaceRow {
                    people.forEach { PersonBalanceFace(it) }
                }
            }
        }
    }
}

/** The words, then the amount, while money is open. Settled is a tick, and still the word to a screen reader; nothing shared yet is neither. */
@Composable
private fun PersonBalanceFace(person: SharedPersonUiModel) {
    PersonFace(name = person.name, face = person.face, ticked = person.settled, spoken = if (person.settled) "${person.name}, ${person.word}" else person.name) {
        if (person.tone != BalanceTone.Settled) {
            Text(person.word, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            SkyAmount(person.amount, color = person.tone.ink())
        }
    }
}

/** Activity's way in, drawn as a row people can see is tappable: a glyph on a circle, the name and a chevron. */
@Composable
private fun LinkRow(icon: PtutIcon, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(MaterialTheme.ptut.raised),
        ) {
            Icon(icon.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/**
 * p34. The art's line "People live only on this phone, and nobody is notified" stopped being true
 * when groups started to sync (13 Oct), so the copy is #136's.
 */
@Composable
private fun NothingShared(scroll: ScrollState, onSplitBill: () -> Unit, onStartGroup: () -> Unit, onJoinCode: () -> Unit, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = Spacing.md),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().heightIn(min = SkySizes.topBar),
        ) {
            Text(text.title, style = MaterialTheme.ptutType.sectionTitle, color = MaterialTheme.colorScheme.onSurface)
        }
        Box(
            Modifier
                .padding(top = Spacing.sm)
                .fillMaxWidth()
                .aspectRatio(SkySizes.illustrationRatio)
                .glassCard(PtutRadii.r28),
            contentAlignment = Alignment.Center,
        ) { SharedArt() }
        Text(
            text.home.emptyTitle,
            style = MaterialTheme.ptutType.sheetTitle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.md),
        )
        Text(
            text.home.emptyBody,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(text.expense.splitBill, onClick = onSplitBill, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(text.home.startGroup, onClick = onStartGroup, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
        SkyTextAction(
            label = text.home.haveInviteCode,
            onClick = onJoinCode,
            enabled = true,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.xs),
        )
        Spacer(Modifier.height(SkySizes.pillClearance))
    }
}

/** #57: the + on the Shared top bar asks which. A bill is what most people come for, so it leads; a code joins instead of adding, so it stands apart. */
@Composable
private fun AddChoiceSheet(onSplitBill: () -> Unit, onNewGroup: () -> Unit, onNewPerson: () -> Unit, onJoinCode: () -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.shared
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        fun pick(choice: () -> Unit): () -> Unit = { sheet.close(choice) }
        Text(text.home.add, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.md, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            SplitBillCard(onClick = pick(onSplitBill))
            SkyGroupedCard(
                rows = listOf(
                    { MenuRow(PtutIcon.Group, text.newGroup, onClick = pick(onNewGroup), value = text.home.newGroupLine) },
                    { MenuRow(PtutIcon.GroupAdd, text.home.newPerson, onClick = pick(onNewPerson), value = text.home.newPersonLine) },
                ),
            )
            SkyGroupedCard(rows = listOf({ MenuRow(PtutIcon.Key, text.home.joinWithCode, onClick = pick(onJoinCode), value = text.home.joinWithCodeLine) }))
        }
    }
}

/** The sheet's one main choice, in the ink of a screen's one commitment, laid out as [MenuRow] is. */
@Composable
private fun SplitBillCard(onClick: () -> Unit) {
    val text = LocalCopy.current.shared
    val ink = MaterialTheme.colorScheme.onPrimary
    val fill = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tappable(PtutRadii.card, Role.Button, ground = Modifier.raised(PtutRadii.card, fill), onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(SkySizes.rowCircle).background(ink, CircleShape)) {
            Icon(PtutIcon.ReceiptLong.image, contentDescription = null, tint = fill, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(Modifier.weight(1f)) {
            Text(text.expense.splitBill, style = MaterialTheme.typography.titleMedium, color = ink)
            Text(text.home.splitBillLine, style = MaterialTheme.typography.bodyMedium, color = ink)
        }
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = ink, modifier = Modifier.size(Sizes.settingsTrailing))
    }
}

/** #190: the nine characters from an invite, typed by hand. Spaces and dashes are fine. */
@Composable
internal fun JoinCodeSheet(onJoin: (String) -> Unit, onDismiss: () -> Unit) {
    val words = LocalCopy.current.shared.home
    var text by rememberSaveable { mutableStateOf("") }
    val code = InviteLinks.codeIn(text)
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(words.joinWithCode, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        SharedTextField(value = text, onValueChange = { text = it }, label = words.inviteCode, placeholder = "ABC DEF GHJ", modifier = Modifier.padding(top = Spacing.md))
        Text(
            words.orPasteLink,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(
            words.join,
            onClick = { code?.let { picked -> sheet.close { onJoin(picked) } } },
            enabled = code != null,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
    }
}

/**
 * #57: name (required) and type, then the people in it. Nothing is stored until Create, and
 * closing the sheet stores nothing. #48: the currency starts on the home's and cannot change later.
 */
@Composable
private fun NewGroupSheet(
    startType: GroupType,
    people: List<Person>,
    onCreate: (String, GroupType, String, List<NewMember>, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val text = LocalCopy.current.shared
    var type by rememberSaveable { mutableStateOf(startType) }
    var name by rememberSaveable { mutableStateOf(startType.label().takeIf { startType != GroupType.Other }.orEmpty()) }
    var typed by rememberSaveable { mutableStateOf("") }
    var currency by rememberSaveable { mutableStateOf(Home.money.code) }
    var choosingCurrency by rememberSaveable { mutableStateOf(false) }
    val money = Currencies.of(currency)
    // Saveable, so the people picked so far survive a rotation.
    val chosen = rememberSaveable(saver = NewMembersSaver) { mutableStateListOf<NewMember>() }

    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.newGroup, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        FlowRow(
            modifier = Modifier.padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            listOf(GroupType.Trip, GroupType.Flat, GroupType.Couple).forEach { option ->
                SkyChip(
                    label = option.label(),
                    selected = option == type,
                    onClick = {
                        // A name that is still the last chip's word follows the new chip.
                        if (name.isBlank() || name == type.label()) name = option.label()
                        type = option
                    },
                )
            }
        }
        SharedTextField(value = name, onValueChange = { name = it.take(SharedTextLimits.GROUP_NAME) }, label = text.groupName, modifier = Modifier.padding(top = Spacing.md))
        SkyKeyValueRow(
            label = currencyCopy().currencyTitle,
            value = "${money.code}  ${money.symbol}",
            modifier = Modifier.padding(top = Spacing.xs).tappable(RectangleShape, Role.Button) { choosingCurrency = true },
        )

        Text(text.people, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.md))
        PeoplePicker(people = people, chosen = chosen, typed = typed, onTyped = { typed = it })
        SkyButton(
            text.home.create,
            // #218: a name typed but not added with Add still joins the group.
            onClick = {
                val group = name.trim()
                val members = chosen.withTyped(typed)
                val picked = type
                val code = currency
                sheet.close { onCreate(group, picked, picked.defaultIcon(), members, code) }
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
    }
    // After the sheet, so it opens on top of it.
    if (choosingCurrency) {
        SkyChoiceSheet(
            title = currencyCopy().currencyTitle,
            options = Currencies.all.map { SkyChoice(it.code, "${it.code}  ${it.symbol}") },
            chosen = currency,
            onPick = { code ->
                currency = code
                choosingCurrency = false
            },
            onDismiss = { choosingCurrency = false },
        )
    }
}

/** #57's chips of known people and "Add a name", for New group and for Add people (#218). */
@Composable
internal fun PeoplePicker(people: List<Person>, chosen: SnapshotStateList<NewMember>, typed: String, onTyped: (String) -> Unit) {
    val text = LocalCopy.current.shared
    FlowRow(
        modifier = Modifier.padding(top = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        people.forEach { person ->
            val picked = chosen.any { it.personId == person.id }
            SkySubChip(
                label = person.name,
                selected = picked,
                onClick = { chosen.toggle(person) },
            )
        }
        chosen.filter { it.personId == null }.forEach { member ->
            SkySubChip(label = member.name, selected = true, onClick = { chosen.remove(member) }, removes = true)
        }
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        SharedTextField(value = typed, onValueChange = { onTyped(it.take(SharedTextLimits.MEMBER_NAME)) }, label = text.home.addAName, modifier = Modifier.weight(1f))
        SkyTextAction(
            label = text.home.add,
            onClick = {
                chosen += NewMember(typed.trim())
                onTyped("")
            },
            // Two "Mali" rows look the same in every split picker, so a name already here is not added again.
            enabled = typed.isNotBlank() && !chosen.hasName(typed.trim()),
            modifier = Modifier.padding(start = Spacing.s12),
        )
    }
}

/** [NewMember] as name and person id pairs, for [rememberSaveable]. */
internal val NewMembersSaver = listSaver<SnapshotStateList<NewMember>, String?>(
    save = { list -> list.flatMap { listOf(it.name, it.personId) } },
    restore = { saved -> saved.chunked(2).map { (name, person) -> NewMember(name.orEmpty(), person) }.toMutableStateList() },
)

/** Taps [person] in or out. Their name typed before gives way, or they would join twice. */
internal fun MutableList<NewMember>.toggle(person: Person) {
    if (removeAll { it.personId == person.id }) return
    removeAll { it.personId == null && it.name.equals(person.name, ignoreCase = true) }
    add(NewMember(person.name, person.id))
}

/** What was picked, plus a name still in the field, unless it is one already picked. */
internal fun List<NewMember>.withTyped(typed: String): List<NewMember> {
    val name = typed.trim()
    return if (name.isEmpty() || hasName(name)) toList() else this + NewMember(name)
}

private fun List<NewMember>.hasName(name: String): Boolean = any { it.name.equals(name, ignoreCase = true) }

/** #141: one person for a one-off bill. Behind the scenes it is a group of two, named after them. */
@Composable
internal fun NewPersonSheet(people: List<Person>, onAdd: (String, String?) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.shared
    var name by rememberSaveable { mutableStateOf("") }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.home.newPerson, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        if (people.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(top = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                people.forEach { person ->
                    SkySubChip(
                        label = person.name,
                        selected = person.id == personId,
                        onClick = {
                            personId = person.id
                            name = person.name
                        },
                    )
                }
            }
        }
        SharedTextField(
            value = name,
            onValueChange = {
                name = it.take(SharedTextLimits.MEMBER_NAME)
                personId = null
            },
            label = text.home.theirName,
            modifier = Modifier.padding(top = Spacing.md),
        )
        Text(
            text.home.newPersonNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(
            text.addPerson,
            onClick = {
                val typedName = name.trim()
                val known = personId
                sheet.close { onAdd(typedName, known) }
            },
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
    }
}

private const val SHEET_CHOICE = "choice"
private const val SHEET_GROUP = "group"
private const val SHEET_PERSON = "person"
private const val SHEET_CODE = "code"
private const val SHEET_SIGN_IN = "sign-in"

private const val SHARED_LOADING_ROWS = 3

/** The one payment you owe, on the navy of what waits for you. The whole card opens it, and the pill shows the press. */
@Composable
private fun PayNextCard(title: String, line: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val on = CardFill.Waiting.ink(MaterialTheme.ptut, MaterialTheme.colorScheme)
    TappableArea(CircleShape, Role.Button, onClick, modifier.glassCard(fill = CardFill.Waiting)) { press ->
        Row(
            modifier = Modifier.padding(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(SkySizes.rowCircle).background(on.inner, CircleShape)) {
                Icon(PtutIcon.Schedule.image, contentDescription = null, tint = on.ink, modifier = Modifier.size(SkySizes.rowGlyph))
            }
            SkyWordsAndPill(
                words = {
                    Column {
                        SkyName(title, color = on.ink, maxLines = Int.MAX_VALUE)
                        line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = on.quiet) }
                    }
                },
                pill = {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = SkySizes.chip).raised().then(press).padding(horizontal = Spacing.sm).clearAndSetSemantics {}) {
                        Text(LocalCopy.current.shared.home.payAction, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                },
                modifier = Modifier.weight(1f),
                ink = on.ink,
                press = press,
            )
        }
    }
}
