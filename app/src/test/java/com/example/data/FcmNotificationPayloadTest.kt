package com.example.data

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.domain.NotificationType
import com.example.domain.UserSession
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FcmNotificationPayloadTest {

    @Test
    fun `parseFcmPayload supports like comment and follow events`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val like = MonogramNotificationManager.parseFcmPayload(
            data = mapOf(
                "type" to "like",
                "notification_id" to "notif-like-1",
                "recipient_id" to "user-1",
                "actor_id" to "user-2",
                "actor_username" to "@alex",
                "post_id" to "post-99",
            ),
            context = context,
        )
        assertNotNull(like)
        assertEquals("like", like!!.wireType)
        assertEquals("alex", like.actorUsername)
        assertEquals("post-99", like.postId)
        assertEquals(NotificationType.LIKE, like.toActivityNotification()?.type)
        assertTrue(like.body.contains("@alex"))

        val comment = MonogramNotificationManager.parseFcmPayload(
            data = mapOf(
                "type" to "comment",
                "notification_id" to "notif-comment-1",
                "recipient_id" to "user-1",
                "actor_id" to "user-3",
                "actor_username" to "maya",
                "post_id" to "post-77",
                "message" to "commented: Clean glass!",
            ),
            context = context,
        )
        assertNotNull(comment)
        assertEquals("comment", comment!!.wireType)
        assertEquals(NotificationType.COMMENT, comment.toActivityNotification()?.type)
        assertEquals("@maya commented: Clean glass!", comment.body)

        val follow = MonogramNotificationManager.parseFcmPayload(
            data = mapOf(
                "type" to "follow",
                "notification_id" to "notif-follow-1",
                "recipient_id" to "user-1",
                "actor_id" to "user-4",
                "actor_username" to "riley",
            ),
            context = context,
        )
        assertNotNull(follow)
        assertEquals("follow", follow!!.wireType)
        assertEquals(NotificationType.FOLLOW, follow.toActivityNotification()?.type)
        assertTrue(follow.body.contains("@riley"))
    }

    @Test
    fun `handleRemotePushMessage filters self and mismatched recipient and deduplicates`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SessionStore(context)
        val manager = MonogramNotificationManager(context, store)
        store.saveSession(
            UserSession(
                userId = "user-active",
                username = "active_user",
                bio = "",
                avatarUrl = null,
                sessionToken = "tok-active",
            ),
        )
        store.setPushNotificationsEnabled(true)

        // Mismatched recipient must be ignored
        val otherRecipient = manager.handleRemotePushMessage(
            data = mapOf(
                "type" to "like",
                "notification_id" to "notif-other-recipient",
                "recipient_id" to "someone-else",
                "actor_id" to "actor-2",
                "actor_username" to "alex",
            ),
        )
        assertNull(otherRecipient)

        // Self-actor event must be ignored
        val selfActor = manager.handleRemotePushMessage(
            data = mapOf(
                "type" to "comment",
                "notification_id" to "notif-self-actor",
                "recipient_id" to "user-active",
                "actor_id" to "user-active",
                "actor_username" to "active_user",
            ),
        )
        assertNull(selfActor)

        // Valid follow push emits once and is deduplicated on repeat
        val uniqueId = "notif-follow-${System.currentTimeMillis()}"
        val eventDeferred = async {
            withTimeoutOrNull(1_500L) {
                MonogramNotificationManager.incomingPushEvents.first { it.id == uniqueId }
            }
        }
        val accepted = manager.handleRemotePushMessage(
            data = mapOf(
                "type" to "follow",
                "notification_id" to uniqueId,
                "recipient_id" to "user-active",
                "actor_id" to "actor-9",
                "actor_username" to "nova",
            ),
        )
        assertNotNull(accepted)
        val emitted = eventDeferred.await()
        assertNotNull(emitted)
        assertEquals(NotificationType.FOLLOW, emitted!!.type)

        val duplicate = manager.handleRemotePushMessage(
            data = mapOf(
                "type" to "follow",
                "notification_id" to uniqueId,
                "recipient_id" to "user-active",
                "actor_id" to "actor-9",
                "actor_username" to "nova",
            ),
        )
        assertNull(duplicate)
    }

    @Test
    fun `parseDeepLink handles post activity and direct chat extras`() {
        val postIntent = Intent().apply {
            putExtra(MonogramNotificationManager.EXTRA_TARGET_USER_ID, "user-1")
            putExtra(MonogramNotificationManager.EXTRA_OPEN_ACTIVITY, true)
            putExtra(MonogramNotificationManager.EXTRA_POST_ID, "post-42")
        }
        val postLink = MonogramNotificationManager.parseDeepLink(postIntent)
        assertNotNull(postLink)
        assertEquals("post-42", postLink!!.postId)
        assertTrue(postLink.openActivity)

        val dmIntent = Intent().apply {
            putExtra(MonogramNotificationManager.EXTRA_TARGET_USER_ID, "user-1")
            putExtra(MonogramNotificationManager.EXTRA_OPEN_MESSAGES, true)
            putExtra(MonogramNotificationManager.EXTRA_DM_PARTNER_ID, "partner-7")
            putExtra(MonogramNotificationManager.EXTRA_DM_PARTNER_USERNAME, "sam")
        }
        val dmLink = MonogramNotificationManager.parseDeepLink(dmIntent)
        assertNotNull(dmLink)
        assertEquals("partner-7", dmLink!!.dmPartnerId)
        assertEquals("sam", dmLink.dmPartnerUsername)
        assertTrue(dmLink.openMessages)
    }

    @Test
    fun `fetchAndSyncTokenSafely handles uninitialized Firebase cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MonogramNotificationManager.fetchAndSyncTokenSafely(context) {
            // No crash when google-services.json is absent in test environment
        }
    }
}
