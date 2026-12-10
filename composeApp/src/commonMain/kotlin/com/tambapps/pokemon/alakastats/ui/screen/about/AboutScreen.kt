package com.tambapps.pokemon.alakastats.ui.screen.about

import alakastats.composeapp.generated.resources.Res
import alakastats.composeapp.generated.resources.download_on_android
import alakastats.composeapp.generated.resources.download_on_ios
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.ui.navigation.LocalAppNavigator
import com.tambapps.pokemon.alakastats.DeviceType
import com.tambapps.pokemon.alakastats.platform
import com.tambapps.pokemon.alakastats.ui.composables.BackIconButton
import com.tambapps.pokemon.alakastats.ui.screen.home.AlakastatsLabel
import com.tambapps.pokemon.alakastats.ui.theme.LocalIsCompact
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import com.tambapps.pokemon.alakastats.infrastructure.sync.TeamSyncService
import com.tambapps.pokemon.alakastats.infrastructure.repository.METAROLL_URL
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject


@Composable
fun AboutScreen() {
    val isCompact = LocalIsCompact.current
    Column(
        Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(
                if (isCompact) Modifier.safeContentPadding().padding(horizontal = 4.dp)
                else Modifier.padding(all = 32.dp)
            )
            .verticalScroll(rememberScrollState()),
    ) {
        val navigator = LocalAppNavigator.current
        Box(Modifier.fillMaxWidth()) {
            if (!isCompact) {
                BackIconButton(navigator, Modifier.scale(2f).align(Alignment.CenterStart))
            }
            AlakastatsLabel(Modifier.align(Alignment.TopCenter), withVersion = true)
        }
        VerticalSpacer(8.dp)
        AboutAlakastats()
        VerticalSpacer()
        AboutMe()
        VerticalSpacer()
        Credits()
        VerticalSpacer()
        if (isCompact) {
            OutlinedButton(onClick = { navigator.pop() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("OK")
            }
        }
    }
}

private val linkStyle: SpanStyle
    @Composable get() = SpanStyle(
        color = if (isDarkThemeEnabled()) Color(0xFF90CAF9) else Color(0xFF1565C0),
        textDecoration = TextDecoration.Underline
    )

@Composable
private fun AboutMe() = Section(
    title = "About me",
    text = buildAnnotatedString {
        append("\t\tI am a french Pokemon VGC player and developer, known by the pseudos ")
        withLink(LinkAnnotation.Url("https://x.com/jarmanVGC")) {
            withStyle(linkStyle) { append("JarMan") }
        }
        append(" and ")
        withLink(LinkAnnotation.Url("https://github.com/tambapps")) {
            withStyle(linkStyle) { append("Tambapps") }
        }
        append(".")
    }

)

@Composable
private fun AboutAlakastats() = Section(
    title = "About Alakastats",
    text = buildAnnotatedString {
        append("\t\tAlakastats is a competitive Pokémon battle analysis tool designed to help you improve your performance.\nIt allows you to:\n")
        append("• Track how you use your team\n")
        append("• Analyze matchup performance\n")
        append("• Review patterns in your decisions\n")
        append("• Take structured notes to refine your strategy\n\n")

        append("Whether you’re preparing for a tournament or reviewing past games, Alakastats helps you turn your battles into actionable insights.\n\n")

        append("This app ")
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append("does not collect any personal data")
        }
        append(".\nEverything is stored locally on your device (in your browser or on your smartphone).")
        if (koinInject<TeamSyncService>().isAvailable) {
            append(" If you connect your Google Drive, your teams are also saved in a hidden folder of your own Drive, that only Alakastats can access," +
                    " and you can share teams with other players through Google Drive.")
        }
        append("\n\n")

        append("You can follow me on ")
        withLink(LinkAnnotation.Url("https://x.com/alakastats")) {
            withStyle(linkStyle) { append("X (Twitter)") }
        }
        append("\nOr consult the source code of this app on ")
        withLink(LinkAnnotation.Url("https://github.com/tambapps/alakastats")) {
            withStyle(linkStyle) { append("Github") }
        }
        append(".")
    },
    additional = {
        if (LocalIsCompact.current) {
            Column(Modifier.padding(top = 8.dp)) {
                GetAppButtons()
            }
        } else {
            Row(Modifier.padding(top = 8.dp)) {
                GetAppButtons()
            }
        }
    }
)

@Composable
private fun GetAppButtons() {
    val modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    GetAppButton(DeviceType.Android, modifier = modifier)
    GetAppButton(DeviceType.Ios, modifier = modifier)
}

@Composable
private fun Credits() = Section(
    title = "Credits",
    text = buildAnnotatedString {
        append("\t\tSpecial thanks to\n")

        append("• ")
        withLink(LinkAnnotation.Url("https://deviantart.com/jormxdos")) {
            withStyle(linkStyle) { append("jormxdos") }
        }
        append(" to have designed the tera type logos\n")

        append("• ")
        withLink(LinkAnnotation.Url("https://pokeapi.co/")) {
            withStyle(linkStyle) { append("PokeApi") }
        }
        append(" allowing the app to fetch Pokemon-related data to display in the app\n")

        append("• ")
        withLink(LinkAnnotation.Url("https://github.com/nerd-of-now/NCP-VGC-Damage-Calculator")) {
            withStyle(linkStyle) { append("Nerd of Now") }
        }
        append(" whose damage calculator the damage calc is ported from, and its sets come from\n")

        append("• ")
        withLink(LinkAnnotation.Url(METAROLL_URL)) {
            withStyle(linkStyle) { append("MetaRoll") }
        }
        append(" whose API provides the Pokémon Champions ladder and usage. MetaRoll is an independent fan project, its data isn't official\n")

        append("• myself to have designed the whole app from scratch")
    }
)

@Composable
private fun Section(title: String, text: AnnotatedString, additional: (@Composable () -> Unit)? = null) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Start))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
        )
        additional?.invoke()
    }
}

@Composable
private fun VerticalSpacer(height: Dp = 20.dp) = Spacer(Modifier.height(height))

@Composable
fun GetAppButton(deviceType: DeviceType, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    val url = if (deviceType == DeviceType.Android)
        "https://play.google.com/store/apps/details?id=com.tambapps.pokemon.alakastats"
    else
        "https://apps.apple.com/app/alakastats/id6759507260"
    Image(
        modifier = modifier.clickable(onClick = { uriHandler.openUri(url) })
            .size(width = 180.dp, height = 54.dp),
        painter = painterResource(
            if (deviceType == DeviceType.Android) Res.drawable.download_on_android
            else Res.drawable.download_on_ios
        ),
        contentDescription = "Download on $deviceType"
    )
}