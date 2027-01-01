package com.fliq.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fliq.app.ui.components.Glyph
import com.fliq.app.ui.components.GlyphButton
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType

/** Privacy policy, How FLIQ counts Reels and Acknowledgements. */
@Composable
fun InfoScreen(page: InfoPage, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, top = 14.dp)) {
            GlyphButton(Glyph.BACK, "Back", onBack)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            Text(page.title, style = FliqType.title, modifier = Modifier.semantics { heading() })
            page.sections.forEach { (heading, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(heading, style = FliqType.row, modifier = Modifier.semantics { heading() })
                    Text(body, style = FliqType.body, color = Fliq.colors.inkMuted)
                }
            }
        }
    }
}
