package app.frostlauncher.feature.appswitcher

import android.os.SystemClock
import android.view.ViewConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import app.frostlauncher.R
import app.frostlauncher.core.designsystem.GlassColors
import app.frostlauncher.core.designsystem.GlassLayout
import app.frostlauncher.core.designsystem.GlassMotion
import app.frostlauncher.core.designsystem.GlassTypography
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.system.MenuKey
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The recent-apps switcher, opened by pressing Home twice. Each app opened since the TV started is
 * a large card, newest nearest the home screen card at the right end; older apps stack behind
 * to the left. It opens on [initialPackage].
 *
 * Left and Right move along the row. Select opens the focused app (or, on the home screen card,
 * stays home). Up swipes the focused app away: it opens the app's App info page, where the user
 * can press Force stop; an app that was stopped leaves the row when the launcher comes back.
 * Down takes the focused app off the list without touching the app; holding Down clears the list.
 * Back leaves without changing apps: it returns to the app Home was pressed in.
 *
 * Drawing it is limited by the TV's graphics chip, so nothing hidden is drawn: only the part of
 * each card that shows ([exposedWidth]), and one still picture for the home screen.
 *
 * @param homeLayer the home screen as it is drawn, shown until the first picture is ready.
 * @param pictureHome takes a picture of the home screen as it now looks; null if it can't. The
 *   home screen card shows it (live, the card would re-render the dock's glass every frame it
 *   moves), and the switcher fades in over it.
 * @param onCovering true once a picture or the switcher's opaque background hides the home
 *   screen, so it needn't be drawn; false as the switcher leaves.
 * @param closingApp the app being swiped away; its card rises off the screen and stays up while
 *   its App info page is open.
 * @param loadedArtwork artwork that is already in memory, for a card's first frame.
 * @param holdsFocus whether focus stays in the switcher, read as focus moves. The home screen
 *   beneath asks for focus once a press of Home has scrolled it to the top, which can be after
 *   the second press opened the switcher.
 * @param isLeaving it was closed: it fades out without taking keys or focus, then calls [onGone].
 */
