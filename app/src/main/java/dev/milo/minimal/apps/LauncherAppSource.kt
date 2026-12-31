package dev.milo.minimal.apps

import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** The phone's launchable apps over all user profiles, from [LauncherApps], without Minimal itself. */
class LauncherAppSource(context: Context) : AppSource {
    private val appContext = context.applicationContext
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    override val changes: Flow<Unit> = callbackFlow {
        val callback = object : LauncherApps.Callback() {
            override fun onPackageAdded(packageName: String, user: UserHandle) {
                trySend(Unit)
            }

            override fun onPackageRemoved(packageName: String, user: UserHandle) {
                trySend(Unit)
            }

            override fun onPackageChanged(packageName: String, user: UserHandle) {
                trySend(Unit)
            }

            override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
                trySend(Unit)
            }

            override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) {
                trySend(Unit)
            }
        }
        val localeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(Unit)
            }
        }
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        appContext.registerReceiver(localeReceiver, IntentFilter(Intent.ACTION_LOCALE_CHANGED))
        trySend(Unit)
        awaitClose {
            launcherApps.unregisterCallback(callback)
            appContext.unregisterReceiver(localeReceiver)
        }
    }

    override fun load(): List<SourceApp> = users.userProfiles.flatMap { user ->
        val serial = users.getSerialNumberForUser(user)
        launcherApps.getActivityList(null, user).filter { it.componentName.packageName != appContext.packageName }.map {
            val component = it.componentName
            SourceApp(
                AppKey(component.packageName, component.className, serial),
                it.label.toString(),
                isWorkProfile = user != Process.myUserHandle(),
            )
        }
    }

    override fun launch(key: AppKey) = onApp(key) { component, user ->
        launcherApps.startMainActivity(component, user, null, null)
    }

    override fun launchCamera() = try {
        val camera = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(camera)
        true
    } catch (error: ActivityNotFoundException) {
        Log.w(TAG, "no camera app", error)
        false
    } catch (error: SecurityException) {
        Log.w(TAG, "not allowed to open the camera app", error)
        false
    }

    override fun appInfo(key: AppKey) = onApp(key) { component, user ->
        launcherApps.startAppDetailsActivity(component, user, null, null)
    }

    override fun uninstall(key: AppKey) = onApp(key) { component, user ->
        val delete = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", component.packageName, null))
            .putExtra(Intent.EXTRA_USER, user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(delete)
    }

    override fun icon(key: AppKey): Drawable? {
        val user = users.getUserForSerialNumber(key.userSerial) ?: return null
        return launcherApps.getActivityList(key.packageName, user)
            .find { it.componentName.className == key.className }
            ?.getBadgedIcon(0)
    }

    private fun onApp(key: AppKey, action: (ComponentName, UserHandle) -> Unit): Boolean {
        val user = users.getUserForSerialNumber(key.userSerial) ?: return false
        val component = ComponentName(key.packageName, key.className)
        return try {
            launcherApps.isActivityEnabled(component, user).also { if (it) action(component, user) }
        } catch (error: ActivityNotFoundException) {
            Log.w(TAG, "no activity for $key", error)
            false
        } catch (error: IllegalArgumentException) {
            // Android 15 throws this for an uninstalled app, where older versions say that it is not enabled.
            Log.w(TAG, "$key is not installed", error)
            false
        } catch (error: SecurityException) {
            Log.w(TAG, "not allowed to open $key", error)
            false
        }
    }

    private companion object {
        const val TAG = "LauncherAppSource"
    }
}
