package com.hengji.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.hengji.app.application.PreviewLedgerGateway
import com.hengji.app.model.DomainDemoData
import com.hengji.data.InMemoryLedgerRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.io.File
import kotlin.test.Test
import kotlin.time.Clock

/**
 * Off-screen Compose Desktop Skia visual verification test.
 * Never opens a native OS window, steals focus, or switches virtual desktops.
 * Active only when `hengji.visualAuditDir` or `HENGJI_VISUAL_AUDIT_DIR` is provided.
 */
@OptIn(ExperimentalTestApi::class)
class VisualRenderAuditDesktopTest {
    @Test
    fun renderKeyScreensOffscreenWhenRequested() {
        val outputPath = (
            System.getProperty("hengji.visualAuditDir")
                ?: System.getenv("HENGJI_VISUAL_AUDIT_DIR")
            )?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val outDir = File(outputPath).apply { mkdirs() }
        val demoSnapshot = DomainDemoData.initialSnapshot.let { snap ->
            val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
            val shifted = snap.transactions.mapIndexed { idx, tx ->
                val dayOffset = idx % 10
                val adjustedDate = LocalDate.fromEpochDays(today.toEpochDays() - dayOffset)
                tx.copy(bookedOn = adjustedDate)
            }
            snap.copy(
                transactions = shifted,
                insightPreferences = snap.insightPreferences.copy(
                    onboardingCompletedAtEpochMillis = 1L,
                    monthlyBudgetMinor = 500_000L,
                ),
            )
        }

        // Desktop expanded screenshots (1280dp logical width fitted cleanly into 1024x768 Skiko surface)
        runComposeUiTest {
            val gateway = PreviewLedgerGateway(InMemoryLedgerRepository(demoSnapshot))
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(0.8f, 1f)) {
                    Box(Modifier.fillMaxSize()) {
                        HengjiApp(gateway = gateway, systemReduceMotion = true)
                    }
                }
            }
            waitForIdle()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("首页") and hasClickAction()).fetchSemanticsNodes().size == 1
            }

            // Switch explicitly to Light Mode first for crisp light screenshots
            navigateTo("设置")
            val verticalPage = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
            onNode(verticalPage).performScrollToNode(hasText("浅色"))
            onNode(hasText("浅色") and hasClickAction()).performClick()
            waitForIdle()
            saveRootPng(File(outDir, "settings-desktop-light.png"))

            navigateTo("首页")
            saveRootPng(File(outDir, "overview-desktop-light.png"))

            navigateTo("账单")
            saveRootPng(File(outDir, "ledger-desktop-light.png"))

            navigateTo("我的物品")
            saveRootPng(File(outDir, "assets-desktop-light.png"))

            navigateTo("智能分析")
            saveRootPng(File(outDir, "insights-desktop-light.png"))

            onNodeWithContentDescription("记一笔").performClick()
            waitForIdle()
            val roots = onAllNodes(isRoot())
            saveNodePng(roots[roots.fetchSemanticsNodes().lastIndex], File(outDir, "add-dialog-light.png"))
            onNode(hasText("取消") and hasClickAction()).performClick()
            waitForIdle()

            // Dark Mode capture (expanded desktop)
            navigateTo("设置")
            onNode(hasScrollToNodeAction()).performScrollToNode(hasText("深色"))
            onNode(hasText("深色") and hasClickAction()).performClick()
            waitForIdle()
            navigateTo("首页")
            saveRootPng(File(outDir, "overview-desktop-dark.png"))
        }

        // Compact phone screenshot — Light & Dark (390x760 inside 1024x768 Skiko surface)
        runComposeUiTest {
            val gateway = PreviewLedgerGateway(InMemoryLedgerRepository(demoSnapshot))
            setContent {
                Box(Modifier.requiredSize(390.dp, 760.dp)) {
                    HengjiApp(gateway = gateway, systemReduceMotion = true)
                }
            }
            waitForIdle()
            waitUntil(timeoutMillis = 5_000) {
                onAllNodes(hasText("首页") and hasClickAction()).fetchSemanticsNodes().size == 1
            }
            navigateTo("设置")
            val verticalPage = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
            onNode(verticalPage).performScrollToNode(hasText("浅色"))
            onNode(hasText("浅色") and hasClickAction()).performClick()
            waitForIdle()
            navigateTo("首页")
            saveRootPng(File(outDir, "overview-compact-light.png"))
            navigateTo("账单")
            saveRootPng(File(outDir, "ledger-compact-light.png"))

            navigateTo("设置")
            onNode(verticalPage).performScrollToNode(hasText("深色"))
            onNode(hasText("深色") and hasClickAction()).performClick()
            waitForIdle()
            navigateTo("首页")
            saveRootPng(File(outDir, "overview-compact-dark.png"))
        }
    }

    private fun ComposeUiTest.navigateTo(label: String) {
        onNode(hasText(label) and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 5_000) {
            onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, label))
                .fetchSemanticsNodes().size == 1
        }
        waitForIdle()
    }

    private fun ComposeUiTest.saveRootPng(file: File) {
        val image = onRoot().captureToImage()
        saveSkiaImage(image.asSkiaBitmap(), file)
    }

    private fun saveNodePng(interaction: androidx.compose.ui.test.SemanticsNodeInteraction, file: File) {
        val image = interaction.captureToImage()
        saveSkiaImage(image.asSkiaBitmap(), file)
    }

    private fun saveSkiaImage(bitmap: org.jetbrains.skia.Bitmap, file: File) {
        val skiaImage = Image.makeFromBitmap(bitmap)
        val data = checkNotNull(skiaImage.encodeToData(EncodedImageFormat.PNG)) {
            "Failed to encode screenshot for ${file.name}"
        }
        file.writeBytes(data.bytes)
    }
}