@Composable
fun AppSwitcher(
    apps: List<LaunchableApp>,
    initialPackage: String?,
    homeLayer: GraphicsLayer,
    pictureHome: suspend () -> ImageBitmap?,
    onCovering: (Boolean) -> Unit,
    closingApp: String?,
    loadedArtwork: (LaunchableApp) -> AppArtwork?,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    onOpenApp: (LaunchableApp) -> Unit,
    onCloseApp: (LaunchableApp) -> Unit,
    onRemoveApp: (LaunchableApp) -> Unit,
    onClearAll: () -> Unit,
    onStayHome: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    holdsFocus: () -> Boolean = { true },
    isLeaving: Boolean = false,
    onGone: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val motion = remember { SwitcherMotion() }
    // The cards, oldest first, and the home screen last.
    val cards: List<LaunchableApp?> = remember(apps, motion.removed) {
        apps.filter { it.packageName !in motion.removed } + null
    }
    val homeIndex = cards.lastIndex
    // Null is the home screen card.
    var focusedPackage by remember { mutableStateOf(initialPackage) }
    // When the focused card leaves the row (removed, or stopped from App info), focus goes to the
    // card that takes its place, which is newer.
    val lastFocused = remember { IntArray(1) { homeIndex } }
    val focusedIndex = cards.indexOfFirst { it?.packageName == focusedPackage }
        .takeIf { it >= 0 }
        ?: lastFocused[0].coerceIn(0, homeIndex)
    SideEffect { lastFocused[0] = focusedIndex }

    val position = remember { Animatable(focusedIndex.toFloat()) }
    LaunchedEffect(focusedIndex) {
        if (reduceMotion) {
            position.snapTo(focusedIndex.toFloat())
        } else {
            position.animateTo(focusedIndex.toFloat(), rowSpring)
        }
    }
    LaunchedEffect(closingApp) { motion.swipeUp(closingApp, reduceMotion) }

    var homePicture by remember { mutableStateOf<ImageBitmap?>(null) }
    val appear = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(isLeaving) {
        if (isLeaving) {
            onCovering(false)
            appear.animateTo(0f, GlassMotion.exitSpec)
            onGone()
        } else {
            // Asked for again while it was still fading out, it starts over.
            motion.reset()
            appear.animateTo(1f, appearSpring)
            onCovering(true)
        }
    }
    DisposableEffect(Unit) { onDispose { onCovering(false) } }
    val currentFocusedIndex by rememberUpdatedState(focusedIndex)
    val currentHomeIndex by rememberUpdatedState(homeIndex)
    LaunchedEffect(Unit) {
        // At once, so the home screen and its glass are drawn for the first frames only.
        homePicture = pictureHome()
        if (homePicture != null) onCovering(true)
        // Then again whenever the row rests with the home screen card in view, if the picture has
        // had time to go out of date: the clock, or the focused tile settling as the row opened.
        var takenAt = 0L
        snapshotFlow {
            position.isRunning || appear.isRunning || currentFocusedIndex < currentHomeIndex - 1
        }
            .filter { isBusyOrHidden -> !isBusyOrHidden }
            .collectLatest {
                delay(PICTURE_SETTLE_MILLIS)
                val now = SystemClock.uptimeMillis()
                if (takenAt == 0L || now - takenAt >= PICTURE_FRESH_MILLIS) {
                    pictureHome()?.let { homePicture = it }
                    takenAt = now
                }
            }
    }
    // The first frame builds only the cards on the screen; the rest follow once it has opened.
    var hasOpened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { appear.value >= 1f || position.isRunning }.first { it }
        hasOpened = true
    }

    var isSelectPressed by remember { mutableStateOf(false) }
    var isDownHeld by remember { mutableStateOf(false) }
    val downKey = remember { MenuKey(ViewConfiguration.getLongPressTimeout().toLong()) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val density = LocalDensity.current
    val row = remember(density) { RowGeometry(density) }
    val focusedApp = cards[focusedIndex]
    val homeLabel = stringResource(R.string.app_switcher_home)
    val isBusy = closingApp != null || motion.isRemoving

    fun placementOf(index: Int): CardPlacement =
        row.placement(index - position.value + motion.gapBefore(index))

    fun clearAll() {
        if (isBusy || homeIndex == 0) return
        scope.launch {
            motion.dropAll(reduceMotion)
            // Closed while Down is still held, its repeats would move around the home screen.
            snapshotFlow { isDownHeld }.first { !it }
            onClearAll()
        }
    }

    fun remove(app: LaunchableApp, index: Int) {
        if (isBusy) return
        scope.launch {
            motion.drop(app.packageName, index, reduceMotion) { onRemoveApp(app) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                // Opening: the home screen's picture fading out over the row looks the same as the
                // row fading in over the home screen, without a full-screen layer to fade.
                val picture = homePicture
                val remaining = 1f - appear.value.coerceIn(0f, 1f)
                if (picture != null && !isLeaving && remaining > 0f) {
                    drawImage(
                        image = picture,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        alpha = remaining,
                    )
                }
            }
            .graphicsLayer {
                val fades = homePicture == null || isLeaving
                alpha = if (fades) appear.value.coerceIn(0f, 1f) else 1f
                if (isLeaving) {
                    // The row grows as one picture, rendered once, not card by card every frame.
                    val settle = settleScale(appear.value)
                    scaleX = settle
                    scaleY = settle
                }
            }
            .background(BACKGROUND)
            .semantics { contentDescription = focusedApp?.label ?: homeLabel }
            .focusProperties {
                onExit = { if (holdsFocus()) cancelFocusChange() }
                onEnter = { if (!holdsFocus()) cancelFocusChange() }
            }
            .focusGroup()
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                val isDown = event.type == KeyEventType.KeyDown
                val repeatCount = event.nativeKeyEvent.repeatCount
                val isFirstDown = isDown && repeatCount == 0
                when (event.key) {
                    Key.DirectionLeft -> {
                        if (isDown && !isBusy && focusedIndex > 0) {
                            focusedPackage = cards[focusedIndex - 1]?.packageName
                        }
                        true
                    }

                    Key.DirectionRight -> {
                        if (isDown && !isBusy && focusedIndex < homeIndex) {
                            focusedPackage = cards[focusedIndex + 1]?.packageName
                        }
                        true
                    }

                    Key.DirectionUp -> {
                        if (isFirstDown && !isBusy && focusedApp != null) onCloseApp(focusedApp)
                        true
                    }

                    Key.DirectionDown -> {
                        val heldMillis = event.nativeKeyEvent.run { eventTime - downTime }
                        isDownHeld = isDown
                        if (isDown) {
                            if (downKey.onDown(repeatCount, heldMillis)) clearAll()
                        } else {
                            when (downKey.onUp(heldMillis)) {
                                MenuKey.Release.Press ->
                                    if (focusedApp != null) remove(focusedApp, focusedIndex)

                                MenuKey.Release.Hold -> clearAll()

                                MenuKey.Release.None -> Unit
                            }
                        }
                        true
                    }

                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (isFirstDown) {
                            isSelectPressed = true
                        } else if (event.type == KeyEventType.KeyUp && isSelectPressed) {
                            isSelectPressed = false
                            if (!isBusy) {
                                if (focusedApp != null) onOpenApp(focusedApp) else onStayHome()
                            }
                        }
                        true
                    }

                    Key.Back -> {
                        if (event.type == KeyEventType.KeyUp) onBack()
                        true
                    }

                    else -> false
                }
            }
            .focusProperties { canFocus = !isLeaving }
            .focusable(),
    ) {
        cards.forEachIndexed { index, app ->
            val isNearby = index in focusedIndex - FIRST_FRAME_STACK..focusedIndex + 1
            if (!hasOpened && !isNearby) return@forEachIndexed
            key(app?.packageName) {
                SwitcherCard(
                    app = app,
                    homeLayer = homeLayer,
                    homePicture = { homePicture },
                    loadedArtwork = loadedArtwork,
                    loadArtwork = loadArtwork,
                    placement = { placementOf(index) },
                    exposedWidth = {
                        // A card on its way off the screen no longer covers the one under it.
                        val lift = motion.liftOf(app?.packageName)
                        val coversThis = index < homeIndex &&
                            motion.liftOf(cards[index + 1]?.packageName) == lift
                        row.exposedWidth(
                            card = placementOf(index),
                            above = if (coversThis) placementOf(index + 1) else null,
                        )
                    },
                    lift = { motion.liftOf(app?.packageName) },
                    settle = { if (isLeaving) 1f else settleScale(appear.value) },
                )
            }
        }
        if (homeIndex > 0) {
            BasicText(
                text = stringResource(R.string.app_switcher_hint),
                style = GlassTypography.caption1.copy(color = GlassColors.secondaryLabel),
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -AppSwitcherMetrics.hintBottom),
            )
        }
    }
}

