package com.nextgen.familysafety

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Transparent guard.
 * - Blocks social apps during lock schedule / daily limit.
 * - Best-effort Instagram DM / story / call screen detection using ONLY
 *   fixed UI labels (e.g. "Direct", "Your story"). Message text is never
 *   read, stored, or sent anywhere.
 * - Guards Settings screens for this app's uninstall/permission changes.
 */
class FamilyAccessibilityService : AccessibilityService() {

    private var lastBlockAt = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // Grace window after switching the guard ON, so returning from
        // Accessibility settings does not loop straight to the lock screen.
        Prefs.grantParentUnlock(this, 3)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        // 1) Social app fully blocked?
        if (pkg in Rules.SOCIAL_PACKAGES && Rules.socialFullyBlocked(this)) {
            block("Social media is locked by parent rules right now.", pkg)
            return
        }

        // 2) Instagram section locks (Reels / DM / story / call), best-effort UI labels.
        if (pkg == Rules.INSTAGRAM) {
            val night = Prefs.nightLock(this) && Rules.isNight(this)
            // Reels-only at night means DM/story/call are forced locked at
            // night even if their own switches are off.
            val nightSectionLock = night && Prefs.reelsOnlyNight(this)
            val dmLocked = Prefs.dmLock(this) || nightSectionLock
            val cls = event.className?.toString() ?: ""
            // Only fire on the actual DM screen: activity class name, or the
            // message-compose box. Generic ids like the home-screen inbox
            // icon must NOT match, or the whole app keeps going back.
            val dmScreen = cls.contains("Direct", true) ||
                cls.contains("DirectInbox", true) ||
                cls.contains("ThreadActivity", true) ||
                screenHasAny(DM_LABELS)
            if (dmLocked && dmScreen) {
                goBack("INSTAGRAM_DM_BLOCKED"); return
            }
            // Reels lock works at ANY time the parent turns it on.
            // Strong signals only: Clips/Reels viewer class, viewer view-ids,
            // or the Reels bottom tab actually selected. The plain "Reels"
            // tab icon on the home feed must not match.
            if (Prefs.reelsLock(this)) {
                val reelsScreen = cls.contains("Clips", true) ||
                    cls.contains("ReelViewer", true) ||
                    cls.contains("ReelsViewer", true) ||
                    screenHasAny(REELS_IDS) ||
                    hasSelectedLabel("Reels")
                if (reelsScreen) {
                    goBack("INSTAGRAM_REELS_BLOCKED"); return
                }
            }
            if (Prefs.storyLock(this) || nightSectionLock) {
                // Story viewing AND story posting. Strong signals only:
                // viewer/creation class or view-ids, the camera "Story"
                // mode actually selected, or the share-to-story screen.
                // The home story tray ("Your story" circle) must not match.
                val storyScreen = cls.contains("ReelViewer", true) ||
                    cls.contains("StoryViewer", true) ||
                    cls.contains("StoryCamera", true) ||
                    screenHasAny(STORY_IDS) ||
                    hasSelectedLabel("Story") ||
                    (screenHasAny(STORY_SHARE_LABELS) && screenHasAny(STORY_SHARE_ACTIONS))
                if (storyScreen) {
                    goBack("INSTAGRAM_STORY_BLOCKED"); return
                }
            }
            if ((Prefs.callLock(this) || nightSectionLock) && screenHasAny(CALL_LABELS)) {
                goBack("INSTAGRAM_CALL_BLOCKED"); return
            }
        }

