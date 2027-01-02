package com.frerox.toolz.ui.screens.browser.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import com.frerox.toolz.data.browser.BrowserReaderArticle
import androidx.compose.ui.graphics.Color
import com.frerox.toolz.ui.liquidglass.engine.GlassScope
import com.frerox.toolz.ui.screens.browser.BrowserSheetHandle
import com.frerox.toolz.ui.screens.browser.browserGlassEnabled
import com.frerox.toolz.ui.screens.browser.browserGlassSheet
import com.frerox.toolz.ui.screens.dashboard.DashShape
import com.frerox.toolz.ui.components.MarkdownContent
import com.frerox.toolz.ui.components.ExpressiveIconButton
import com.frerox.toolz.ui.components.ExpressiveModalBottomSheet
import com.frerox.toolz.ui.components.ExpressiveSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderViewSheet(
    article: BrowserReaderArticle,
    onDismiss: () -> Unit,
    onLinkClick: (String) -> Unit = {},
    glassBackdrop: GlassScope? = null,
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val markdown = article.markdown.ifBlank { article.text }

    ExpressiveModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.browserGlassSheet(glassBackdrop),
        dragHandle = { BrowserSheetHandle() },
        shape = DashShape.Sheet,
        containerColor = if (browserGlassEnabled(glassBackdrop)) Color.Transparent
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveSurface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.AutoStories, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Reader view", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ExpressiveIconButton(onClick = {
                            clipboard.setText(AnnotatedString(markdown))
                            android.widget.Toast
                                .makeText(context, "Article copied", android.widget.Toast.LENGTH_SHORT)
                                .show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy article text", modifier = Modifier.size(20.dp))
                        }
                        ExpressiveIconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, article.title)
                                putExtra(Intent.EXTRA_TEXT, "${article.title}\n\n$markdown\n\nSource: ${article.source}")
                            }
                            context.startActivity(Intent.createChooser(send, "Share article"))
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share article", modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            item {
                Text(article.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black)
                if (article.source.isNotBlank()) {
                    Text(article.source, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                MarkdownContent(
                    markdown = markdown,
                    baseFontSize = 16.sp,
                    textColor = MaterialTheme.colorScheme.onSurface,
                    onLinkClick = onLinkClick,
                )
            }
        }
    }
}