/** The switcher's measurements in pixels, worked out once rather than for every card and frame. */
private class RowGeometry(density: Density) {
    private val cardWidth = with(density) { AppSwitcherMetrics.cardWidth.toPx() }
    private val firstStep = with(density) { AppSwitcherMetrics.firstStackStep.toPx() }
    private val step = with(density) { AppSwitcherMetrics.stackStep.toPx() }
    private val corner = with(density) { AppSwitcherMetrics.cardCornerRadius.toPx() }
    private val cardsLeft = with(density) { AppSwitcherMetrics.focusedLeft.toPx() }
    private val screenWidth = with(density) { GlassLayout.screenWidth.toPx() }

    fun placement(distance: Float) = cardPlacement(distance, cardWidth, firstStep, step)

    fun exposedWidth(card: CardPlacement, above: CardPlacement?) =
        exposedWidth(card, above, cardWidth, corner, cardsLeft, screenWidth)
}

/** Cards leaving the row: swiped up to App info, or dropped off the list. */
@Stable
private class SwitcherMotion {

    /** Packages taken off the list; hidden at once, before the list itself catches up. */
    var removed by mutableStateOf(emptySet<String>())
        private set

    /** A card is on its way off the list; the row holds still until it has gone. */
    var isRemoving by mutableStateOf(false)
        private set

