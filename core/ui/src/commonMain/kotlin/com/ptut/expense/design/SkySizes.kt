package com.ptut.expense.design

import androidx.compose.ui.unit.dp

/**
 * Sky's control sizes (#151), measured off the 390pt crops at 1pt = 1.646px. [Sizes] holds the floors
 * and the sizes no artboard sets. A control painted under 48 pads its tap area to the floor.
 */
object SkySizes {
    /** Save, Confirm, Not mine, Delete: 56 tall. A small one, in a card, is painted 44 in a 48 target. */
    val button = 56.dp
    val buttonSmall = 44.dp
    val buttonSide = 22.dp
    val buttonGlyph = 20.dp

    /** Back, close, search and more: a 42 circle in a 48 target. */
    val roundButton = 42.dp
    val roundGlyph = 20.dp

    /** The shadow under a button, a chip and Add. */
    val controlShadow = 16.dp
    val controlShadowDrop = 6.dp

    /** A category chip on confirm and edit (p13, p18). The add sheet draws it a step shorter (p10). */
    val chip = 40.dp
    val sheetChip = 40.dp

    /** The ink edge around the field being typed in. */
    val focusEdge = 1.8.dp

    /** The category's own glyph before its name on the add sheet's chips. */
    val chipGlyph = 18.dp

    /** A sub-category chip on the grey box under the categories (p18), and its chosen tick. */
    val subChip = 32.dp
    val subChipTick = 16.dp

    /** Home's Today / Week / Month (p05), the ink line under the chosen one and the rule under all. */
    val tab = 48.dp
    val tabUnderline = 2.dp
    val hairline = 1.dp

    /** The Settings switch (p21): a 44 by 26 track and a 20 knob, 3 in from its edge. */
    val switchWidth = 44.dp
    val switchHeight = 26.dp
    val switchKnob = 20.dp
    val switchInset = 3.dp

    /** The rounded checkbox on edit and photo folders (p18, p22), and its tick. */
    val checkbox = 24.dp
    val checkboxCorner = 7.dp
    val checkboxTick = 16.dp

    /** History's search pill (p15) and its magnifier. */
    val search = 48.dp
    val searchGlyph = 20.dp

    /** "+ NEW CATEGORY" (p19): its height, plus glyph and dash. */
    val addRow = 54.dp
    val addGlyph = 20.dp
    val dash = 3.dp
    val dashGap = 2.dp

    /** A transaction row (p05, p15): 56 a row, the category circle 40 with its glyph at 20. */
    val transactionRow = 56.dp
    val rowCircle = 40.dp
    val rowGlyph = 20.dp

    /** The arrow beside money that came in, so income differs from spending by more than colour. */
    val moneyInArrow = 14.dp

    /** The dot on a group row another member added since the last visit. */
    val newDot = 8.dp

    /** A label and its value on confirm and detail (p13, p16), hairline included. */
    val keyValueRow = 48.dp

    /** A glass card: its corner, the light on its rim, and its shadow's blur and drop. */
    val cardCorner = 22.dp

    /** Cards sit close, as one group. */
    val cardGap = 6.dp
    val cardRim = 1.5.dp
    val cardShadow = 20.dp
    val cardShadowDrop = 12.dp

    /** The glyph on a notice card, a banner, a stat card and beside a section title. */
    val cardGlyph = 20.dp

    /** The white Fix pill on the stale banner (p06), painted inside a 48 tap area. */
    val bannerAction = 34.dp

    /** A sheet's corner: p02 puts it in the 31–34 band, and the crops of p05 and p17 measure 32. */
    val sheetCorner = 32.dp

    /** The grey handle at the top of a sheet (p10, p17). */
    val sheetHandleWidth = 36.dp
    val sheetHandleHeight = 4.dp

    /** NOT COUNTED on a review card (p08). */
    val statusPill = 22.dp

    /** The app's mark on first run (p23). */
    val brandMark = 30.dp

    /** First run's step bar (S01 to S03): three 24 by 4 segments. */
    val stepSegmentWidth = 24.dp
    val stepSegmentHeight = 4.dp

    /** A one-line field or sample row inside a first-run card (S02, S03). */
    val fieldRow = 52.dp
    val goalAmountField = 96.dp

    /** The empty state's illustration slot (p24): 342 by 220 on a 390 screen, kept as a ratio. */
    const val illustrationRatio = 342f / 220f

    /** The delete sheet's slot (p17): 322 by 130, wider and shorter than the empty state's. */
    const val deleteIllustrationRatio = 322f / 130f

