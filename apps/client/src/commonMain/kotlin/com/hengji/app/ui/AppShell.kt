package com.hengji.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hengji.app.navigation.AppDestination
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.ui.components.BrandBlock
import com.hengji.app.ui.components.GlassSurface
import com.hengji.app.ui.components.HengjiInsetPanel
import com.hengji.app.ui.components.LocalOnlyBadge
import kotlinx.coroutines.flow.distinctUntilChanged

data class WindowFoldPosture(
    val hingeLeft: Dp,
    val hingeRight: Dp,
    val isSeparating: Boolean = true,
) {
    val hingeWidth: Dp
        get() = (hingeRight - hingeLeft).coerceAtLeast(0.dp)
}

@Composable
fun AdaptiveAppShell(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    onAddTransaction: () -> Unit,
    paneTitle: String = destination.label,
    allowPageSwipe: Boolean = true,
    reduceMotion: Boolean = false,
    foldPosture: WindowFoldPosture? = null,
    modifier: Modifier = Modifier,
    content: @Composable (AppDestination) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val effectiveWidth = maxWidth / fontScale
        val effectiveHeight = maxHeight / fontScale
        val validDualPane = foldPosture != null &&
            foldPosture.isSeparating &&
            foldPosture.hingeLeft >= 280.dp &&
            (maxWidth - foldPosture.hingeRight) >= 280.dp

        when {
            validDualPane -> DualPaneHingeShell(
                destination = destination,
                onDestinationChange = onDestinationChange,
                onAddTransaction = onAddTransaction,
                paneTitle = paneTitle,
                reduceMotion = reduceMotion,
                foldPosture = foldPosture,
                maxHeight = maxHeight,
                content = content,
            )
            effectiveHeight < 480.dp && effectiveWidth >= 480.dp -> RailShell(
                destination = destination,
                onDestinationChange = onDestinationChange,
                onAddTransaction = onAddTransaction,
                paneTitle = paneTitle,
                reduceMotion = reduceMotion,
                maxHeight = maxHeight,
                content = content,
            )
            effectiveWidth < 600.dp -> CompactShell(
                destination = destination,
                onDestinationChange = onDestinationChange,
                onAddTransaction = onAddTransaction,
                paneTitle = paneTitle,
                allowPageSwipe = allowPageSwipe,
                reduceMotion = reduceMotion,
                containerWidth = maxWidth,
                containerHeight = maxHeight,
                content = content,
            )
            effectiveWidth < 1060.dp -> RailShell(
                destination = destination,
                onDestinationChange = onDestinationChange,
                onAddTransaction = onAddTransaction,
                paneTitle = paneTitle,
                reduceMotion = reduceMotion,
                maxHeight = maxHeight,
                content = content,
            )
            else -> ExpandedShell(
                destination = destination,
                onDestinationChange = onDestinationChange,
                onAddTransaction = onAddTransaction,
                paneTitle = paneTitle,
                reduceMotion = reduceMotion,
                maxHeight = maxHeight,
                content = content,
            )
        }
    }
}