    /** The card moving off the screen, or [ALL]. */
    private var moving by mutableStateOf<String?>(null)

    /** Where [moving] is: -1 is off the top of the screen, 1 off the bottom. */
    private val lift = Animatable(0f)

    /** The place a removed card left empty closes up from 1 to 0. */
    private var gapIndex by mutableIntStateOf(Int.MAX_VALUE)
    private val gap = Animatable(0f)

    fun liftOf(packageName: String?): Float =
        if (packageName != null && (moving == ALL || moving == packageName)) lift.value else 0f

    fun gapBefore(index: Int): Float = if (index >= gapIndex) gap.value else 0f

    /** Raises [packageName]'s card off the top; with null, a raised card drops back. */
    suspend fun swipeUp(packageName: String?, reduceMotion: Boolean) {
        if (packageName == null && moving == null) return
        if (packageName != null) moving = packageName
        val target = if (packageName != null) -1f else 0f
        if (reduceMotion) lift.snapTo(target) else lift.animateTo(target, liftSpec)
        if (packageName == null) moving = null
    }

    /** Drops [packageName]'s card off the bottom, then closes the row over its place. */
    suspend fun drop(
        packageName: String,
        index: Int,
        reduceMotion: Boolean,
        onDropped: () -> Unit,
    ) {
        isRemoving = true
        try {
            moving = packageName
            if (!reduceMotion) lift.animateTo(1f, dropSpec)
            gapIndex = index
            gap.snapTo(if (reduceMotion) 0f else 1f)
            removed = removed + packageName
            moving = null
            lift.snapTo(0f)
            onDropped()
        } finally {
            isRemoving = false
        }
        gap.animateTo(0f, rowSpring)
    }

    /** Drops every app's card off the bottom, where they stay. */
    suspend fun dropAll(reduceMotion: Boolean) {
        isRemoving = true
        moving = ALL
        if (reduceMotion) lift.snapTo(1f) else lift.animateTo(1f, dropSpec)
    }

    /** Puts every card back in its place, with none removed. */
    suspend fun reset() {
        removed = emptySet()
        isRemoving = false
        moving = null
        gapIndex = Int.MAX_VALUE
        lift.snapTo(0f)
    }

    private companion object {
        const val ALL = "*"
    }
}

/** One card and, above it, its app's small artwork and name (the home screen card has none). */
@Composable
private fun SwitcherCard(
    app: LaunchableApp?,
    homeLayer: GraphicsLayer,
    homePicture: () -> ImageBitmap?,
    loadedArtwork: (LaunchableApp) -> AppArtwork?,
    loadArtwork: (LaunchableApp) -> Flow<AppArtwork?>,
    placement: () -> CardPlacement,
    exposedWidth: () -> Float,
    lift: () -> Float,
    settle: () -> Float,
) {
    val loaded = remember(app?.id, app?.updatedAt) { app?.let(loadedArtwork) }
    val artwork by produceState(initialValue = loaded, app?.id, app?.updatedAt) {
        if (app != null) loadArtwork(app).collect { value = it }
    }
    val density = LocalDensity.current
    val labelHeight = AppSwitcherMetrics.labelIconHeight + AppSwitcherMetrics.labelGap
    val cardTop = (GlassLayout.screenHeight - AppSwitcherMetrics.cardHeight) / 2
    val riseTravelPx = with(density) { (cardTop + AppSwitcherMetrics.cardHeight).toPx() }
    val dropTravelPx = with(density) {
        (GlassLayout.screenHeight - cardTop + labelHeight).toPx()
    }

    Column(
        modifier = Modifier
            .offset(x = AppSwitcherMetrics.focusedLeft, y = cardTop - labelHeight)
            .graphicsLayer {
                val at = placement()
                val lifted = lift()
                translationX = at.offsetX
                translationY = lifted * if (lifted < 0f) riseTravelPx else dropTravelPx
                scaleX = at.scale * settle()
                scaleY = at.scale * settle()
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(AppSwitcherMetrics.labelIconHeight),
        ) {
            if (app != null) {
                Spacer(Modifier.width(AppSwitcherMetrics.labelInset))
                CardArtwork(
                    artwork = artwork,
                    shape = labelIconShape,
                    modifier = Modifier.size(
                        AppSwitcherMetrics.labelIconWidth,
                        AppSwitcherMetrics.labelIconHeight,
                    ),
                )
                Spacer(Modifier.width(AppSwitcherMetrics.labelTextGap))
                BasicText(
                    text = app.label,
                    style = GlassTypography.headline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .width(LABEL_TEXT_WIDTH)
                        .graphicsLayer { alpha = placement().nameAlpha },
                )
            }
        }
        Spacer(Modifier.height(AppSwitcherMetrics.labelGap))
        val cardModifier = Modifier
            .size(AppSwitcherMetrics.cardWidth, AppSwitcherMetrics.cardHeight)
            .drawWithContent {
                val shown = exposedWidth()
                if (shown <= 0f) return@drawWithContent
                clipRect(right = shown) {
                    this@drawWithContent.drawContent()
                    val dim = placement().dim
                    if (dim > 0f) drawRect(Color.Black, alpha = dim)
                }
            }
        if (app == null) {
            HomeCard(homeLayer, homePicture, cardModifier)
        } else {
            CardArtwork(artwork = artwork, shape = cardShape, modifier = cardModifier)
        }
    }
}

