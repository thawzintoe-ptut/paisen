package com.ptut.expense.nav

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavBackStackEntryInfo
import androidx.navigationevent.NavigationEventHistory
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.ptut.expense.design.GlassBackdrop
import com.ptut.expense.design.GlassSurface
import com.ptut.expense.design.LocalGlassOn
import com.ptut.expense.design.LocalGroundOrigin
import com.ptut.expense.design.LocalShellBackdrop
import com.ptut.expense.design.NavGlyph
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassSource
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.rememberGlassBackdrop
import com.ptut.expense.design.rememberPressScale
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.rememberScreenReader
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

/**
 * The chrome around the nav graph: a floating tab capsule with Add beside it (V2 N01–N05, #106),
 * the same on both platforms.
 *
 * The content runs to the bottom of the screen and scrolls under the bar, which is why every list
 * ends on [com.ptut.expense.design.SkySizes.pillClearance]. [slot] is the tab to light, and null
 * hides the bar: pushed screens are tasks, and the bar would cover the controls that finish them
 * (#155). Sheets are drawn by their own window, so one always covers the bar (#109).
 *
 * The bar animates here, outside [PtutNavHost], so the NavHost keeps its default transitions and
 * iOS keeps its edge back-swipe.
 *
 * [frosted] blurs what scrolls under the capsule (trend 05, #123). The content is recorded into one
 * layer that draws as usual, and the capsule draws the same layer again, blurred, behind its tabs.
 * [lively] is the reader's Play switch: off, the bar moves as it does under reduce motion (#107).
 */
@Composable
fun PtutShell(
    slot: BarDestination?,
    onSelect: (BarDestination) -> Unit,
    onAdd: () -> Unit,
    toast: @Composable () -> Unit,
    frosted: Boolean = false,
    lively: Boolean = true,
    /** The tabs slide away while a list scrolls down; off keeps them up. Add never hides. */
    hidesOnScroll: Boolean = LocalBarHidesOnScroll.current,
    content: @Composable (PaddingValues) -> Unit,
) {
    // A still screen always shows its tabs: they leave only while a list scrolls down, and a new tab starts with them up.
    var tabsUp by remember { mutableStateOf(true) }
    LaunchedEffect(slot) { tabsUp = true }
    // TalkBack and VoiceOver move by swipes that scroll the list, so with one on the tabs never hide.
    val screenReader = rememberScreenReader()
    val travel = with(LocalDensity.current) { SkySizes.navHideTravel.toPx() }
    // Counts the scrolls that kept the tabs away, so the wait below starts again after each one.
    var scrollsDown by remember { mutableIntStateOf(0) }
    val tabsOnScroll = remember(travel, hidesOnScroll, screenReader) {
        TabsOnScroll(travel) { up ->
            tabsUp = up || !hidesOnScroll || screenReader.isOn()
            if (!up) scrollsDown++
        }
    }
    // A list that got short, or a screen left alone, has no scroll to bring the tabs back.
    LaunchedEffect(tabsUp, scrollsDown) {
        if (!tabsUp) {
            delay(TABS_BACK_AFTER)
            tabsUp = true
        }
    }

    // The tab the bar last lit, so it keeps lighting it while it slides away.
    var shown by remember { mutableStateOf(slot ?: BarDestination.Today) }
    if (slot != null) shown = slot

    val push = MaterialTheme.ptutMotion.push.orStill()
    val rise = rememberBarRise(up = slot != null, push = push)
    val barShows by remember(rise) { derivedStateOf { rise.value > 0f } }

    CompositionLocalProvider(LocalGlassOn provides frosted) {
        val backdrop = rememberGlassBackdrop()
        Box(
            Modifier
                .fillMaxSize()
                .skyGround()
                // Hears what every list under it scrolled and consumes nothing.
                .nestedScroll(tabsOnScroll),
        ) {
            Box(Modifier.fillMaxSize().glassSource(backdrop)) {
                val bars = WindowInsets.systemBars
                val density = LocalDensity.current
                val start = IntOffset(bars.getLeft(density, LocalLayoutDirection.current), bars.getTop(density))
                CompositionLocalProvider(LocalGroundOrigin provides start) { content(bars.asPaddingValues()) }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = SkySizes.navMargin),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                // Above the bar, where a toast has always risen from the chrome. #216, #109: and above
                // the keyboard when one is up; the bar stays put under it.
                Box(Modifier.imePadding()) { CompositionLocalProvider(LocalShellBackdrop provides backdrop) { toast() } }
                if (barShows) {
                    NavBar(
                        selected = shown,
                        onSelect = onSelect,
                        onAdd = onAdd,
                        backdrop = backdrop,
                        still = !lively || push == 0,
                        tabsUp = tabsUp,
                        modifier = Modifier.risen { rise.value },
                    )
                }
            }
        }
    }
}

