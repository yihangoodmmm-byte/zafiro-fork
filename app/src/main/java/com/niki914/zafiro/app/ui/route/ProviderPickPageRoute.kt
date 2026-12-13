package com.niki914.zafiro.app.ui.route

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.niki914.zafiro.app.R
import com.niki914.zafiro.app.ui.content.SelectionOption
import com.niki914.zafiro.app.ui.content.SelectionPageContent
import com.niki914.zafiro.app.ui.model.CustomApiSpec
import com.niki914.zafiro.app.ui.model.ProviderSpecs
import com.niki914.zafiro.app.ui.nav.ConfigurePage
import com.niki914.zafiro.app.ui.nav.TextTitle
import com.niki914.zafiro.app.ui.nav.ZafiroPage

@Composable
internal fun ProviderPickPageRoute(
    onPush: (ZafiroPage) -> Unit,
) {
    ProviderPicker { id, label ->
        onPush(ConfigurePage(providerId = id, explicitTitleSpec = TextTitle(label)))
    }
}

@Composable
internal fun ProviderPicker(onChoose: (String, String) -> Unit) {
    SelectionPageContent(
        options = ProviderSpecs.all.map { spec ->
            val label = if (spec == CustomApiSpec) stringResource(R.string.catalog_custom_api) else spec.brandName
            val colors = providerButtonColorsOrNull(spec)
            SelectionOption(
                id = spec.id,
                title = label,
                leadingIconRes = spec.iconRes,
                tintLeadingIcon = spec.tintIcon,
                darkContainerColor = colors?.darkContainerColor,
                lightContainerColor = colors?.lightContainerColor,
                darkContentColor = colors?.darkContentColor,
                lightContentColor = colors?.lightContentColor,
                darkIconColor = colors?.darkIconColor,
                lightIconColor = colors?.lightIconColor,
                searchTerms = "${spec.officialEndpoint} ${spec.exampleModelId}",
                onClick = { onChoose(spec.id, label) },
            )
        },
        customId = CustomApiSpec.id,
    )
}