@Composable
private fun CompactShell(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    onAddTransaction: () -> Unit,
    paneTitle: String,
    allowPageSwipe: Boolean,
    reduceMotion: Boolean,
    containerWidth: Dp,
    containerHeight: Dp = 800.dp,
    content: @Composable (AppDestination) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val destinations = AppDestination.entries
    val ultraNarrow = containerWidth < 360.dp
    val compactSquareCover = containerWidth < 480.dp && containerHeight < 440.dp
    val contentBottomInset = if (compactSquareCover) 64.dp else 96.dp
    val dockPaddingHorizontal = if (compactSquareCover || ultraNarrow) HengjiSpacing.xs else HengjiSpacing.sm
    val dockPaddingVertical = if (compactSquareCover) 6.dp else HengjiSpacing.sm
    val dockBottomClearance = if (compactSquareCover) 66.dp else 92.dp
    val pagerState = rememberPagerState(
        initialPage = destinations.indexOf(destination).coerceAtLeast(0),
        pageCount = { destinations.size },
    )
    LaunchedEffect(destination, allowPageSwipe, reduceMotion) {
        if (allowPageSwipe) {
            val target = destinations.indexOf(destination).coerceAtLeast(0)
            if (pagerState.currentPage != target) {
                if (reduceMotion || kotlin.math.abs(target - pagerState.currentPage) > 1) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(
                        page = target,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                    )
                }
            }
        }
    }
    LaunchedEffect(pagerState, allowPageSwipe) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (allowPageSwipe) {
                    val page = destinations[settled]
                    if (page != destination) onDestinationChange(page)
                }
            }
    }

    Box(Modifier.fillMaxSize().background(tokens.canvas)) {
        if (allowPageSwipe) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                key = { destinations[it].name },
                beyondViewportPageCount = 0,
            ) { pageIndex ->
                val page = destinations[pageIndex]
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = contentBottomInset)
                        .semantics { this.paneTitle = if (page == destination) paneTitle else page.label },
                ) {
                    content(page)
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(bottom = contentBottomInset)
                    .semantics { this.paneTitle = paneTitle },
            ) {
                content(destination)
            }
        }

        GlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    horizontal = dockPaddingHorizontal,
                    vertical = dockPaddingVertical,
                ),
            shape = RoundedCornerShape(if (compactSquareCover) 22.dp else 28.dp),
            contentPadding = PaddingValues(
                horizontal = if (ultraNarrow || compactSquareCover) 4.dp else 6.dp,
                vertical = if (compactSquareCover) 4.dp else 6.dp,
            ),
        ) {
            Row(Modifier.fillMaxWidth()) {
                destinations.forEach { item ->
                    CompactDockItem(
                        item = item,
                        selected = item == destination,
                        reduceMotion = reduceMotion,
                        ultraNarrow = ultraNarrow || compactSquareCover,
                        compactHeight = compactSquareCover,
                        onClick = { onDestinationChange(item) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = if (ultraNarrow || compactSquareCover) HengjiSpacing.sm else HengjiSpacing.lg,
                    bottom = dockBottomClearance,
                ),
        ) {
            FloatingActionButton(
                onClick = onAddTransaction,
                modifier = Modifier
                    .size(
                        when {
                            compactSquareCover -> 44.dp
                            ultraNarrow -> 50.dp
                            else -> 54.dp
                        },
                    )
                    .semantics { contentDescription = "记一笔" },
                shape = RoundedCornerShape(if (compactSquareCover) 14.dp else 18.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = if (compactSquareCover) Modifier.size(20.dp) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun CompactDockItem(
    item: AppDestination,
    selected: Boolean,
    reduceMotion: Boolean,
    ultraNarrow: Boolean,
    compactHeight: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = HengjiTokens.colors
    val targetContentColor = if (selected) tokens.jade else MaterialTheme.colorScheme.onSurfaceVariant
    val targetPillColor = if (selected) tokens.jadeTint else Color.Transparent
    val contentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = tween(if (reduceMotion) 0 else 180),
    )
    val pillColor by animateColorAsState(
        targetValue = targetPillColor,
        animationSpec = tween(if (reduceMotion) 0 else 180),
    )

    Column(
        modifier = modifier
            .heightIn(
                min = when {
                    compactHeight -> 42.dp
                    ultraNarrow -> 52.dp
                    else -> 56.dp
                },
            )
            .clip(RoundedCornerShape(if (compactHeight) 16.dp else 20.dp))
            .background(pillColor)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 2.dp, vertical = if (compactHeight) 4.dp else 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            modifier = Modifier.size(if (ultraNarrow) 18.dp else 20.dp),
            tint = contentColor,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.label,
            style = if (ultraNarrow) {
                MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp)
            } else {
                MaterialTheme.typography.labelSmall
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun RailShell(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    onAddTransaction: () -> Unit,
    paneTitle: String,
    reduceMotion: Boolean,
    maxHeight: Dp,
    content: @Composable (AppDestination) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val compactHeight = maxHeight < 520.dp
    Row(Modifier.fillMaxSize()) {
        if (compactHeight) {
            Surface(
                modifier = Modifier.width(76.dp).fillMaxHeight(),
                color = tokens.cardSurface,
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    FloatingActionButton(
                        onClick = onAddTransaction,
                        modifier = Modifier.size(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "记一笔",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    AppDestination.entries.forEach { item ->
                        val selected = item == destination
                        CompactDockItem(
                            item = item,
                            selected = selected,
                            reduceMotion = reduceMotion,
                            ultraNarrow = true,
                            onClick = { onDestinationChange(item) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        } else {
            NavigationRail(
                modifier = Modifier.fillMaxHeight(),
                containerColor = tokens.cardSurface,
                header = {
                    BrandBlock(compact = true, modifier = Modifier.padding(vertical = HengjiSpacing.md))
                    FloatingActionButton(
                        onClick = onAddTransaction,
                        modifier = Modifier.padding(vertical = HengjiSpacing.md),
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "记一笔")
                    }
                },
            ) {
                AppDestination.entries.forEach { item ->
                    NavigationRailItem(
                        selected = item == destination,
                        onClick = { onDestinationChange(item) },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.label, maxLines = 1) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = tokens.jade,
                            selectedTextColor = tokens.jade,
                            indicatorColor = tokens.jadeTint,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.fillMaxHeight().width(1.dp),
            color = tokens.hairline,
        )
        ShellContentCanvas(
            destination = destination,
            paneTitle = paneTitle,
            reduceMotion = reduceMotion,
            content = content,
        )
    }
}

@Composable
private fun DualPaneHingeShell(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    onAddTransaction: () -> Unit,
    paneTitle: String,
    reduceMotion: Boolean,
    foldPosture: WindowFoldPosture,
    maxHeight: Dp,
    content: @Composable (AppDestination) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val needsSidebarScroll = maxHeight < 560.dp
    Row(Modifier.fillMaxSize().background(tokens.canvas)) {
        Surface(
            modifier = Modifier
                .width(foldPosture.hingeLeft)
                .fillMaxHeight(),
            color = tokens.cardSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .let { base ->
                        if (needsSidebarScroll) base.verticalScroll(rememberScrollState()) else base
                    }
                    .padding(horizontal = HengjiSpacing.lg, vertical = HengjiSpacing.lg),
            ) {
                BrandBlock(modifier = Modifier.padding(horizontal = HengjiSpacing.xxs))
                Spacer(Modifier.height(HengjiSpacing.md))
                Button(
                    onClick = onAddTransaction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .semantics { contentDescription = "记一笔" },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = HengjiSpacing.md),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("记一笔", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(HengjiSpacing.lg))
                EditorialSidebarItems(
                    destination = destination,
                    onDestinationChange = onDestinationChange,
                    reduceMotion = reduceMotion,
                )
                Spacer(Modifier.weight(1f))
                HengjiInsetPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LocalOnlyBadge()
                        Text(
                            "双屏铰链防遮挡布局 · 本机加密留存",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .width(foldPosture.hingeWidth.coerceAtLeast(1.dp))
                .fillMaxHeight()
                .background(tokens.hairline.copy(alpha = 0.45f)),
        )

        ShellContentCanvas(
            destination = destination,
            paneTitle = paneTitle,
            reduceMotion = reduceMotion,
            modifier = Modifier.weight(1f),
            content = content,
        )
    }
}

@Composable
private fun ExpandedShell(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    onAddTransaction: () -> Unit,
    paneTitle: String,
    reduceMotion: Boolean,
    maxHeight: Dp,
    content: @Composable (AppDestination) -> Unit,
) {
    val tokens = HengjiTokens.colors
    val needsSidebarScroll = maxHeight < 560.dp
    Row(Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.width(248.dp).fillMaxHeight(),
            color = tokens.cardSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .let { base ->
                        if (needsSidebarScroll) base.verticalScroll(rememberScrollState()) else base
                    }
                    .padding(horizontal = HengjiSpacing.md, vertical = HengjiSpacing.lg),
            ) {
                BrandBlock(modifier = Modifier.padding(horizontal = HengjiSpacing.xxs))
                Spacer(Modifier.height(HengjiSpacing.lg))
                Button(
                    onClick = onAddTransaction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "记一笔" },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = HengjiSpacing.md),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(HengjiSpacing.xs))
                    Text("记一笔", fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(HengjiSpacing.lg))
                EditorialSidebarItems(
                    destination = destination,
                    onDestinationChange = onDestinationChange,
                    reduceMotion = reduceMotion,
                )
                Spacer(Modifier.weight(1f))
                HengjiInsetPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        LocalOnlyBadge()
                        Text(
                            "本机加密持久化 · 默认不联网",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            modifier = Modifier.fillMaxHeight().width(1.dp),
            color = tokens.hairline,
        )
        ShellContentCanvas(
            destination = destination,
            paneTitle = paneTitle,
            reduceMotion = reduceMotion,
            content = content,
        )
    }
}

@Composable
private fun EditorialSidebarItems(
    destination: AppDestination,
    onDestinationChange: (AppDestination) -> Unit,
    reduceMotion: Boolean,
) {
    val tokens = HengjiTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AppDestination.entries.forEach { item ->
            val selected = item == destination
            val bgColor by animateColorAsState(
                targetValue = if (selected) tokens.jadeTint else Color.Transparent,
                animationSpec = tween(if (reduceMotion) 0 else 180),
            )
            val iconTint by animateColorAsState(
                targetValue = if (selected) tokens.jade else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(if (reduceMotion) 0 else 180),
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onDestinationChange(item) },
                    )
                    .semantics(mergeDescendants = true) {},
                shape = RoundedCornerShape(14.dp),
                color = bgColor,
                border = if (selected) BorderStroke(1.dp, tokens.jade.copy(alpha = 0.22f)) else null,
                contentColor = if (selected) tokens.onJadeTint else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = HengjiSpacing.sm, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(if (selected) tokens.jade else Color.Transparent),
                    )
                    Spacer(Modifier.width(HengjiSpacing.sm))
                    Icon(
                        item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = iconTint,
                    )
                    Spacer(Modifier.width(HengjiSpacing.sm))
                    Column {
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                        Text(
                            item.supportingLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShellContentCanvas(
    destination: AppDestination,
    paneTitle: String,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (AppDestination) -> Unit,
) {
    val tokens = HengjiTokens.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.canvas)
            .semantics { this.paneTitle = paneTitle },
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedContent(
            targetState = destination,
            modifier = Modifier.widthIn(max = 1120.dp).fillMaxSize(),
            transitionSpec = {
                if (reduceMotion) {
                    EnterTransition.None togetherWith ExitTransition.None
                } else {
                    (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 32 }) togetherWith
                        fadeOut(tween(120))
                }
            },
        ) { page ->
            content(page)
        }
    }
}
