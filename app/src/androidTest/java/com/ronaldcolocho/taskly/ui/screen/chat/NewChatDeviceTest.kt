package com.ronaldcolocho.taskly.ui.screen.chat

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.data.repository.*
import com.ronaldcolocho.taskly.domain.model.AttachmentKind
import com.ronaldcolocho.taskly.domain.model.ChatAttachment
import com.ronaldcolocho.taskly.domain.model.ChatMessage
import com.ronaldcolocho.taskly.domain.model.MessageStatus
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.domain.usecase.chat.*
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.GetDeletedMessageIdsUseCase
import com.ronaldcolocho.taskly.ui.screen.chatinfo.ChatInfoScreen
import com.ronaldcolocho.taskly.ui.screen.chatinfo.ChatInfoViewModel
import com.ronaldcolocho.taskly.ui.navigation.MainBottomBar
import com.ronaldcolocho.taskly.ui.screen.home.DarkHomeColors
import com.ronaldcolocho.taskly.ui.navigation.Route
import com.ronaldcolocho.taskly.ui.theme.ChatColorScheme
import com.ronaldcolocho.taskly.ui.theme.ChatTypography
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Auth and Firestore run on the local demo-taskly-new-chat emulators. */
@RunWith(AndroidJUnit4::class)
class NewChatDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun opensTheDirectoryAndCreatesChatsWithOptionalMembers() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val run = System.nanoTime().toString().takeLast(9)
        val me = createClient(context, "owner-$run", "Creador")
        val ana = createClient(context, "ana-$run", "Ana Martínez")
        val diego = createClient(context, "diego-$run", "Diego Flores")
        val clients = listOf(me, ana, diego)
        val username = "ana_$run"
        val store = ViewModelStore()
        val chats = ChatRepositoryImpl(me.db, DeletedMessagesRepositoryImpl(context))
        val presence = SubscribePresencesUseCase(PresenceRepositoryImpl(me.db))
        val opened = AtomicReference("")
        val photoFile = File(File(context.cacheDir, "chat_camera").apply { mkdirs() }, "group-$run.png")
        val image = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        photoFile.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        image.recycle()
        val photo = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        val picker = GroupPhotoPicker(photo)
        val cloudinary = object : ICloudinaryRepository {
            override suspend fun uploadFile(file: File, mimeType: String, uid: String, onProgress: ((Int) -> Unit)?): Result<ChatAttachment> {
                assertEquals("image/jpeg", mimeType)
                assertTrue(file.length() > 0)
                assertEquals(me.uid, uid)
                if (file.name.startsWith("group-avatar-")) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    assertEquals(768, bounds.outWidth)
                    assertEquals(768, bounds.outHeight)
                }
                return Result.success(ChatAttachment(AttachmentKind.IMAGE, "image",
                    photo.toString(), "group-test-photo", "group.jpg", file.length(), mimeType))
            }
        }
        try {
            server {
                ana.profiles.updateProfile(ana.uid, "Ana Martínez", username, "").getOrThrow()
                ana.db.collection("presence").document(ana.uid)
                    .set(mapOf("online" to true, "lastSeen" to System.currentTimeMillis())).await()
                val first = me.profiles.getDirectoryPage(null, 1).single()
                assertEquals("Ana Martínez", first.displayName)
                assertNotEquals(first.uid, me.profiles.getDirectoryPage(first, 1).single().uid)
            }
            val chatList = ChatListViewModel(
                GetCurrentUserIdUseCase(me.profiles), GetRecentConversationsUseCase(chats), GetOlderConversationsUseCase(chats),
                presence, SubscribeConversationStatesUseCase(chats), GetPinnedConversationsUseCase(chats),
                GetArchivedConversationsUseCase(chats), SearchConversationsUseCase(chats), EnsureConversationSearchIndexesUseCase(chats),
                SetConversationPinnedUseCase(chats), SetConversationArchivedUseCase(chats),
                ObserveNetworkUseCase(NetworkRepositoryImpl(context)), chats, me.profiles
            )
            store.put("list", chatList)
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        TasklyTheme {
                            MaterialTheme(colorScheme = ChatColorScheme, typography = ChatTypography) {
                                val nav = rememberNavController()
                                val entry by nav.currentBackStackEntryAsState()
                                Scaffold(bottomBar = {
                                    if (entry?.destination?.route == "list") MainBottomBar(Route.ChatList, DarkHomeColors) {}
                                }) { insets ->
                                    CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                                    Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding()) {
                                        NavHost(nav, "list") {
                                            composable("list") {
                                                ChatListScreen(chatList, onNavigateToChat = { id ->
                                                    opened.set(id)
                                                    nav.navigate("opened/$id")
                                                },
                                                    onNewChat = { nav.navigate("new") })
                                            }
                                            composable("new?groupId={groupId}",
                                                arguments = listOf(navArgument("groupId") { type = NavType.StringType; nullable = true; defaultValue = null })
                                            ) { entry ->
                                                val model = remember(entry) {
                                                    NewChatViewModel(me.profiles, chats, presence, cloudinary, context).also {
                                                        store.put(entry.id, it)
                                                    }
                                                }
                                                NewChatScreen(
                                                    groupId = entry.arguments?.getString("groupId"),
                                                    viewModel = model, onBack = { nav.popBackStack() },
                                                    onOpenChat = { id ->
                                                        opened.set(id)
                                                        nav.navigate("opened/$id") { popUpTo(entry.destination.id) { inclusive = true } }
                                                    }
                                                )
                                            }
                                            composable("opened/{id}") { entry ->
                                                androidx.compose.foundation.layout.Column {
                                                    Text("Conversación abierta")
                                                    Button(onClick = { nav.navigate("info/${entry.arguments?.getString("id")}?media=false") }) {
                                                        Text("Abrir perfil del grupo")
                                                    }
                                                    Button(onClick = { nav.navigate("new?groupId=${entry.arguments?.getString("id")}") }) {
                                                        Text("Ir a agregar participantes")
                                                    }
                                                    Button(onClick = { nav.popBackStack() }) { Text("Volver a chats") }
                                                }
                                            }
                                            composable("info/{id}?media={media}", arguments = listOf(
                                                navArgument("media") { type = NavType.BoolType; defaultValue = false }
                                            )) { entry ->
                                                val id = checkNotNull(entry.arguments?.getString("id"))
                                                val media = entry.arguments?.getBoolean("media") == true
                                                val model = remember(entry) {
                                                    ChatInfoViewModel(chats, me.profiles, PresenceRepositoryImpl(me.db),
                                                        GetDeletedMessageIdsUseCase(DeletedMessagesRepositoryImpl(context)),
                                                        SavedStateHandle(mapOf("convId" to id, "media" to media)), cloudinary)
                                                        .also { store.put(entry.id, it) }
                                                }
                                                ChatInfoScreen(
                                                    onNavigateBack = { nav.popBackStack() }, onChatAction = {},
                                                    onAddMembers = { nav.navigate("new?groupId=$it") },
                                                    audioController = rememberAudioPlayerController(), mediaManager = rememberMediaDownloadManager(),
                                                    viewModel = model, openMedia = media,
                                                    onOpenGroupFiles = { nav.navigate("info/$it?media=true") },
                                                    onGroupClosed = { nav.popBackStack("list", false) }
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                            }
                        }
                    }
                }
                openDirectory()
                compose.waitUntil(10_000) { compose.onNode(hasText("Ana Martínez") and hasText("En línea")).isDisplayed() }
                compose.onNodeWithText("Diego Flores").assertExists()
                val search = compose.onNode(hasSetTextAction())
                search.performTextReplacement("martinez")
                compose.waitUntil(10_000) { compose.onNodeWithText("Ana Martínez").isDisplayed() }
                compose.onNodeWithText("Diego Flores").assertDoesNotExist()
                search.performTextReplacement("@$username")
                val exact = compose.onNode(hasText("@$username") and hasText("Ana Martínez") and hasClickAction())
                try {
                    compose.waitUntil(10_000) { exact.isDisplayed() }
                } catch (failure: Throwable) {
                    runCatching {
                        println(compose.onRoot(useUnmergedTree = true).printToString())
                        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
                        File(context.getExternalFilesDir(null), "audit-new-chat-search-failure.png").outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bitmap.recycle()
                    }
                    throw failure
                }
                exact.performClick()
                waitForChat()
                val directId = opened.get()
                val direct = server { conversation(me, directId) }
                assertEquals("dm", direct.getString("kind"))
                assertEquals(setOf(me.uid, ana.uid), (direct.get("participantIds") as List<*>).toSet())
                server {
                    val voice = ChatAttachment(AttachmentKind.AUDIO, "video", "https://example.test/voice.m4a",
                        "voice-test", "voice_test.m4a", 512, "audio/mp4", duration = 48)
                    val message = ChatMessage("directory-voice", me.uid, "", MessageStatus.SENT,
                        System.currentTimeMillis(), attachments = listOf(voice))
                    chats.sendMessage(directId, me.uid, message).getOrThrow()
                    val timestamp = conversation(me, directId).getLong("lastMessageAt")!!
                    ChatRepositoryImpl(ana.db, DeletedMessagesRepositoryImpl(context))
                        .updateReadCursor(directId, ana.uid, message.id, timestamp, clearUnread = true).getOrThrow()
                }
                compose.onNodeWithText("Volver a chats").performClick()
                val voiceRow = compose.onNode(hasText("Ana Martínez") and hasText("Nota de voz · 0:48") and hasContentDescription("Leído"))
                compose.waitUntil(10_000) { voiceRow.isDisplayed() }
                server { chats.setConversationArchived(me.uid, directId, true).getOrThrow() }
                val archive = compose.onNode(hasText("Archivados") and hasText("1") and hasClickAction())
                compose.waitUntil(10_000) { archive.isDisplayed() }
                archive.performClick()
                compose.waitUntil(10_000) { voiceRow.isDisplayed() }
                compose.onNodeWithContentDescription("Volver a chats").performClick()

                openDirectory()
                compose.onNodeWithText("Nuevo grupo").performClick()
                compose.onNodeWithText("Crear grupo").assertIsNotEnabled()
                groupName("a".repeat(26))
                compose.onNodeWithText("25/25").performScrollTo().assertIsDisplayed()
                groupName("Grupo personal")
                compose.onNodeWithContentDescription("Elegir foto del grupo").performScrollTo().performClick()
                compose.onNodeWithContentDescription("Foto del grupo").assertExists()
                compose.onNodeWithText("Crear grupo").performClick()
                waitForChat()
                val solo = opened.get()
                server {
                    val saved = me.profiles.getProfile(me.uid).first()!!
                    val group = conversation(me, solo)
                    assertEquals("group", group.getString("kind"))
                    assertEquals(listOf(me.uid), group.get("participantIds"))
                    assertEquals(photo.toString(), group.getString("photoURL"))
                    val savedId = chats.getOrCreateSavedMessagesConversation(saved).getOrThrow()
                    assertNotEquals(solo, savedId)
                    val denied = runCatching { conversation(ana, solo) }.exceptionOrNull() as? FirebaseFirestoreException
                    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, denied?.code)
                    val message = ChatMessage("solo-test", me.uid, "Mensaje del creador", MessageStatus.SENT, System.currentTimeMillis())
                    chats.sendMessage(solo, me.uid, message).getOrThrow()
                    assertEquals(message.text, conversation(me, solo).reference.collection("messages")
                        .document(message.id).get(Source.SERVER).await().getString("text"))
                }

                compose.onNodeWithText("Ir a agregar participantes").performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText("Agregar participantes").fetchSemanticsNodes().isNotEmpty() }
                compose.waitUntil(10_000) { compose.onNodeWithText("Ana Martínez").isDisplayed() }
                compose.onNodeWithText("Ana Martínez").assertIsEnabled().performClick()
                compose.onNode(hasText("Agregar participantes") and hasClickAction()).performClick()
                waitForChat()
                assertEquals(listOf(me.uid, ana.uid), server { conversation(ana, solo).get("participantIds") })
                compose.onNodeWithText("Abrir perfil del grupo").performClick()
                compose.waitUntil(10_000) { compose.onNodeWithText("Grupo · 2 miembros").isDisplayed() }
                compose.onNodeWithContentDescription("Editar nombre del grupo").performClick()
                compose.onNodeWithText("Editar grupo").assertIsDisplayed()
                compose.onNodeWithText("Guardar cambios").assertIsNotEnabled()
                compose.onNode(hasSetTextAction()).performTextReplacement("Grupo actualizado")
                compose.onNodeWithContentDescription("Cambiar foto del grupo").performScrollTo().performClick()
                compose.waitUntil(10_000) { compose.onNodeWithContentDescription("Vista previa del recorte circular").isDisplayed() }
                compose.onNodeWithText("Guardar foto").performClick()
                compose.waitUntil(10_000) { compose.onNodeWithText("Editar grupo").isDisplayed() }
                assertEquals("Grupo personal", server { conversation(me, solo).getString("name") })
                compose.onNodeWithText("Guardar cambios").performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithText("Grupo · 2 miembros").isDisplayed() &&
                        compose.onNodeWithText("Grupo actualizado").isDisplayed()
                }
                compose.onNodeWithText("Multimedia, archivos y enlaces").performScrollTo().performClick()
                compose.waitUntil(10_000) { compose.onNodeWithText("Archivos del grupo").isDisplayed() }
                compose.onNodeWithText("Enlaces").performClick()
                compose.onNodeWithText("No hay enlaces compartidos.").assertIsDisplayed()
                compose.onNodeWithContentDescription("Volver").performClick()
                val removeMember = compose.onNodeWithContentDescription("Quitar a Ana Martínez")
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithContentDescription("Quitar a Ana Martínez").fetchSemanticsNodes().isNotEmpty()
                }
                removeMember.performScrollTo().performClick()
                compose.onNodeWithText("Quitar").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithText("Grupo · 1 miembro").fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("Grupo · 1 miembro").performScrollTo().assertIsDisplayed()
                assertEquals(listOf(me.uid), server { conversation(me, solo).get("participantIds") })
                compose.onNodeWithText("Eliminar grupo").performScrollTo().performClick()
                compose.onNodeWithText("Eliminar", substring = false).performClick()
                compose.waitUntil(10_000) { compose.onNodeWithContentDescription("Nuevo chat").isDisplayed() }
                val closed = runCatching { server { conversation(me, solo) } }.exceptionOrNull() as? FirebaseFirestoreException
                assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, closed?.code)

                openDirectory()
                compose.onNodeWithText("Nuevo grupo").performClick()
                compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
                    .performTouchInput { swipeUp() }
                compose.onNodeWithText("Añadir").assertIsDisplayed().performClick()
                compose.waitUntil(10_000) { compose.onNodeWithText("Ana Martínez").isDisplayed() }
                compose.onNode(hasScrollAction()).performScrollToNode(hasText("Diego Flores"))
                compose.onNodeWithText("Diego Flores").performClick()
                compose.onNodeWithText("Listo").performClick()
                compose.onNodeWithContentDescription("Quitar a Diego Flores").performScrollTo().assertIsDisplayed()
                groupName("Grupo con invitado")
                compose.onNodeWithText("Crear grupo").performClick()
                waitForChat()
                val group = server { conversation(diego, opened.get()) }
                assertEquals("group", group.getString("kind"))
                assertEquals(listOf(me.uid, diego.uid), group.get("participantIds"))
                server {
                    val message = ChatMessage("group-preview", diego.uid, "Mensaje del grupo", MessageStatus.SENT,
                        System.currentTimeMillis())
                    ChatRepositoryImpl(diego.db, DeletedMessagesRepositoryImpl(context))
                        .sendMessage(group.id, diego.uid, message).getOrThrow()
                }
                compose.onNodeWithText("Volver a chats").performClick()
                compose.onNodeWithText("Grupos").performClick()
                val groupRow = compose.onNode(hasText("Grupo con invitado") and hasText("Diego: Mensaje del grupo") and hasText("1"))
                compose.waitUntil(10_000) { groupRow.isDisplayed() }
                compose.onNodeWithText("No leídos").performScrollTo().performClick()
                groupRow.assertIsDisplayed()
                compose.onNodeWithText("Grupo actualizado").assertDoesNotExist()
                compose.onNodeWithContentDescription("Menú de chats").performClick()
                compose.onNode(hasText("Mensajes guardados") and hasClickAction()).performClick()
                waitForChat()
                assertEquals(listOf(me.uid), server { conversation(me, opened.get()).get("participantIds") })
            }
        } finally {
            compose.runOnIdle { store.clear() }
            photoFile.delete()
            clients.forEach { client ->
                runCatching { server { client.db.collection("profiles").document(client.uid).delete().await() } }
            }
            clients.forEach { it.app.delete() }
        }
    }

    private fun openDirectory() {
        compose.onNodeWithContentDescription("Nuevo chat").performClick()
        compose.onNodeWithText("Nuevo chat").assertIsDisplayed()
    }

    private fun groupName(name: String) {
        compose.onNode(hasSetTextAction()).performTextReplacement(name)
    }

    private fun waitForChat() {
        compose.waitUntil(10_000) { compose.onNodeWithText("Conversación abierta").isDisplayed() }
    }

    private fun createClient(context: Context, name: String, displayName: String) = server {
        val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setProjectId("demo-taskly-new-chat")
            .setApplicationId("1:123:android:new-chat-test").setApiKey("fake-api-key").build(), name)
        val auth = FirebaseAuth.getInstance(app).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 9098) }
        val db = FirebaseFirestore.getInstance(app).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 8088) }
        val email = "$name@example.test"
        val uid = auth.createUserWithEmailAndPassword(email, "test-password").await().user!!.uid
        val profiles = ProfileRepositoryImpl(auth, db)
        profiles.ensureProfile(uid, email, displayName, null, "").getOrThrow()
        Client(app, db, profiles, uid)
    }

    private suspend fun conversation(client: Client, id: String) =
        client.db.collection("conversations").document(id).get(Source.SERVER).await()

    private fun <T> server(action: suspend () -> T): T = runBlocking { withTimeout(10_000) { action() } }

    private data class Client(val app: FirebaseApp, val db: FirebaseFirestore, val profiles: ProfileRepositoryImpl, val uid: String)
}

private class GroupPhotoPicker(private val uri: Uri) : ActivityResultRegistryOwner {
    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
        ) {
            Handler(Looper.getMainLooper()).post {
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
            }
        }
    }
}