/** The home screen, drawn small: what Home and Select on this card go back to. */
@Composable
private fun HomeCard(
    homeLayer: GraphicsLayer,
    homePicture: () -> ImageBitmap?,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .clip(cardShape)
            .drawWithContent {
                val picture = homePicture()
                if (picture != null) {
                    drawImage(
                        image = picture,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.Medium,
                    )
                } else {
                    val factor = size.width / GlassLayout.screenWidth.toPx()
                    scale(factor, pivot = Offset.Zero) {
                        drawLayer(homeLayer)
                    }
                }
                drawContent()
            },
    )
}

/**
 * An app's artwork filling a card: its TV banner fitted on its tile colour, or its icon centred
 * at half the height, as on the home screen.
 */
@Composable
private fun CardArtwork(
    artwork: AppArtwork?,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(artwork?.tileColor?.let(::Color) ?: GlassColors.neutralTile),
    ) {
        val bitmap = remember(artwork) { artwork?.icon?.asImageBitmap() }
        if (artwork != null && bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                filterQuality = FilterQuality.High,
                modifier = if (artwork.fillsTile) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxHeight(ICON_FRACTION).aspectRatio(1f)
                },
            )
        }
    }
}

/** Near-black, so the cards stand out the way the apps themselves would. */
private val BACKGROUND = Color(0xFF0C0D0E)

/** How long the row must be still before the home screen card's picture is retaken. */
private const val PICTURE_SETTLE_MILLIS = 300L

/** A picture this recent isn't retaken. */
private const val PICTURE_FRESH_MILLIS = 10_000L

/** Older cards that reach onto the screen beside the focused one, artwork and all. */
private const val FIRST_FRAME_STACK = 4

private val cardShape = RoundedCornerShape(AppSwitcherMetrics.cardCornerRadius)
private val labelIconShape = RoundedCornerShape(AppSwitcherMetrics.labelIconCornerRadius)

/** The row opens at this much extra scale and settles. */
private const val APPEAR_SCALE = 0.06f

/** Opening, the row settles from slightly larger, as if stepping back from the app. */
private fun settleScale(appear: Float) = 1f + APPEAR_SCALE * (1f - appear)

/** An icon (an app without a banner) is half the card's height. */
private const val ICON_FRACTION = 0.5f

/** Long names stop short of the next card's label. */
private val LABEL_TEXT_WIDTH: Dp = AppSwitcherMetrics.cardWidth / 2

private val rowSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

private val appearSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

private val liftSpec = tween<Float>(durationMillis = LIFT_MILLIS.toInt())

/** A card dropping off the list: quick, as the row waits for it. */
private val dropSpec = tween<Float>(durationMillis = 180, easing = FastOutLinearInEasing)
