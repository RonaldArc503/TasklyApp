package com.ronaldcolocho.taskly.ui.screen.tasks

import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import com.ronaldcolocho.taskly.domain.model.Task
import com.ronaldcolocho.taskly.domain.model.TaskStatus
import com.ronaldcolocho.taskly.domain.repository.IProfileRepository
import com.ronaldcolocho.taskly.domain.repository.ITaskRepository
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.task.*
import com.ronaldcolocho.taskly.ui.state.TasksUiState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/** Uses only in-memory repositories; never writes to the signed-in account. */
@RunWith(AndroidJUnit4::class)
class TasksReliabilityDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun newTaskShortcutFocusesTheExistingInput() = withTasks { vm, _ ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { TasklyTheme { TasksScreen(focusNewTask = true, viewModel = vm) } }
            }
            compose.onNode(hasSetTextAction()).assertIsFocused()
        }
    }

    @Test fun rejectedMoveDisplaysAnErrorOnScreen() = withTasks { vm, repo ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent { TasklyTheme { TasksScreen(viewModel = vm) } }
            }
            onMain { vm.moveTaskToStatus(repo.task, TaskStatus.DOING) }
            compose.onNodeWithText("No se pudo mover la tarea. Inténtalo de nuevo.").assertIsDisplayed()
        }
    }

    @Test fun rejectedMoveKeepsAuthoritativeStatus() = withTasks { vm, repo ->
        onMain { vm.moveTaskToStatus(repo.task, TaskStatus.DOING) }
        assertEquals(TaskStatus.TODO, state(vm).allTasks.single().status)
        assertNotNull(vm.actionError.value)
    }

    @Test fun rejectedEditKeepsAuthoritativeTitle() = withTasks { vm, repo ->
        onMain { vm.editTask(repo.task, "Changed") }
        assertEquals("Original", state(vm).allTasks.single().title)
        assertNotNull(vm.actionError.value)
    }

    @Test fun rejectedDeleteKeepsTaskAndDoesNotOfferUndo() = withTasks { vm, repo ->
        var undo = false
        onMain { vm.deleteTask(repo.task) { undo = true } }
        assertEquals(listOf(repo.task), state(vm).allTasks)
        assertFalse(undo)
        assertNotNull(vm.actionError.value)
    }

    @Test fun observesOneConsistentTaskSnapshot() = withTasks { vm, repo ->
        assertEquals(1, repo.allSubscriptions)
        assertEquals(0, repo.statusSubscriptions)
        val moved = repo.task.copy(status = TaskStatus.DONE)
        onMain { repo.tasks.value = listOf(moved) }
        await { state(vm).allTasks == listOf(moved) }
        assertEquals(1f, state(vm).progress)
        onMain { vm.setTab(TaskStatus.DONE) }
        await { state(vm).displayedTasks == listOf(moved) }
    }

    private fun withTasks(check: (TasksViewModel, RejectedTasks) -> Unit) {
        val repo = RejectedTasks()
        val profile = Proxy.newProxyInstance(IProfileRepository::class.java.classLoader,
            arrayOf(IProfileRepository::class.java)) { _, method, _ ->
            require(method.name == "getCurrentUserId")
            "audit-user"
        } as IProfileRepository
        val store = ViewModelStore()
        lateinit var vm: TasksViewModel
        onMain {
            vm = TasksViewModel(GetCurrentUserIdUseCase(profile), GetTasksUseCase(repo),
                AddTaskUseCase(repo), MoveTaskUseCase(repo), EditTaskUseCase(repo), DeleteTaskUseCase(repo),
                RestoreTaskUseCase(repo), ClearDoneTasksUseCase(repo))
            store.put("audit", vm)
        }
        try {
            await { (vm.uiState.value as? TasksUiState.Success)?.allTasks == listOf(repo.task) }
            check(vm, repo)
        } finally {
            onMain { store.clear() }
        }
    }

    private fun state(vm: TasksViewModel) = vm.uiState.value as TasksUiState.Success
    private fun onMain(action: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)
    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + 3_000_000_000L
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)
        assertTrue("Task state did not settle", condition())
    }

    private class RejectedTasks : ITaskRepository {
        val task = Task("audit-task", "Original", TaskStatus.TODO, 1, 1)
        val tasks = MutableStateFlow(listOf(task))
        var allSubscriptions = 0
        var statusSubscriptions = 0
        override fun getTasks(userId: String): Flow<List<Task>> { allSubscriptions++; return tasks }
        override fun getTasksByStatus(userId: String, status: TaskStatus): Flow<List<Task>> {
            statusSubscriptions++
            return tasks.map { values -> values.filter { it.status == status } }
        }
        private fun rejected() = Result.failure<Unit>(IllegalStateException("Permission denied (audit fixture)"))
        override suspend fun addTask(userId: String, title: String) = rejected()
        override suspend fun updateTaskStatus(userId: String, taskId: String, status: TaskStatus) = rejected()
        override suspend fun updateTaskTitle(userId: String, taskId: String, title: String) = rejected()
        override suspend fun deleteTask(userId: String, taskId: String) = rejected()
        override suspend fun restoreTask(userId: String, task: Task) = rejected()
        override suspend fun clearDoneTasks(userId: String, doneIds: List<String>) = rejected()
    }
}
