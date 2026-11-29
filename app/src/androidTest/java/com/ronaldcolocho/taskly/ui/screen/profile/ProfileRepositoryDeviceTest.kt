package com.ronaldcolocho.taskly.ui.screen.profile

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.taskly.data.repository.ProfileRepositoryImpl
import com.ronaldcolocho.taskly.domain.util.ProfileField
import com.ronaldcolocho.taskly.domain.util.ProfileFieldException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Uses only named Firebase apps connected to local Auth and Firestore emulators. */
@RunWith(AndroidJUnit4::class)
class ProfileRepositoryDeviceTest {
    @Test fun existingAccountsReserveRenameAndFindUsernames() = runBlocking {
        withTimeout(45_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val suffix = System.nanoTime().toString().takeLast(8)
            val phone = "7${suffix.takeLast(7)}"
            val apps = listOf("alice", "bob").map { name ->
                FirebaseApp.initializeApp(
                    context,
                    FirebaseOptions.Builder().setProjectId("demo-taskly-profile")
                        .setApplicationId("1:123:android:profile-test").setApiKey("fake-api-key").build(),
                    "profile-$name-$suffix"
                )
            }
            try {
                val clients = apps.mapIndexed { i, app ->
                    val email = "profile-$i-$suffix@example.test"
                    val auth = FirebaseAuth.getInstance(app).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 9098) }
                    val db = FirebaseFirestore.getInstance(app).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 8088) }
                    val uid = auth.createUserWithEmailAndPassword(email, "test-password").await().user!!.uid
                    ProfileRepositoryImpl(auth, db).also {
                        it.ensureProfile(uid, email, "Cuenta anterior", null, "").getOrThrow()
                    }
                }
                val (alice, bob) = clients
                val aliceId = alice.getCurrentUserId()!!
                val bobId = bob.getCurrentUserId()!!
                assertEquals("", alice.getUsername(aliceId).first())
                alice.updateProfile(aliceId, "Ana Test", "@ANA_$suffix", "+503 ${phone.take(4)}-${phone.takeLast(4)}").getOrThrow()
                val match = bob.searchProfiles("@ANA_$suffix").getOrThrow().single()
                assertEquals(aliceId, match.uid)
                assertEquals("Ana Test", match.displayName)
                assertEquals("ana_$suffix", match.username)
                assertEquals(aliceId, bob.searchProfiles(phone).getOrThrow().single().uid)
                assertEquals(aliceId, bob.searchProfiles(match.email.uppercase()).getOrThrow().single().uid)
                val duplicate = bob.updateProfile(bobId, "Bob", "ana_$suffix", "").exceptionOrNull() as? ProfileFieldException
                assertEquals(ProfileField.USERNAME, duplicate?.field)
                val phoneTaken = bob.updateProfile(bobId, "Bob", "bob_$suffix", phone).exceptionOrNull() as? ProfileFieldException
                assertEquals(ProfileField.PHONE, phoneTaken?.field)
                assertTrue(alice.searchProfiles("@bob_$suffix").getOrThrow().isEmpty())
                alice.updateProfile(aliceId, "Ana Test", "nuevo_$suffix", "").getOrThrow()
                assertTrue(bob.searchProfiles("ana_$suffix").getOrThrow().isEmpty())
                bob.updateProfile(bobId, "Bob", "ana_$suffix", phone).getOrThrow()
                alice.updateProfilePhoto(aliceId, "https://example.test/photo.jpg").getOrThrow()
                val updated = bob.searchProfiles("nuevo_$suffix").getOrThrow().single()
                assertEquals(match.email, updated.email)
                assertEquals("https://example.test/photo.jpg", updated.photoURL)
            } finally {
                apps.forEach(FirebaseApp::delete)
            }
        }
    }
}