/**
 * How far up the bar is, 0 to 1. It comes and goes on the screens' own time and curve, and a back
 * swipe to a screen that has the bar, or has none, moves it under the finger as it moves the screens.
 */
@Composable
private fun rememberBarRise(up: Boolean, push: Int): Animatable<Float, AnimationVector1D> {
    val curve = MaterialTheme.ptutMotion.standard
    val back = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val rise = remember { Animatable(if (up) 1f else 0f) }
    LaunchedEffect(back, up, push) {
        val here = if (up) 1f else 0f
        val moves = back?.transitionState ?: flowOf(NavigationEventTransitionState.Idle)
        moves.collectLatest { move ->
            val under = back?.history?.value?.screenUnder()
            if (move is NavigationEventTransitionState.InProgress && under != null && push > 0) {
                val there = if (under.destination.pillSlot() != null) 1f else 0f
                rise.snapTo(lerp(here, there, move.latestEvent.progress))
            } else {
                rise.animateTo(here, tween((push * abs(here - rise.value)).toInt(), easing = curve))
            }
        }
    }
    return rise
}

/** The screen a back swipe uncovers. Null when a sheet or a form's own question takes the swipe instead. */
private fun NavigationEventHistory.screenUnder(): NavBackStackEntry? =
    (mergedHistory.getOrNull(currentIndex - 1) as? NavBackStackEntryInfo)?.visibleEntry

/** Slides and fades with [rise], read only while placing so a held swipe does not recompose the bar. */
private fun Modifier.risen(rise: () -> Float): Modifier = layout { measurable, constraints ->
    val bar = measurable.measure(constraints)
    layout(bar.width, bar.height) {
        bar.placeWithLayer(0, ((1f - rise()) * bar.height).roundToInt()) { alpha = rise() }
    }
}