        // 3) Settings guard: own app uninstall / permission screens.
        // Parent PIN unlock window (lock screen / dashboard / setup, or the
        // short grace after activating Admin/Accessibility) keeps Settings
        // reachable so setup can finish. Without the PIN it stays locked.
        if ((pkg == "com.android.settings" || pkg.contains("packageinstaller")) &&
            !Prefs.parentUnlockActive(this)
        ) {
            // Activation screens must stay reachable while that protection
            // is still OFF — blocking them made setup impossible.
            val activatingAdmin = !PermissionStatus.deviceAdminOn(this) &&
                screenHasAny(listOf("Activate this device admin", "Activate"))
            val enablingAccessibility = !PermissionStatus.accessibilityOn(this) &&
                screenHasAny(listOf("Family Safety Guard"))
            if (!activatingAdmin && !enablingAccessibility &&
                screenHasAny(listOf("Family Safety")) &&
                screenHasAny(listOf("Uninstall", "Force stop", "Deactivate",
                    "Permissions", "Accessibility"))
            ) {
                Prefs.log(this, "TAMPER_ATTEMPT", "Settings screen for Family Safety opened")
                block("Family Safety settings need the Parent PIN.", pkg)
            }
        }
    }

    private fun block(reason: String, pkg: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 1500) return
        lastBlockAt = now
        Prefs.log(this, "APP_BLOCKED", "$pkg blocked")
        startActivity(Intent(this, LockActivity::class.java).apply {
            putExtra("reason", reason)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        })
    }

    private fun goBack(type: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 1500) return
        lastBlockAt = now
        Prefs.log(this, type, "Instagram section blocked")
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    /** True only if a node with this exact label is selected/checked (active tab). */
    private fun hasSelectedLabel(label: String): Boolean {
        val rootNode = rootInActiveWindow ?: return false
        return try {
            selectedLabel(rootNode, label, 0)
        } catch (e: Exception) {
            false
        } finally {
            @Suppress("DEPRECATION") rootNode.recycle()
        }
    }

    private fun selectedLabel(node: AccessibilityNodeInfo, label: String, depth: Int): Boolean {
        if (depth > 12) return false
        val text = node.text?.toString()?.trim() ?: ""
        val desc = node.contentDescription?.toString()?.trim() ?: ""
        if ((text.equals(label, true) || desc.equals(label, true)) &&
            (node.isSelected || node.isChecked)
        ) return true
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = selectedLabel(child, label, depth + 1)
            @Suppress("DEPRECATION") child.recycle()
            if (found) return true
        }
        return false
    }

    /** Checks only for fixed UI labels; returns boolean, stores nothing. */
    private fun screenHasAny(labels: List<String>): Boolean {
        val rootNode = rootInActiveWindow ?: return false
        return try {
            containsLabel(rootNode, labels, 0)
        } catch (e: Exception) {
            false
        } finally {
            @Suppress("DEPRECATION") rootNode.recycle()
        }
    }

    private fun containsLabel(node: AccessibilityNodeInfo, labels: List<String>, depth: Int): Boolean {
        if (depth > 12) return false
        val text = node.text?.toString() ?: ""
        val desc = node.contentDescription?.toString() ?: ""
        val viewId = node.viewIdResourceName ?: ""
        for (label in labels) {
            if (text.contains(label, ignoreCase = true) ||
                desc.contains(label, ignoreCase = true) ||
                viewId.contains(label.replace(" ", "_"), ignoreCase = true)
            ) {
                return true
            }
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = containsLabel(child, labels, depth + 1)
            @Suppress("DEPRECATION") child.recycle()
            if (found) return true
        }
        return false
    }

    override fun onInterrupt() {}

    companion object {
        @Volatile var instance: FamilyAccessibilityService? = null
        /** Payment Mode: turn the guard off so payment apps open. Parent
         *  re-enables it in Settings after payment (Android does not let
         *  an app re-enable its own accessibility service). */
        fun disableForPaymentMode(): Boolean {
            val svc = instance ?: return false
            return try { svc.disableSelf(); true } catch (e: Exception) { false }
        }
        private val DM_LABELS = listOf("Send message...", "Message...", "direct_thread_composer", "thread_composer_edittext")
        private val REELS_IDS = listOf(
            "clips_viewer", "clips_swipe_refresh", "clips_video_container",
            "clips_caption", "clips_author", "clips_music",
            "clips_like_button", "clips_comment_button", "clips_share_button",
            "reel_viewer_view_pager", "reels_viewer"
        )
        private val STORY_IDS = listOf(
            "story_viewer", "stories_viewer", "story_viewer_container",
            "reel_viewer_container", "reel_viewer_title", "reel_viewer_story",
            "story_reply", "viewer_story", "story_camera", "story_creation",
            "add_to_story", "share_to_story", "story_share"
        )
        private val STORY_SHARE_LABELS = listOf(
            "Add to your story", "Your story", "Close friends", "Reply to story"
        )
        private val STORY_SHARE_ACTIONS = listOf(
            "Send", "Share", "camera_shutter", "capture_button", "story_share"
        )
        private val CALL_LABELS = listOf(
            "End call", "end_call", "ongoing_call", "call_controls",
            "video_call_controls", "audio_call_controls", "call_participant",
            "Video calling", "Audio calling"
        )
    }
}
