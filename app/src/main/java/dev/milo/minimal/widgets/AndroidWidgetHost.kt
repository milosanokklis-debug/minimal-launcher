package dev.milo.minimal.widgets

import android.app.Activity
import android.app.ActivityOptions
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.UserHandle
import android.os.UserManager
import android.util.Log
import android.view.View
import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "AndroidWidgetHost"
private const val HOST_ID = 1

/** The widget service of the phone, over all user profiles. */
class AndroidWidgetHost(private val context: Context) : WidgetHost {
    private val manager = AppWidgetManager.getInstance(context)
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val changeCount = MutableStateFlow(0)
    private val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?) = HomeWidgetView(context)

        override fun onProvidersChanged() = countChange()
    }

    private var listeners = 0

    override val changes = changeCount.asStateFlow()

    override fun countChange() = changeCount.update { it + 1 }

    /**
     * Lets widgets update until each caller did [stopListening]. What changed while nobody listened is read again.
     * Android starts a new home screen before it stops the old one, so the two overlap.
     */
    fun startListening() {
        listeners++
        logFailure("listen for widget updates") { host.startListening() }
        countChange()
    }

    fun stopListening() {
        listeners--
        if (listeners == 0) logFailure("stop listening for widget updates") { host.stopListening() }
    }

    override fun providers(): List<WidgetProvider> = users.userProfiles.flatMap { user ->
        val serial = users.getSerialNumberForUser(user)
        manager.getInstalledProvidersForProfile(user).map {
            WidgetProvider(
                AppKey(it.provider.packageName, it.provider.className, serial),
                it.loadLabel(context.packageManager),
                appName(it, user),
            )
        }
    }

    override fun allocate() = host.allocateAppWidgetId()

    override fun delete(id: Int) = host.deleteAppWidgetId(id)

    override fun bindIfAllowed(id: Int, provider: AppKey): Boolean {
        val user = users.getUserForSerialNumber(provider.userSerial) ?: return false
        return manager.bindAppWidgetIdIfAllowed(id, user, provider.component(), null)
    }

    override fun provider(id: Int): AppKey? {
        if (id !in host.appWidgetIds) return null
        val info = manager.getAppWidgetInfo(id) ?: return null
        return info.provider.let { AppKey(it.packageName, it.className, users.getSerialNumberForUser(info.profile)) }
    }

    override fun needsConfigure(id: Int) = manager.getAppWidgetInfo(id)?.configure != null

    override fun defaultHeightDp(id: Int): Int {
        val heightPx = manager.getAppWidgetInfo(id)?.minHeight ?: 0
        return (heightPx / context.resources.displayMetrics.density).toInt()
    }

    override fun label(id: Int): String? = manager.getAppWidgetInfo(id)?.loadLabel(context.packageManager)

    override fun createView(context: Context, id: Int): View =
        host.createView(context, id, manager.getAppWidgetInfo(id))

    /** Android's question whether this app may show the widget. */
    fun bindIntent(prompt: WidgetPrompt.AskBind): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, prompt.id)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, prompt.provider.component())
        .putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE,
            users.getUserForSerialNumber(prompt.provider.userSerial),
        )

    /** Opens the widget's setup screen; [activity] gets its result under [requestCode]. */
    fun startConfigure(activity: Activity, id: Int, requestCode: Int) =
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, senderOptions())

    private fun appName(info: AppWidgetProviderInfo, user: UserHandle): String {
        val packageName = info.provider.packageName
        val label = try {
            launcherApps.getApplicationInfo(packageName, 0, user).loadLabel(context.packageManager)
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
        return context.packageManager.getUserBadgedLabel(label, user).toString()
    }
}

private fun AppKey.component() = ComponentName(packageName, className)

/** https://developer.android.com/guide/components/activities/background-starts#opt-in-required-pending-intent-sender */
private fun senderOptions() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
    ActivityOptions.makeBasic()
        .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        .toBundle()
} else {
    null
}

/** The widget service fails with plain RuntimeExceptions, as when its answer is too large; widgets then stay as they are. */
private fun logFailure(what: String, action: () -> Unit) {
    try {
        action()
    } catch (error: RuntimeException) {
        Log.w(TAG, "cannot $what", error)
    }
}
