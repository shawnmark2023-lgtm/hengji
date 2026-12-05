package com.hengji.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.hengji.app.theme.HengjiSpacing
import com.hengji.app.theme.HengjiTokens
import com.hengji.app.ui.components.HengjiInsetPanel

private data class GuidePage(
    val icon: ImageVector,
    val title: String,
    val body: String,
    val checklist: List<String>,
)

private val guidePages = listOf(
    GuidePage(
        Icons.Outlined.Lock,
        "欢迎使用恒迹",
        "不用注册，不用连银行卡。你的账单和智能分析都保存在这台设备上。",
        listOf("打开就能记账", "数据不会上传", "随时可以导出或清除"),
    ),
    GuidePage(
        Icons.AutoMirrored.Outlined.ReceiptLong,
        "先记第一笔消费",
        "点底部或侧栏的“记一笔”，填三样东西：在哪花、花多少、属于哪一类，也支持一句话快速预填。",
        listOf("商家：例如瑞幸咖啡", "金额：例如 18.50", "分类：自动建议九大生活类别"),
    ),
    GuidePage(
        Icons.Outlined.FileOpen,
        "有旧账单就直接导入",
        "到“设置”点“导入账单”。安卓可直接选长截图、图片或 PDF，电脑可选微信/支付宝 CSV 或 JSON；恒迹会先给你核对。",
        listOf("图片只在本机识别", "重复账单自动跳过", "确认后才写入，导错可整批撤销"),
    ),
    GuidePage(
        Icons.Outlined.AutoAwesome,
        "三个月后看专属分析",
        "消费记录覆盖三个月后，内置模型会自动做第一次分析，以后根据新记录和你的反馈继续学习。",
        listOf("模型已随应用安装", "只在本机运行", "可在“智能分析”里随时关闭"),
    ),
)

@Composable
fun FirstRunGuide(
    onFinished: () -> Unit,
    onTryAddTransaction: () -> Unit,
    onTryImport: () -> Unit,
) {
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    val page = guidePages[pageIndex]
    val tokens = HengjiTokens.colors
    // Avoid treating an accidental outside click or Escape/Back press as completed onboarding.
    // Users can still leave explicitly through the visible “跳过教程” action.
    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = tokens.cardSurface,
            border = BorderStroke(1.dp, tokens.hairline),
            tonalElevation = 0.dp,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compactPadding = if (maxWidth < 360.dp) HengjiSpacing.md else HengjiSpacing.xl
                Column(
                    modifier = Modifier
                        .heightIn(max = 640.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(compactPadding),
                    verticalArrangement = Arrangement.spacedBy(HengjiSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "第 ${pageIndex + 1} 步，共 ${guidePages.size} 步",
                                style = MaterialTheme.typography.labelLarge,
                                color = tokens.jade,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                guidePages.indices.forEach { step ->
                                    Box(
                                        modifier = Modifier
                                            .width(if (step == pageIndex) 20.dp else 8.dp)
                                            .height(6.dp)
                                            .clip(CircleShape)
                                            .background(if (step == pageIndex) tokens.jade else tokens.insetWell),
                                    )
                                }
                            }
                        }
                        TextButton(onClick = onFinished) { Text("跳过教程") }
                    }
                    Surface(
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShapeForGuide,
                        color = tokens.jadeTint,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                modifier = Modifier.size(26.dp),
                                tint = tokens.jade,
                            )
                        }
                    }
                    Text(
                        page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HengjiInsetPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(HengjiSpacing.xs)) {
                            page.checklist.forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = tokens.jade,
                                    )
                                    Text(item, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    when (pageIndex) {
                        1 -> FilledTonalButton(
                            onClick = {
                                onFinished()
                                onTryAddTransaction()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("现在试着记一笔") }
                        2 -> FilledTonalButton(
                            onClick = {
                                onFinished()
                                onTryImport()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("现在导入旧账单") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HengjiSpacing.sm),
                    ) {
                        if (pageIndex > 0) {
                            TextButton(onClick = { pageIndex -= 1 }) { Text("上一步") }
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = {
                                if (pageIndex == guidePages.lastIndex) onFinished() else pageIndex += 1
                            },
                        ) {
                            Text(if (pageIndex == guidePages.lastIndex) "我会用了" else "下一步")
                        }
                    }
                }
            }
        }
    }
}

private val RoundedCornerShapeForGuide = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
