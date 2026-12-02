package com.jellycine.app.ui.screens.dashboard.settings

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.jellycine.shared.R
import com.jellycine.ui.screens.dashboard.settings.*
import com.jellycine.util.getSupportedCodecsSummary
import com.jellycine.ui.theme.AppColors

private const val PlayStoreUrl = "https://play.google.com/store/apps/details?id=com.jellycine.app"

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    val supportedCodecs = remember(context) { getSupportedCodecsSummary(context) }
    var openedLink by remember { mutableStateOf<SettingsLink?>(null) }
    val open: (SettingsLink) -> Unit = { openedLink = it }
    val feedbackSubject = Uri.encode(stringResource(R.string.about_feedback_subject))

    val legalGroup = SettingsGroup(
        key = "legal",
        icon = Icons.Rounded.Gavel,
        title = stringResource(R.string.about_section_project),
        rows = listOf(
            linkRow(
                key = "privacy",
                icon = Icons.Rounded.Policy,
                title = stringResource(R.string.about_privacy_policy),
                summary = stringResource(R.string.about_privacy_policy_subtitle),
                target = PrivacyUrl,
                onOpen = open
            ),
            linkRow(
                key = "license",
                icon = Icons.Rounded.Gavel,
                title = stringResource(R.string.about_open_source_license),
                summary = stringResource(R.string.about_open_source_license_subtitle),
                target = LicenseUrl,
                onOpen = open
            )
        )
    )

    val connectGroup = SettingsGroup(
        key = "connect",
        icon = Icons.Rounded.Email,
        title = stringResource(R.string.about_section_connect),
        rows = listOf(
            linkRow(
                key = "rate",
                icon = Icons.Rounded.StarRate,
                title = stringResource(R.string.about_rate_app),
                summary = stringResource(R.string.about_rate_app_subtitle),
                target = PlayStoreUrl,
                onOpen = open
            ),
            linkRow(
                key = "contact",
                icon = Icons.Rounded.Email,
                title = stringResource(R.string.about_contact_developer),
                summary = stringResource(R.string.about_contact_developer_subtitle),
                target = "mailto:$ContactEmail?subject=$feedbackSubject",
                caption = ContactEmail,
                onOpen = open
            ),
            linkRow(
                key = "source",
                icon = Icons.Rounded.Code,
                title = stringResource(R.string.about_source_code),
                target = GithubUrl,
                onOpen = open
            ),
            linkRow(
                key = "coffee",
                icon = Icons.Rounded.LocalCafe,
                title = stringResource(R.string.about_buy_me_a_coffee),
                target = BuyMeACoffeeUrl,
                onOpen = open
            ),
            linkRow(
                key = "patreon",
                icon = Icons.Rounded.Favorite,
                title = stringResource(R.string.about_patreon),
                target = PatreonUrl,
                onOpen = open
            )
        )
    )

    val deviceGroup = SettingsGroup(
        key = "device",
        icon = Icons.Rounded.Tv,
        title = stringResource(R.string.settings_device_info),
        rows = listOf(
            infoRow(
                key = "model",
                icon = Icons.Rounded.Tv,
                title = stringResource(R.string.settings_device_model),
                value = stringResource(
                    R.string.settings_device_model_value,
                    Build.MANUFACTURER,
                    Build.MODEL
                )
            ),
            infoRow(
                key = "android",
                icon = Icons.Rounded.Android,
                title = stringResource(R.string.settings_android_version),
                value = stringResource(
                    R.string.settings_android_version_value,
                    Build.VERSION.RELEASE,
                    Build.VERSION.SDK_INT
                )
            ),
            infoRow(
                key = "codecs",
                icon = Icons.Rounded.VideoLibrary,
                title = stringResource(R.string.settings_video_codecs),
                value = supportedCodecs
            )
        )
    )

    SettingsPage(
        title = stringResource(R.string.about_title),
        detail = stringResource(R.string.about_version_chip, appVersionName(context)),
        groups = listOf(legalGroup, connectGroup, deviceGroup)
    )

    openedLink?.let { link ->
        SettingsLinkDialog(
            link = link,
            onDismiss = { openedLink = null }
        )
    }
}

private fun linkRow(
    key: String,
    icon: ImageVector,
    title: String,
    target: String,
    onOpen: (SettingsLink) -> Unit,
    summary: String? = null,
    caption: String = target
) = SettingsRow(
    key = key,
    icon = icon,
    accentColor = AppColors.BlueLight,
    title = title,
    summary = summary,
    control = SettingsControl.Link,
    onClick = { onOpen(SettingsLink(title, target, caption)) }
)

private fun infoRow(
    key: String,
    icon: ImageVector,
    title: String,
    value: String
) = SettingsRow(
    key = key,
    icon = icon,
    accentColor = AppColors.BlueLight,
    title = title,
    summary = value,
    control = SettingsControl.Info
)

internal fun appVersionName(context: Context): String {
    return context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}
