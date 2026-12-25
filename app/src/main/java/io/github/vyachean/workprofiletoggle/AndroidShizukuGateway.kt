package io.github.vyachean.workprofiletoggle

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.RemoteException
import rikka.shizuku.Shizuku
import kotlin.concurrent.thread

internal const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
private const val REQUEST_CODE = 1
private const val SERVICE_TIMEOUT_MILLIS = 15_000L
private const val UIDS_PER_USER = 100_000

internal class AndroidShizukuGateway(private val context: Context) : ShizukuGateway {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var authorizationCallback: ((Boolean) -> Unit)? = null
    private var onStateChanged: () -> Unit = {}

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode != REQUEST_CODE) return@OnRequestPermissionResultListener
        val callback = authorizationCallback
        authorizationCallback = null
        callback?.invoke(grantResult == PackageManager.PERMISSION_GRANTED)
    }
    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { onStateChanged() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { onStateChanged() }

    fun startListening(onStateChanged: () -> Unit) {
        this.onStateChanged = onStateChanged
        Shizuku.addRequestPermissionResultListener(permissionListener)
        Shizuku.addBinderReceivedListener(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
    }

    fun stopListening() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        onStateChanged = {}
    }

    fun availability(): ShizukuAvailability = when {
        isRunning() -> ShizukuAvailability.RUNNING
        context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) != null -> ShizukuAvailability.NOT_RUNNING
        else -> ShizukuAvailability.NOT_INSTALLED
    }

    override fun isRunning(): Boolean = Shizuku.pingBinder()

    override fun isSupported(): Boolean = !Shizuku.isPreV11()

    override fun isAuthorized(): Boolean = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    override fun isAuthorizationBlocked(): Boolean = Shizuku.shouldShowRequestPermissionRationale()

    override fun requestAuthorization(onResult: (Boolean) -> Unit) {
        authorizationCallback = onResult
        Shizuku.requestPermission(REQUEST_CODE)
    }

    override fun runGrant(onResult: (String) -> Unit) {
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PermissionGrantUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("grant")
            .version(BuildConfig.VERSION_CODE)
            .debuggable(BuildConfig.DEBUG)

        var finished = false
        var connection: ServiceConnection? = null
        fun finish(error: String) {
            if (finished) return
            finished = true
            mainHandler.removeCallbacksAndMessages(args)
            connection?.let {
                // Fails only if Shizuku itself is gone, and then the service is gone with it.
                runCatching { Shizuku.unbindUserService(args, it, true) }
            }
            onResult(error)
        }

        connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                val service = IPermissionGrantService.Stub.asInterface(binder)
                thread {
                    val error = try {
                        service.grantQuietModePermission(Process.myUid() / UIDS_PER_USER)
                    } catch (error: RemoteException) {
                        error.toString()
                    } catch (error: RuntimeException) {
                        error.toString()
                    }
                    mainHandler.post { finish(error) }
                }
            }

            override fun onServiceDisconnected(name: ComponentName) = finish("Shizuku service disconnected")
        }
        mainHandler.postAtTime(
            { finish("Shizuku did not answer") },
            args,
            android.os.SystemClock.uptimeMillis() + SERVICE_TIMEOUT_MILLIS,
        )
        Shizuku.bindUserService(args, connection)
    }
}