    /** The money crew: beside a figure, and in the debug kit. */
    val crewBeside = 56.dp
    val crewKit = 56.dp
    val crewSmall = 40.dp
    val crewTile = 64.dp

    /** The character a full-screen moment is about. */
    val crewMoment = 150.dp

    /** First run's slot (p23): 334 by 190. */
    const val firstRunIllustrationRatio = 334f / 190f

    /** The rate under it (#181), and a member's field on p29's split. */
    val rateField = 120.dp
    val weightField = 132.dp

    /** #200: the progress ring beside "Making a link…" and the like, and its stroke. */
    val progress = 20.dp
    val progressStroke = 2.dp

    /** #190's invite QR, large enough for a camera across a table. */
    val inviteQr = 200.dp

    /** The shared "Pay me" picture: wide enough that its QR stays over half the width. */
    val payMeCard = 320.dp

    /** p31's payer and payee, the largest picture of a person. */
    val payAvatar = 64.dp

    /** A person in a row or a grid of faces: the picture, the least a cell is wide, and the most its name is. */
    val face = 52.dp
    val faceCell = 72.dp
    val faceName = 88.dp

    /** The tick on a face, the ring round it or round you, and a face in a small pile at a row's end. */
    val faceTick = 20.dp
    val faceRing = 2.dp
    val faceSmall = 28.dp

    /** The talking panel's mic, its ring, and how far a voice may push the ring out. */
    val talkMic = 72.dp
    val talkMicGlyph = 28.dp
    val talkRing = 2.dp
    val talkRingGap = 5.dp
    val talkRingReach = 9.dp

    /** The waiting arc over the slot (p33), drawn at the size that page shows it. */
    val waitingArc = 64.dp

    /** The app's mark in an empty slot with no art yet: small enough to sit inside [waitingArc]. */
    val emptyStateMark = 28.dp

    /** The drawing's tile in a compact empty state, beside its words (Today under its figure). */
    val emptyStateCompact = 112.dp

    /** The top bar (p13, p16, p18, p19): 56 tall, its glyphs at 24. */
    val topBar = 56.dp
    val barGlyph = 24.dp

    /**
     * The nav capsule: four icons, 12 in from its ends, 64 tall with a 2 white rim; a white 64 Add
     * beside it. The bar sits 16 in from each side and 8 above the system's own bottom inset.
     */
    val navBar = 64.dp
    val navEnds = 12.dp
    val navRim = 2.dp
    val navGlyph = 24.dp
    val navAdd = 64.dp
    val navAddGlyph = 25.dp
    val navAddGap = 9.dp
    val navSide = 16.dp
    val navMargin = 8.dp

    /** How far a list scrolls down before the tabs leave, so a small nudge does not move them. */
    val navHideTravel = 24.dp
    val navShadow = 12.dp

    /** How far glass blurs what scrolls under it (#123). Sky gives no value; iOS glass blurs this hard. */
    val glassBlur = 28.dp

    /**
     * What the end of a scroll leaves free under the bar (#109): its margin, its height and 24 more,
     * so the last row comes to rest clear of the capsule and Add, shadow included.
     */
    val pillClearance = navMargin + navBar + 24.dp

    /** A chart's place while its figures are still read. */
    val chart = 220.dp

    /** Every bar is a group of upright stripes: these on Reports' chart, the small ones on a card and in a meter. */
    val stripe = 2.dp
    val stripeGap = 2.5.dp
    val stripeSmall = 1.5.dp
    val stripeSmallGap = 1.5.dp

    /** Reports' chart: its tallest bar, the widest bar (ten stripes), and an empty bucket's stub (p15). */
    val reportChart = 115.dp
    val chartBar = 43.dp
    val chartStub = 5.dp

    /** V2 C24: a trip recap column a day, so a short trip is a few columns, not one block. */
    val recapDayBar = 36.dp

    /** A tab drawn as a chip, painted inside a 48 tap area. */
    val tabChip = 38.dp

    /** A keypad key (p10, p13): grey, 48 tall, the twelve of them 8 apart. */
    val key = 48.dp

    /** One person's share of a split, as a bar. */
    val shareBar = 8.dp

    /** A small card: its least height, and the seven bars or the short meter at its foot. */
    val tile = 104.dp
    val tileFoot = 24.dp
    val miniBar = 7.5.dp
    val miniBars = 20.dp
    val miniBarGap = 3.dp
    val miniMeter = 62.dp

    /** The least a small bar shows, so ฿0 and a day still to come draw as a dot. */
    val miniBarStub = 3.dp
}
