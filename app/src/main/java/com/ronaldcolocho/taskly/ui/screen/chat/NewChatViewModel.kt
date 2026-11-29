package com.ronaldcolocho.taskly.ui.screen.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.domain.model.Presence
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.repository.IChatRepository
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.domain.repository.IProfileRepository
import com.ronaldcolocho.taskly.domain.usecase.chat.SubscribePresencesUseCase
import com.ronaldcolocho.taskly.domain.util.ChatSearchNormalizer
import com.ronaldcolocho.taskly.domain.util.GroupNamePolicy
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

internal data class NewChatState(
    val groupMode: Boolean = false,
    val groupName: String = "",
    val groupPhoto: Uri? = null,
    val existingMembers: Set<String>? = null,
    val selected: List<UserProfile> = emptyList(),
    val directory: List<UserProfile> = emptyList(),
    val query: String = "",
    val remoteMatches: List<UserProfile> = emptyList(),
    val hasMore: Boolean = true,
    val loadingContacts: Boolean = false,
    val searching: Boolean = false,
    val saving: Boolean = false,
    val directoryError: String? = null,
    val searchError: String? = null,
    val actionError: String? = null,
    val openedChat: String? = null
) {
    val includeDirectory: Boolean
        get() {
            val term = query.trim()
            return term.isEmpty() || ('@' !in term && !PhoneTerm.matches(term))
        }

    fun visibleContacts(): List<UserProfile> {
        val term = query.trim()
        val local = when {
            term.isEmpty() -> directory
            includeDirectory -> directory.filter {
                it.displayName.contains(term, ignoreCase = true) || ChatSearchNormalizer.matches(it.displayName, term)
            }
            else -> emptyList()
        }
        return (remoteMatches + local).distinctBy(UserProfile::uid)
            .filterNot { it.uid in existingMembers.orEmpty() }
    }
}

