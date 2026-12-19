package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.cloud.CloudJournalRepository
import com.example.cloud.GoogleSignInButton
import com.example.cloud.attemptAutoSignIn
import com.example.cloud.signOutFromGoogle
import com.example.core.TrackedSignalRecord
import com.example.ui.theme.BullionGold
import com.example.ui.theme.CrimsonBright
import com.example.ui.theme.CyanAiBright
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnBullionGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Auth-gated Cloud Trade Journal Backup card powered by Firebase Firestore + Google Sign-In
 * (Jetpack Credential Manager). Never reads/listens to Firestore while unauthenticated!
 */
@Composable
fun CloudJournalBackupCard(
    localRecords: List<TrackedSignalRecord>,
    onRestoreFromCloud: (List<TrackedSignalRecord>) -> Unit,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hasFirebase = remember(context) {
        runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }
    if (!hasFirebase) return

    var currentUser by remember { mutableStateOf(runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()) }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    DisposableEffect(Unit) {
        val auth = FirebaseAuth.getInstance()
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = FirebaseAuth.getInstance().currentUser },
                onUnauthenticated = {},
                scope = scope,
            )
        }
    }

    val user = currentUser
    if (user == null) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianOutline),
            modifier = modifier
                .fillMaxWidth()
                .testTag("cloud_backup_signed_out_card"),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = CyanAiBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ক্লাউড ট্রেড জার্নাল ব্যাকআপ (Firestore)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary,
                        )
                        Text(
                            text = "অ্যাপ আনইনস্টল বা ফোন বদলালেও আপনার সব সিগন্যাল ও লাভ-লস হিস্ট্রি নিরাপদ রাখতে Google দিয়ে সাইন-ইন করুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                GoogleSignInButton(
                    onAuthSuccess = {
                        currentUser = FirebaseAuth.getInstance().currentUser
                        onShowToast("Google সাইন-ইন সফল — ক্লাউড ব্যাকআপ চালু!")
                    },
                    onAuthError = { msg -> onShowToast(msg) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    } else {
        key(user.uid) {
            CloudBackupSignedInPanel(
                uid = user.uid,
                email = user.email.orEmpty().ifBlank { user.displayName.orEmpty().ifBlank { "Google Account" } },
                localRecords = localRecords,
                onRestoreFromCloud = onRestoreFromCloud,
                onShowToast = onShowToast,
                onSignOut = {
                    signOutFromGoogle(credentialManager, scope) {
                        currentUser = null
                        onShowToast("সাইন-আউট হয়েছে। লোকাল হিস্ট্রি নিরাপদ আছে।")
                    }
                },
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun CloudBackupSignedInPanel(
    uid: String,
    email: String,
    localRecords: List<TrackedSignalRecord>,
    onRestoreFromCloud: (List<TrackedSignalRecord>) -> Unit,
    onShowToast: (String) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloudRepo = remember(context, uid) { CloudJournalRepository(context) }

    var cloudRecords by remember { mutableStateOf<List<TrackedSignalRecord>>(emptyList()) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    // Two-tier safe snapshot observation (only runs while signed in under key(uid))
    LaunchedEffect(uid) {
        cloudRepo.observeJournal()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                syncError = (firestoreError ?: error).localizedMessage ?: "ক্লাউড সিঙ্ক সমস্যা হয়েছে।"
            }
            .collect { list ->
                syncError = null
                cloudRecords = list
            }
    }

    val cloudIds = remember(cloudRecords) { cloudRecords.map { it.id }.toSet() }
    val missingInCloud = remember(localRecords, cloudIds) {
        localRecords.count { it.id !in cloudIds }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.2.dp, EmeraldBright.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("cloud_backup_signed_in_card"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = EmeraldBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ক্লাউড ব্যাকআপ সংযুক্ত",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = EmeraldBright,
                        )
                        Text(
                            text = email,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("cloud_sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Logout,
                        contentDescription = "সাইন-আউট",
                        tint = TextMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianSurfaceHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "ক্লাউড রেকর্ড: ${cloudRecords.size}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CyanAiBright,
                    )
                    Text(
                        text = if (missingInCloud > 0) "ব্যাকআপ বাকি: $missingInCloud টি" else "সব রেকর্ড সিঙ্কড ✓",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (missingInCloud > 0) BullionGold else EmeraldBright,
                    )
                }
            }

            syncError?.let { err ->
                Text(
                    text = "ত্রুটি: $err",
                    style = MaterialTheme.typography.bodySmall,
                    color = CrimsonBright,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        isSyncing = true
                        scope.launch {
                            val res = cloudRepo.syncLocalToCloud(localRecords)
                            isSyncing = false
                            res.onSuccess { count ->
                                onShowToast(
                                    if (count > 0) "$count টি রেকর্ড ক্লাউডে ব্যাকআপ হয়েছে!"
                                    else "সব রেকর্ড আগে থেকেই ক্লাউডে সংরক্ষিত আছে।",
                                )
                            }.onFailure { e ->
                                onShowToast("ব্যাকআপ ব্যর্থ: ${e.localizedMessage ?: "আবার চেষ্টা করুন"}")
                            }
                        }
                    },
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BullionGold,
                        contentColor = OnBullionGold,
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cloud_backup_now_button"),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = OnBullionGold,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ব্যাকআপ নিন", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                OutlinedButton(
                    onClick = {
                        if (cloudRecords.isEmpty()) {
                            onShowToast("ক্লাউডে এখনো কোনো রেকর্ড নেই।")
                        } else {
                            onRestoreFromCloud(cloudRecords)
                        }
                    },
                    enabled = !isSyncing && cloudRecords.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CyanAiBright.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cloud_restore_button"),
                ) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = null, tint = CyanAiBright, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("রিস্টোর করুন", color = CyanAiBright, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}
