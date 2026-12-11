package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutAppScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val openUrl = { url: String ->
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    val openEmail = { email: String ->
        try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:$email")
                putExtra(Intent.EXTRA_SUBJECT, "Secure Vault Inquiry")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("about_app_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(id = R.string.about_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("about_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.action_close)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // ==========================================
                // Lead Developer Card (Photo, Name, Bio, Icon-Only Email & GitHub) - Placed at the top
                // ==========================================
                Text(
                    text = stringResource(id = R.string.developer_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.developer_avatar),
                            contentDescription = stringResource(id = R.string.developer_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(112.dp)
                                .clip(CircleShape)
                                .border(3.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        )

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(id = R.string.developer_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("developer_name_text")
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(id = R.string.developer_role),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center
                            )
                        }

                        Text(
                            text = stringResource(id = R.string.developer_bio),
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        Text(
                            text = stringResource(id = R.string.developer_contact_title),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Icon-only Contact Buttons (Email & GitHub only — no usernames shown)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilledTonalIconButton(
                                onClick = { openEmail("hmibrahimtoha@gmail.com") },
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("contact_email_icon_button"),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = stringResource(id = R.string.contact_email_label),
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            FilledTonalIconButton(
                                onClick = { openUrl("https://github.com/hmibrahimsarkar") },
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("contact_github_icon_button"),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            ) {
                                GitHubIcon(
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    contentDescription = stringResource(id = R.string.contact_github_label),
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }

                // ==========================================
                // Hero Showcase Card
                // ==========================================
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                                    )
                                )
                            )
                            .padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(76.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 4.dp
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                            }

                            Text(
                                text = stringResource(id = R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BadgePill(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                BadgePill(
                                    text = "AES-256-GCM",
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                BadgePill(
                                    text = "Zero-Knowledge",
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }

                            Text(
                                text = stringResource(id = R.string.about_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f),
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                    }
                }

                // ==========================================
                // Mission & Vision Card
                // ==========================================
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(id = R.string.about_mission_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(id = R.string.about_mission_body),
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
                        )
                    }
                }

                // ==========================================
                // Core Security Architecture Cards
                // ==========================================
                Text(
                    text = stringResource(id = R.string.about_features_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SecurityFeatureCard(
                        icon = Icons.Default.EnhancedEncryption,
                        title = stringResource(id = R.string.about_feat_1_title),
                        description = stringResource(id = R.string.about_feat_1_desc)
                    )
                    SecurityFeatureCard(
                        icon = Icons.Default.VpnKey,
                        title = stringResource(id = R.string.about_feat_2_title),
                        description = stringResource(id = R.string.about_feat_2_desc)
                    )
                    SecurityFeatureCard(
                        icon = Icons.Default.Fingerprint,
                        title = stringResource(id = R.string.about_feat_3_title),
                        description = stringResource(id = R.string.about_feat_3_desc)
                    )
                    SecurityFeatureCard(
                        icon = Icons.Default.CloudDone,
                        title = stringResource(id = R.string.about_feat_4_title),
                        description = stringResource(id = R.string.about_feat_4_desc)
                    )
                }

                // ==========================================
                // Cryptography & Technical Specs Card
                // ==========================================
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(id = R.string.crypto_spec_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = stringResource(id = R.string.crypto_spec_desc),
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f)
                        )
                    }
                }

                // Footer Note
                Text(
                    text = stringResource(id = R.string.about_footer_note),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun BadgePill(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SecurityFeatureCard(
    icon: ImageVector,
    title: String,
    description: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun GitHubIcon(
    tint: Color,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    // Crisp vector-style mark on Canvas inside semantics container
    Box(
        modifier = modifier.semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                // Stylized GitHub Octocat silhouette normalized to 24x24 viewBox
                fun sx(x: Float) = x / 24f * w
                fun sy(y: Float) = y / 24f * h

                moveTo(sx(12f), sy(2f))
                cubicTo(sx(6.48f), sy(2f), sx(2f), sy(6.58f), sx(2f), sy(12.26f))
                cubicTo(sx(2f), sy(16.79f), sx(4.87f), sy(20.63f), sx(8.84f), sy(21.99f))
                cubicTo(sx(9.34f), sy(22.08f), sx(9.52f), sy(21.77f), sx(9.52f), sy(21.5f))
                lineTo(sx(9.52f), sy(19.77f))
                cubicTo(sx(6.73f), sy(20.39f), sx(6.14f), sy(18.4f), sx(6.14f), sy(18.4f))
                cubicTo(sx(5.68f), sy(17.22f), sx(5.03f), sy(16.9f), sx(5.03f), sy(16.9f))
                cubicTo(sx(4.12f), sy(16.27f), sx(5.1f), sy(16.28f), sx(5.1f), sy(16.28f))
                cubicTo(sx(6.1f), sy(16.35f), sx(6.63f), sy(17.34f), sx(6.63f), sy(17.34f))
                cubicTo(sx(7.52f), sy(18.9f), sx(8.97f), sy(18.45f), sx(9.54f), sy(18.19f))
                cubicTo(sx(9.63f), sy(17.53f), sx(9.89f), sy(17.08f), sx(10.17f), sy(16.82f))
                cubicTo(sx(7.95f), sy(16.56f), sx(5.62f), sy(15.69f), sx(5.62f), sy(11.77f))
                cubicTo(sx(5.62f), sy(10.65f), sx(6.01f), sy(9.74f), sx(6.65f), sy(9.02f))
                cubicTo(sx(6.55f), sy(8.76f), sx(6.2f), sy(7.72f), sx(6.75f), sy(6.31f))
                cubicTo(sx(6.75f), sy(6.31f), sx(7.59f), sy(6.04f), sx(9.5f), sy(7.36f))
                cubicTo(sx(10.3f), sy(7.13f), sx(11.15f), sy(7.02f), sx(12f), sy(7.02f))
                cubicTo(sx(12.85f), sy(7.02f), sx(13.7f), sy(7.13f), sx(14.5f), sy(7.36f))
                cubicTo(sx(16.41f), sy(6.04f), sx(17.25f), sy(6.31f), sx(17.25f), sy(6.31f))
                cubicTo(sx(17.8f), sy(7.72f), sx(17.45f), sy(8.76f), sx(17.35f), sy(9.02f))
                cubicTo(sx(17.99f), sy(9.74f), sx(18.38f), sy(10.65f), sx(18.38f), sy(11.77f))
                cubicTo(sx(18.38f), sy(15.7f), sx(16.04f), sy(16.56f), sx(13.81f), sy(16.81f))
                cubicTo(sx(14.17f), sy(17.13f), sx(14.48f), sy(17.75f), sx(14.48f), sy(18.71f))
                lineTo(sx(14.48f), sy(21.5f))
                cubicTo(sx(14.48f), sy(21.77f), sx(14.66f), sy(22.09f), sx(15.17f), sy(21.99f))
                cubicTo(sx(19.14f), sy(20.63f), sx(22f), sy(16.79f), sx(22f), sy(12.26f))
                cubicTo(sx(22f), sy(6.58f), sx(17.52f), sy(2f), sx(12f), sy(2f))
                close()
            }
            drawPath(path = path, color = tint)
        }
        // Provide invisible Icon only if needed? No, Box + Canvas handles rendering cleanly; add semantics via Modifier if needed.
        Spacer(modifier = Modifier.size(0.dp))
    }
}