/** The capsule and Add, side by side (N01). */
@Composable
private fun NavBar(
    selected: BarDestination,
    onSelect: (BarDestination) -> Unit,
    onAdd: () -> Unit,
    /** What scrolls under the capsule; off draws it solid. */
    backdrop: GlassBackdrop,
    still: Boolean,
    modifier: Modifier = Modifier,
    tabsUp: Boolean = true,
) {
    val motion = MaterialTheme.ptutMotion
    val move = motion.navIndicator.orStill()
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = SkySizes.navSide),
        horizontalArrangement = Arrangement.spacedBy(SkySizes.navAddGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The box keeps the capsule's width while it is away, so Add stays where the thumb left it.
        Box(Modifier.weight(1f)) {
            androidx.compose.animation.AnimatedVisibility(
                visible = tabsUp,
                enter = fadeIn(tween(move, easing = motion.standard)) + slideInVertically(tween(move, easing = motion.standard)) { it },
                exit = fadeOut(tween(move, easing = motion.exit)) + slideOutVertically(tween(move, easing = motion.exit)) { it },
            ) {
                NavCapsule(
                    selected = selected,
                    onSelect = onSelect,
                    backdrop = backdrop,
                    still = still,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        AddButton(onAdd = onAdd, still = still)
    }
}

/** Four icons on pale glass, with a white rim. The open tab's icon is solid; no names are drawn (FR-5). */
@Composable
private fun NavCapsule(
    selected: BarDestination,
    onSelect: (BarDestination) -> Unit,
    backdrop: GlassBackdrop,
    still: Boolean,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        backdrop = backdrop,
        shape = CircleShape,
        fill = MaterialTheme.ptut.navBg,
        tint = FROST_TINT,
        modifier = modifier.navShadow().border(SkySizes.navRim, MaterialTheme.ptut.raised, CircleShape),
    ) {
        Row(Modifier.padding(horizontal = SkySizes.navEnds).selectableGroup()) {
            BarDestination.entries.forEach { destination ->
                NavTab(
                    destination = destination,
                    selected = destination == selected,
                    still = still,
                    onSelect = { onSelect(destination) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** One tab: its icon, solid with a short pop once it is open. Its name is only read aloud. */
@Composable
private fun NavTab(
    destination: BarDestination,
    selected: Boolean,
    still: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pop = rememberPop(selected = selected, still = still)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val press = rememberPressScale(pressed = pressed, pressScale = if (still) 1f else TAB_PRESS_SCALE)
    val label = destination.label
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(SkySizes.navBar)
            .graphicsLayer {
                scaleX = press.value
                scaleY = press.value
            }
            .semantics { contentDescription = label }
            // No ripple: the icon turning solid is the answer to the tap.
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = Role.Tab,
                onClick = onSelect,
            ),
    ) {
        Icon(
            imageVector = if (selected) destination.glyph.solid else destination.glyph.outline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .size(SkySizes.navGlyph)
                .graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
        )
    }
}

/** The glyph that lights grows from 0.8 with a short bounce, so the tap is felt to land. Not on the first frame. */
@Composable
private fun rememberPop(selected: Boolean, still: Boolean): Animatable<Float, AnimationVector1D> {
    val motion = MaterialTheme.ptutMotion
    val pop = remember { Animatable(1f) }
    val settled = remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        if (selected && settled.value && !still) {
            pop.snapTo(POP_FROM)
            pop.animateTo(1f, spring(dampingRatio = motion.tabPopBounce, stiffness = motion.tabPopStiffness))
        }
        settled.value = true
    }
    return pop
}

/** A yellow circle beside the capsule. It gives under the finger, and the plus turns a quarter. */
@Composable
private fun AddButton(onAdd: () -> Unit, still: Boolean) {
    val addLabel = LocalCopy.current.shell.addByHand
    val motion = MaterialTheme.ptutMotion
    var turns by remember { mutableIntStateOf(0) }
    val turn by animateFloatAsState(
        targetValue = turns * QUARTER_TURN,
        animationSpec = if (still) snap() else spring(dampingRatio = motion.addTurnBounce, stiffness = motion.addTurnStiffness),
        label = "add turn",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SkySizes.navAdd)
            .navShadow()
            .tappable(CircleShape, Role.Button, pressScale = if (still) 1f else ADD_PRESS_SCALE) {
                if (!still) turns++
                onAdd()
            }
            .background(MaterialTheme.ptut.attention)
            .semantics { contentDescription = addLabel },
    ) {
        Icon(
            imageVector = NavGlyph.Add,
            contentDescription = null,
            tint = MaterialTheme.ptut.onAttention,
            modifier = Modifier
                .size(SkySizes.navAddGlyph)
                .graphicsLayer { rotationZ = turn },
        )
    }
}

/** The one shadow the capsule and Add share, so the two float at the same height. */
@Composable
private fun Modifier.navShadow(): Modifier = shadow(
    SkySizes.navShadow,
    CircleShape,
    ambientColor = MaterialTheme.ptut.pillShadow,
    spotColor = MaterialTheme.ptut.pillShadow,
)

/** How much of the capsule's own fill lies over the blur: enough that dark rows under it blur to soft shapes. */
private const val FROST_TINT = 0.8f

/** A lit glyph grows from this and settles with a short bounce (08b: 0.8 to 1). */
private const val POP_FROM = 0.8f

/** N01: a tab gives to 0.94 under the finger, Add to 0.92. */
private const val TAB_PRESS_SCALE = 0.94f
private const val ADD_PRESS_SCALE = 0.92f

private const val QUARTER_TURN = 90f

/** Whether the tabs leave while a list scrolls down; a test that needs them up provides false. */
val LocalBarHidesOnScroll = staticCompositionLocalOf { true }

/**
 * Tells [onTabs] when the tabs should be up. Scrolling a list down by [travel] sends them away; any
 * scroll back up, or a pull at the list's end, brings them back. It consumes nothing.
 */
internal class TabsOnScroll(private val travel: Float, private val onTabs: (up: Boolean) -> Unit) : NestedScrollConnection {
    private var down = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        when {
            consumed.y > 0f || (consumed.y == 0f && available.y < 0f) -> {
                down = 0f
                onTabs(true)
            }

            consumed.y < 0f -> {
                down -= consumed.y
                if (down >= travel) onTabs(false)
            }
        }
        return Offset.Zero
    }
}

/** Five seconds without a scroll: long enough to read a screen, short enough to give the bottom back. */
private val TABS_BACK_AFTER = 5.seconds
