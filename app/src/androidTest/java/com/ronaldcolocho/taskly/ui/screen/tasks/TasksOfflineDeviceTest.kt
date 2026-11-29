package com.ronaldcolocho.taskly.ui.screen.tasks

import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.data.repository.ProfileRepositoryImpl
import com.ronaldcolocho.taskly.data.repository.TaskRepositoryImpl
import com.ronaldcolocho.taskly.domain.model.Task
import com.ronaldcolocho.taskly.domain.model.TaskStatus
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.task.*
import com.ronaldcolocho.taskly.ui.state.TasksUiState
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Disconnects only a named test Firestore instance; ADB and the real account remain connected. */
@RunWith(AndroidJUnit4::class)
class TasksOfflineDeviceTest {
    @Test fun offlineEditIsVisibleAndSynchronizesAfterReconnect() = exerciseOfflineEdit(rejected = false)
    @Test fun rejectedOfflineEditRollsBackAndReportsErrorAfterReconnect() = exerciseOfflineEdit(rejected = true)

    private fun exerciseOfflineEdit(rejected: Boolean) = runBlocking {
        withTimeout(30_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val host = InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2"
            require(host in setOf("127.0.0.1", "10.0.2.2"))
            val run = System.nanoTime()
            val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setProjectId("demo-taskly-offline").setApplicationId("1:123:android:offline-test")
                .setApiKey("fake-api-key").build(), "offline-$run")
            val auth = FirebaseAuth.getInstance(app).apply { useEmulator(host, 9098) }
            val db = FirebaseFirestore.getInstance(app).apply {
                firestoreSettings = FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
                useEmulator(host, 8088)
            }
            val store = ViewModelStore()
            var uid: String? = null
            try {
                uid = auth.createUserWithEmailAndPassword("offline-$run@example.test", "test-password").await().user!!.uid
                val repository = TaskRepositoryImpl(db)
                val task = Task("offline-task", "Original", TaskStatus.TODO, 1L, 1L)
                repository.restoreTask(uid, task).getOrThrow()
                val document = db.collection("users").document(uid).collection("tasks").document(task.id)
                lateinit var model: TasksViewModel
                withContext(Dispatchers.Main.immediate) {
                    model = TasksViewModel(GetCurrentUserIdUseCase(ProfileRepositoryImpl(auth, db)),
                        GetTasksUseCase(repository), AddTaskUseCase(repository), MoveTaskUseCase(repository),
                        EditTaskUseCase(repository), DeleteTaskUseCase(repository), RestoreTaskUseCase(repository),
                        ClearDoneTasksUseCase(repository))
                    store.put("offline", model)
                }
                suspend fun waitFor(condition: () -> Boolean) = withTimeout(10_000) {
                    while (!condition()) delay(20)
                }
                fun title() = (model.uiState.value as? TasksUiState.Success)?.allTasks?.singleOrNull()?.title
                waitFor { title() == "Original" }
                db.disableNetwork().await()
                val edited = if (rejected) "Rejected audit title" else "Edited offline"
                withContext(Dispatchers.Main.immediate) { model.editTask(task, edited) }
                waitFor { title() == edited }
                val cached = document.get(Source.CACHE).await()
                assertEquals(edited, cached.getString("title"))
                assertTrue(cached.metadata.hasPendingWrites())
                assertNull(model.actionError.value)
                db.enableNetwork().await()
                if (rejected) {
                    waitFor { title() == "Original" && model.actionError.value != null }
                } else {
                    withTimeout(10_000) {
                        while (document.get(Source.CACHE).await().metadata.hasPendingWrites()) delay(20)
                    }
                    assertNull(model.actionError.value)
                }
                assertEquals(if (rejected) "Original" else edited, document.get(Source.SERVER).await().getString("title"))
            } finally {
                withContext(NonCancellable) {
                    withContext(Dispatchers.Main.immediate) { store.clear() }
                    runCatching { withTimeout(5_000) { db.enableNetwork().await() } }
                    uid?.let { owner ->
                        runCatching { withTimeout(5_000) { db.collection("users").document(owner).collection("tasks")
                            .document("offline-task").delete().await() } }
                    }
                    runCatching { withTimeout(5_000) { auth.currentUser?.delete()?.await() } }
                    runCatching { db.terminate().await() }
                    app.delete()
                }
            }
        }
    }
}