private val PhoneTerm = Regex("[+0-9 ()-]+")

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NewChatViewModel @Inject constructor(
    private val profiles: IProfileRepository,
    private val chats: IChatRepository,
    subscribePresences: SubscribePresencesUseCase,
    private val cloudinary: ICloudinaryRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val userId = profiles.getCurrentUserId().orEmpty()
    private val state = MutableStateFlow(NewChatState())
    internal val uiState = state.asStateFlow()
    private var groupId: String? = null
    private var groupJob: Job? = null
    private var currentProfile: UserProfile? = null
    private var cursor: UserProfile? = null
    private var searchJob: Job? = null
    private var uploadedPhoto: Pair<Uri, String>? = null
    private val visibleIds = MutableStateFlow<Set<String>>(emptySet())
    val presence = visibleIds.flatMapLatest { ids ->
        subscribePresences(ids).catch { emit(emptyMap()) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyMap<String, Presence>())

    init {
        if (userId.isNotEmpty()) {
            profiles.getProfile(userId).onEach { currentProfile = it }.catch {}.launchIn(viewModelScope)
            loadMore()
        } else {
            state.update { it.copy(hasMore = false, actionError = "No hay una sesión activa.") }
        }
    }

    fun attachGroup(id: String) {
        if (groupId == id || userId.isEmpty()) return
        groupJob?.cancel()
        groupId = id
        state.update { it.copy(groupMode = true, existingMembers = null, selected = emptyList()) }
        groupJob = chats.getConversation(id, userId).onEach { group ->
            state.update {
                if (group?.isGroup == true) it.copy(existingMembers = group.participantIds.toSet(), actionError = null)
                else it.copy(existingMembers = null, actionError = "El grupo no está disponible.")
            }
        }.catch {
            state.update { it.copy(actionError = "No se pudo cargar el grupo.") }
        }.launchIn(viewModelScope)
    }

    fun setVisibleContacts(ids: Set<String>) { visibleIds.value = ids }

    fun loadMore() {
        val current = state.value
        if (!current.hasMore || current.loadingContacts || userId.isEmpty()) return
        state.update { it.copy(loadingContacts = true, directoryError = null) }
        viewModelScope.launch {
            try {
                val page = profiles.getDirectoryPage(cursor, PAGE_SIZE)
                if (page.isNotEmpty()) cursor = page.last()
                state.update { it.copy(
                    directory = (it.directory + page.filterNot { profile -> profile.uid == userId }).distinctBy(UserProfile::uid),
                    hasMore = page.size.toLong() == PAGE_SIZE,
                    loadingContacts = false
                ) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                state.update { it.copy(loadingContacts = false, directoryError = "No se pudieron cargar los contactos.") }
            }
        }
    }

    fun queryChanged(query: String) {
        searchJob?.cancel()
        val term = query.trim()
        val searching = term.length >= 2 && userId.isNotEmpty()
        state.update { it.copy(query = query, remoteMatches = emptyList(), searching = searching, searchError = null) }
        if (!searching) return
        searchJob = viewModelScope.launch {
            delay(250)
            val result = profiles.searchProfiles(term)
            ensureActive()
            result.onSuccess { matches ->
                state.update { it.copy(remoteMatches = matches.filterNot { profile -> profile.uid == userId }, searching = false) }
            }.onFailure {
                state.update { it.copy(searching = false, searchError = "No se pudo completar la búsqueda.") }
            }
        }
    }

    fun beginGroup() {
        state.update { it.copy(groupMode = true, actionError = null) }
        queryChanged("")
    }

    fun leaveGroupForm() {
        uploadedPhoto = null
        state.update { it.copy(groupMode = false, groupName = "", groupPhoto = null, selected = emptyList(), actionError = null) }
        queryChanged("")
    }

    fun groupNameChanged(name: String) { state.update { it.copy(groupName = GroupNamePolicy.limit(name), actionError = null) } }

    fun groupPhotoChanged(photo: Uri?) {
        uploadedPhoto = null
        state.update { it.copy(groupPhoto = photo, actionError = null) }
    }

    fun select(profile: UserProfile) {
        val current = state.value
        if (current.saving) return
        if (current.groupMode) {
            if (profile.uid in current.existingMembers.orEmpty()) return
            state.update {
                val selected = if (it.selected.any { member -> member.uid == profile.uid }) {
                    it.selected.filterNot { member -> member.uid == profile.uid }
                } else it.selected + profile
                it.copy(selected = selected, actionError = null)
            }
        } else {
            val me = requireProfile() ?: return
            openChat("No se pudo abrir la conversación.") { chats.findOrCreateDirectConversation(me, profile) }
        }
    }

    fun saveGroup() {
        val current = state.value
        if (current.saving) return
        val id = groupId
        if (id != null) {
            if (current.existingMembers == null || current.selected.isEmpty()) return
            openChat("No se pudieron agregar los participantes.") {
                chats.addGroupMembers(id, userId, current.selected).map { id }
            }
        } else {
            if (current.groupName.isBlank()) return
            val me = requireProfile() ?: return
            openChat("No se pudo crear el grupo.") {
                runCatching {
                    val url = current.groupPhoto?.let { uri ->
                        uploadedPhoto?.takeIf { it.first == uri }?.second ?: uploadGroupPhoto(context, cloudinary, uri, me.uid).also {
                            uploadedPhoto = uri to it
                        }
                    }.orEmpty()
                    chats.createGroup(me, current.groupName, current.selected, url).getOrThrow()
                }
            }
        }
    }

    private fun requireProfile(): UserProfile? = currentProfile.also { profile ->
        if (profile == null) state.update { it.copy(actionError = "Tu perfil aún no está disponible.") }
    }

    private fun openChat(error: String, action: suspend () -> Result<String>) {
        state.update { it.copy(saving = true, actionError = null) }
        viewModelScope.launch {
            val result = action()
            ensureActive()
            result.onSuccess { id -> state.update { it.copy(openedChat = id) } }
                .onFailure { failure ->
                    state.update { it.copy(saving = false, actionError = (failure as? GroupPhotoException)?.message ?: error) }
                }
        }
    }

    private companion object {
        const val PAGE_SIZE = 60L
    }
}
