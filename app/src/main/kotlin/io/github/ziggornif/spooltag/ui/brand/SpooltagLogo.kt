package io.github.ziggornif.spooltag.ui.brand

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.github.ziggornif.spooltag.R

@Composable
internal fun SpooltagLogo(modifier: Modifier = Modifier) {
    val appName = stringResource(R.string.app_name)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = appName },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.spooltag_mark),
            contentDescription = null,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = appName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.02).em,
        )
    }
}
